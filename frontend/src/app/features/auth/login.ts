import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { Router, ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/services/auth.service';
import { apiErrorMessage } from '../../core/models/api-errors';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login.html',
  styleUrl: './auth-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Login {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(false);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly showPassword = signal(false);
  readonly passwordChanged = this.route.snapshot.queryParamMap.has('passwordCambiada');
  readonly sessionInvalid = this.route.snapshot.queryParamMap.has('sesionNoValida');
  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    password: ['', Validators.required],
  });

  submit(): void {
    this.error.set(null);
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    if (this.loading()) return;
    this.loading.set(true);
    this.api.login(this.form.getRawValue().email, this.form.getRawValue().password)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: response => {
          this.loading.set(false);
          if (response.usuario.rol === 'VALIDADOR') {
            void this.router.navigateByUrl('/validador/eventos'); return;
          }
          const destination = this.route.snapshot.queryParamMap.get('returnUrl');
          // Evita redirecciones externas suministradas desde parámetros manipulados.
          const safe = destination?.startsWith('/') && !destination.startsWith('//') ? destination : (response.usuario.rol === 'ORGANIZADOR' ? '/organizador/eventos' : '/mi-cuenta');
          void this.router.navigateByUrl(safe);
        },
        error: err => { this.error.set(apiErrorMessage(err)); this.loading.set(false); },
      });
  }
}
