import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/services/auth.service';
import { apiErrorMessage } from '../../core/models/api-errors';

@Component({
  selector: 'app-verify-email',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './verify-email.html',
  styleUrl: './auth-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VerifyEmail implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly loading = signal(false);
  readonly resendLoading = signal(false);
  readonly verified = signal(false);
  readonly resent = signal(false);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly resendError = feedbackSignal<string | null>(null, 'error');
  readonly esRegistroReciente = this.route.snapshot.queryParamMap.has('nuevo');
  readonly emailForm = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
  });
  readonly tokenForm = this.fb.nonNullable.group({
    codigo: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9_-]{43}$/)]],
  });

  ngOnInit(): void {
    const email = this.route.snapshot.queryParamMap.get('email');
    if (email) this.emailForm.controls.email.setValue(email);
    const codigo = this.route.snapshot.queryParamMap.get('codigo')
      || this.route.snapshot.queryParamMap.get('verificarEmail');
    if (codigo) {
      this.tokenForm.controls.codigo.setValue(codigo);
      this.confirm();
    }
  }

  confirm(): void {
    this.error.set(null);
    if (this.tokenForm.invalid) { this.tokenForm.markAllAsTouched(); return; }
    if (this.loading()) return;
    this.loading.set(true);
    this.api.confirmVerification(this.tokenForm.controls.codigo.value)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => {
          this.loading.set(false);
          this.verified.set(true);
          this.tokenForm.reset();
          // El token ya usado no debe permanecer en el historial del navegador.
          void this.router.navigate([], {relativeTo: this.route, replaceUrl: true,
            queryParams: {codigo: null, verificarEmail: null}, queryParamsHandling: 'merge'});
        },
        error: err => { this.loading.set(false); this.error.set(apiErrorMessage(err)); },
      });
  }

  resend(): void {
    this.resendError.set(null);
    this.resent.set(false);
    if (this.emailForm.invalid) { this.emailForm.markAllAsTouched(); return; }
    if (this.resendLoading()) return;
    this.resendLoading.set(true);
    this.api.requestVerification(this.emailForm.controls.email.value)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => {this.resendLoading.set(false); this.resent.set(true);},
        error: err => {this.resendLoading.set(false); this.resendError.set(apiErrorMessage(err));},
      });
  }
}
