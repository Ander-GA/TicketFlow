import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { apiErrorMessage, apiFieldErrors, ValidationErrors } from '../../core/models/api-errors';
import { notBlank, PHONE_PATTERN } from '../../core/models/field-validators';
import { RolesService } from '../../core/services/roles.service';
import type { NewValidator, ValidatorAccount } from '../../core/models/roles.model';

@Component({
  selector: 'app-validators',
  imports: [DatePipe, ReactiveFormsModule],
  templateUrl: './validators.html',
  styleUrl: '../roles/roles.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ValidatorsPage {
  private readonly api = inject(RolesService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  readonly validators = signal<ValidatorAccount[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly itemBusy = signal<number | null>(null);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);
  readonly fieldErrors = signal<ValidationErrors>({});
  readonly search = signal('');
  readonly filtered = computed(() => this.validators().filter(x =>
    [x.nombre, x.apellidos, x.email].join(' ').toLocaleLowerCase().includes(this.search().trim().toLocaleLowerCase())));
  readonly active = computed(() => this.validators().filter(x => x.activo).length);
  readonly inactive = computed(() => this.validators().filter(x => !x.activo).length);
  /** El secreto solo vive en memoria del componente hasta que el usuario cierre el panel. */
  readonly oneTimeCode = signal<NewValidator | null>(null);
  readonly copied = signal(false);
  readonly confirmDeactivate = signal<ValidatorAccount | null>(null);
  readonly form = this.fb.nonNullable.group({
    nombre: ['', [notBlank, Validators.maxLength(100)]],
    apellidos: ['', [notBlank, Validators.maxLength(150)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    telefono: ['', [Validators.maxLength(30), Validators.pattern(PHONE_PATTERN)]],
  });

  constructor() { this.load(); }

  load(): void {
    this.error.set(null);
    this.loading.set(true);
    this.api.validators().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: items => { this.validators.set(items); this.loading.set(false); },
      error: e => { this.error.set(apiErrorMessage(e)); this.loading.set(false); },
    });
  }

  create(): void {
    this.error.set(null);
    this.success.set(null);
    this.fieldErrors.set({});
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    if (this.busy()) return;
    const {nombre, apellidos, email, telefono} = this.form.getRawValue();
    this.busy.set(true);
    this.api.createValidator({nombre: nombre.trim(), apellidos: apellidos.trim(), email: email.trim(), telefono: telefono.trim() || null})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: result => {
          const {codigoActivacion, fechaExpiracionCodigo, ...account} = result;
          this.validators.update(xs => [...xs, account]);
          this.oneTimeCode.set(result);
          this.copied.set(false);
          this.form.reset();
          this.busy.set(false);
        },
        error: err => {
          this.busy.set(false);
          this.fieldErrors.set(apiFieldErrors(err));
          this.error.set(apiErrorMessage(err));
        },
      });
  }

  regenerate(item: ValidatorAccount): void {
    if (item.activo || this.itemBusy() !== null) return;
    this.error.set(null);
    this.itemBusy.set(item.id);
    this.api.regenerateCode(item.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        this.oneTimeCode.set(result);
        this.copied.set(false);
        this.itemBusy.set(null);
      },
      error: e => { this.error.set(apiErrorMessage(e)); this.itemBusy.set(null); },
    });
  }

  deactivate(): void {
    const item = this.confirmDeactivate();
    if (!item || this.itemBusy() !== null) return;
    this.error.set(null);
    this.itemBusy.set(item.id);
    this.api.deactivateValidator(item.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        this.validators.update(xs => xs.map(x => x.id === result.id ? result : x));
        this.confirmDeactivate.set(null);
        // El código en pantalla puede haber sido invalidado.
        if (this.oneTimeCode()?.id === result.id) this.oneTimeCode.set(null);
        this.success.set(`Cuenta de ${result.nombre} desactivada.`);
        this.itemBusy.set(null);
      },
      error: e => { this.error.set(apiErrorMessage(e)); this.itemBusy.set(null); },
    });
  }

  async copy(): Promise<void> {
    const code = this.oneTimeCode()?.codigoActivacion;
    if (!code) return;
    try {
      await navigator.clipboard.writeText(code);
      this.copied.set(true);
    } catch { this.copied.set(false); }
  }
}
