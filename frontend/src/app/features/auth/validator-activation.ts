import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { apiErrorMessage } from '../../core/models/api-errors';
import { samePasswordValidator } from '../../core/models/field-validators';
import { RolesService } from '../../core/services/roles.service';

@Component({
  selector: 'app-activate-validator',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './validator-activation.html',
  styleUrl: './auth-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ValidatorActivation {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(RolesService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  readonly loading = signal(false);
  readonly done = signal(false);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly form = this.fb.nonNullable.group({
    codigo: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9_-]{43}$/)]],
    passwordNueva: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
    confirmPassword: ['', Validators.required],
  }, {validators: samePasswordValidator('passwordNueva', 'confirmPassword')});

  constructor() {
    const code = this.route.snapshot.queryParamMap.get('codigo');
    if (code) this.form.controls.codigo.setValue(code);
  }

  submit(): void {
    this.error.set(null);
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    if (this.loading() || this.done()) return;
    this.loading.set(true);
    const {codigo, passwordNueva} = this.form.getRawValue();
    this.api.activateValidator(codigo.trim(), passwordNueva)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => { this.loading.set(false); this.done.set(true); this.form.reset(); },
        error: e => { this.loading.set(false); this.error.set(apiErrorMessage(e)); },
      });
  }
}
