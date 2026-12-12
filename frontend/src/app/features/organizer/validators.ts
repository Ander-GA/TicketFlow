import { ListPage, ListPageControls } from '../../core/ui/list-page';
import { ModalDirective } from '../../core/ui/modal.directive';
import { feedbackSignal } from '../../core/ui/feedback';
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
  imports: [ListPageControls, ModalDirective, DatePipe, ReactiveFormsModule],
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
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly success = feedbackSignal<string | null>(null, 'success');
  readonly fieldErrors = signal<ValidationErrors>({});
  readonly search = signal('');
  readonly status = signal("EQUIPO");
  readonly labels = {PENDIENTE: 'Pendiente de activación', ACTIVO: 'Activo', SUSPENDIDO: 'Suspendido', ARCHIVADO: 'Archivado'};
  readonly filtered = computed(() => this.validators().filter(x =>
    (this.status() === "TODOS" || (this.status() === "EQUIPO" ? x.estado !== "ARCHIVADO" : x.estado === this.status())) && [x.nombre, x.apellidos, x.email].join(' ').toLocaleLowerCase().includes(this.search().trim().toLocaleLowerCase())));
  readonly page = new ListPage(this.filtered);
  readonly active = computed(() => this.validators().filter(x => x.activo).length);
  readonly inactive = computed(() => this.validators().filter(x => !x.activo).length);
  /** El secreto solo vive en memoria del componente hasta que el usuario cierre el panel. */
  readonly oneTimeCode = signal<NewValidator | null>(null);
  readonly copied = signal(false);
  readonly confirmDeactivate = signal<ValidatorAccount | null>(null);
  readonly confirmAction = signal<"suspender" | "reactivar" | "archivar" | "recuperar">("suspender");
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
    if (item.estado !== "PENDIENTE" || this.itemBusy() !== null) return;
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

  ask(member: ValidatorAccount, action: "suspender" | "reactivar" | "archivar" | "recuperar"): void {
    this.confirmAction.set(action);
    this.confirmDeactivate.set(member);
  }

  deactivate(): void {
    const item = this.confirmDeactivate();
    if (!item || this.itemBusy() !== null) return;
    this.error.set(null);
    this.itemBusy.set(item.id);
    const action = this.confirmAction();
    const request = action === "suspender" ? this.api.suspendValidator(item.id)
      : action === "reactivar" ? this.api.reactivateValidator(item.id)
      : action === "archivar" ? this.api.archiveValidator(item.id)
      : this.api.recoverValidator(item.id);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        if ("codigoActivacion" in result) {
          const recoverResult = result as NewValidator;
          const {codigoActivacion, fechaExpiracionCodigo, ...account} = recoverResult;
          this.validators.update(xs => xs.map(x => x.id === account.id ? account : x));
          this.oneTimeCode.set(recoverResult);
          this.copied.set(false);
        } else {
          const {codigoActivacion: _code, fechaExpiracionCodigo: _expiry, ...account} = result as NewValidator;
        this.validators.update(xs => xs.map(x => x.id === result.id ? account : x));
          if (this.oneTimeCode()?.id === result.id) this.oneTimeCode.set(null);
        }
        this.confirmDeactivate.set(null);
        this.success.set(`Cuenta de ${result.nombre}: ${this.labels[result.estado]}.`);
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
