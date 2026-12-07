import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/services/auth.service';
import { apiErrorMessage, apiFieldErrors, ValidationErrors } from '../../core/models/api-errors';
import { PHONE_PATTERN, samePasswordValidator, notBlank } from '../../core/models/field-validators';

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './register.html',
  styleUrl: './auth-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Register {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(AuthService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  readonly loading = signal(false);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly fieldErrors = signal<ValidationErrors>({});
  readonly showPassword = signal(false);
  readonly form = this.fb.nonNullable.group({
    nombre: ['', [notBlank, Validators.maxLength(100)]],
    apellidos: ['', [notBlank, Validators.maxLength(150)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    telefono: ['', [Validators.maxLength(30), Validators.pattern(PHONE_PATTERN)]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
    confirmPassword: ['', Validators.required],
  }, {validators: samePasswordValidator()});

  submit(): void {
    this.error.set(null);
    this.fieldErrors.set({});
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    if (this.loading()) return;
    const {nombre, apellidos, email, password, telefono} = this.form.getRawValue();
    this.loading.set(true);
    this.api.register({nombre: nombre.trim(), apellidos: apellidos.trim(), email: email.trim(), password,
      telefono: telefono.trim() || null})
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.loading.set(false);
          void this.router.navigate(['/verificar-email'], {queryParams: {email: email.trim(), nuevo: '1'}});
        },
        error: err => {
          this.fieldErrors.set(apiFieldErrors(err));
          this.error.set(apiErrorMessage(err));
          this.loading.set(false);
        },
      });
  }
}
