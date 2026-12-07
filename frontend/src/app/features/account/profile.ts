import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/services/auth.service';
import { SessionStore } from '../../core/auth/session.store';
import { PHONE_PATTERN, notBlank } from '../../core/models/field-validators';
import { apiErrorMessage, apiFieldErrors, ValidationErrors } from '../../core/models/api-errors';

@Component({
  selector: 'app-profile',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './profile.html',
  styleUrl: './profile.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Profile {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(AuthService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  readonly session = inject(SessionStore);
  readonly queryParams = toSignal(inject(ActivatedRoute).queryParamMap);
  readonly updating = signal(false);
  readonly updatingPassword = signal(false);
  readonly saved = signal(false);
  readonly profileError = feedbackSignal<string | null>(null, 'error');
  readonly passwordError = feedbackSignal<string | null>(null, 'error');
  readonly fieldErrors = signal<ValidationErrors>({});
  private readonly initial = this.session.usuario();
  readonly profileForm = this.fb.nonNullable.group({
    nombre: [this.initial?.nombre ?? '', [notBlank, Validators.maxLength(100)]],
    apellidos: [this.initial?.apellidos ?? '', [notBlank, Validators.maxLength(150)]],
    telefono: [this.initial?.telefono ?? '', [Validators.maxLength(30), Validators.pattern(PHONE_PATTERN)]],
  });
  readonly passwordForm = this.fb.nonNullable.group({
    passwordActual: ['', Validators.required],
    passwordNueva: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
    passwordRepetida: ['', Validators.required],
  });

  saveProfile(): void {
    this.saved.set(false);
    this.profileError.set(null);
    this.fieldErrors.set({});
    if (this.profileForm.invalid) { this.profileForm.markAllAsTouched(); return; }
    if (this.updating()) return;
    this.updating.set(true);
    const {nombre, apellidos, telefono} = this.profileForm.getRawValue();
    this.api.updateProfile({nombre: nombre.trim(), apellidos: apellidos.trim(), telefono: telefono.trim() || null})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: user => {
          this.updating.set(false);
          this.profileForm.patchValue({nombre: user.nombre, apellidos: user.apellidos, telefono: user.telefono ?? ''});
          this.saved.set(true);
        },
        error: err => {
          this.updating.set(false);
          this.fieldErrors.set(apiFieldErrors(err));
          this.profileError.set(apiErrorMessage(err));
        },
      });
  }

  changePassword(): void {
    this.passwordError.set(null);
    if (this.passwordForm.invalid) { this.passwordForm.markAllAsTouched(); return; }
    if (this.updatingPassword()) return;
    const {passwordActual, passwordNueva, passwordRepetida} = this.passwordForm.getRawValue();
    if (passwordNueva !== passwordRepetida) {
      this.passwordError.set('Las contraseñas nuevas no coinciden.'); return;
    }
    if (passwordActual === passwordNueva) {
      this.passwordError.set('La nueva contraseña debe ser diferente a la actual.'); return;
    }
    this.updatingPassword.set(true);
    this.api.changePassword({passwordActual, passwordNueva})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => {
          this.passwordForm.reset();
          this.updatingPassword.set(false);
          void this.router.navigate(['/acceso'], {queryParams: {passwordCambiada: '1'}});
        },
        error: err => {this.updatingPassword.set(false); this.passwordError.set(apiErrorMessage(err));},
      });
  }
}
