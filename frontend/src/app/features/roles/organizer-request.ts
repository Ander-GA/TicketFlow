import { ListPage, ListPageControls } from '../../core/ui/list-page';
import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal, computed } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';
import { RolesService } from '../../core/services/roles.service';
import { SessionStore } from '../../core/auth/session.store';
import { apiErrorMessage } from '../../core/models/api-errors';
import { notBlank } from '../../core/models/field-validators';
import type { OrganizerRequest } from '../../core/models/roles.model';

@Component({
  selector: 'app-organizer-request',
  imports: [ListPageControls, ReactiveFormsModule, RouterLink, DatePipe],
  templateUrl: './organizer-request.html',
  styleUrl: './roles.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OrganizerRequestPage {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(RolesService);
  private readonly destroyRef = inject(DestroyRef);
  readonly session = inject(SessionStore);
  readonly requests = signal<OrganizerRequest[]>([]);
  readonly busy = signal(false);
  readonly loading = signal(true);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly success = feedbackSignal<string | null>(null, 'success');
  readonly status = signal('TODOS');
  readonly visible = computed(()=>this.requests().filter(r=>this.status()==='TODOS'||r.estado===this.status()).sort((a,b)=>Date.parse(b.fechaSolicitud)-Date.parse(a.fechaSolicitud)));
  readonly page = new ListPage(this.visible,5);
  readonly pending = computed(() => this.requests().some(x => x.estado === 'PENDIENTE'));
  readonly form = this.fb.nonNullable.group({motivo: ['', [notBlank, Validators.maxLength(500)]]});

  constructor() { this.load(); }

  load(): void {
    this.error.set(null);
    this.loading.set(true);
    this.api.myRequests().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: items => { this.requests.set(items); this.loading.set(false); },
      error: e => { this.error.set(apiErrorMessage(e)); this.loading.set(false); },
    });
  }

  submit(): void {
    this.error.set(null);
    this.success.set(null);
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    if (this.busy() || this.pending() || !this.session.usuario()?.emailVerificado) return;
    this.busy.set(true);
    this.api.apply(this.form.controls.motivo.value.trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: result => {
          this.requests.update(items => [result, ...items]);
          this.form.reset();
          this.busy.set(false);
          this.success.set('Solicitud enviada. Puedes consultar su evolución aquí.');
        },
        error: err => {
          this.busy.set(false);
          this.error.set(apiErrorMessage(err));
          // Si hubo un 409 por concurrencia u otra pestaña, refrescar la lista.
          if (err?.status === 409) this.load();
        },
      });
  }
}
