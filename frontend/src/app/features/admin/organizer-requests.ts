import { feedbackSignal } from '../../core/ui/feedback';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import type { Subscription } from 'rxjs';
import { RolesService } from '../../core/services/roles.service';
import { apiErrorMessage } from '../../core/models/api-errors';
import { notBlank } from '../../core/models/field-validators';
import type { OrganizerRequest } from '../../core/models/roles.model';

@Component({
  selector: 'app-organizer-admin',
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule],
  templateUrl: './organizer-requests.html',
  styleUrl: '../roles/roles.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OrganizerAdmin {
  private readonly api = inject(RolesService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private historyRequest?: Subscription;
  readonly requests = signal<OrganizerRequest[]>([]);
  readonly loading = signal(true);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly info = signal<string | null>(null);
  readonly search = signal('');
  readonly visible = computed(() => {
    const q = this.search().trim().toLocaleLowerCase();
    return this.requests().filter(x => [x.nombreSolicitante, x.emailSolicitante, x.motivo].join(' ').toLocaleLowerCase().includes(q));
  });
  readonly selected = signal<OrganizerRequest | null>(null);
  readonly history = signal<OrganizerRequest[]>([]);
  readonly historyLoading = signal(false);
  readonly historyError = feedbackSignal<string | null>(null, 'error');
  readonly action = signal<'aprobar' | 'rechazar' | null>(null);
  readonly busy = signal(false);
  readonly actionError = feedbackSignal<string | null>(null, 'error');
  readonly rejectForm = this.fb.nonNullable.group({motivo: ['', [notBlank, Validators.maxLength(500)]]});

  constructor() { this.load(); }

  load(): void {
    this.error.set(null);
    this.loading.set(true);
    this.api.pending().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: items => { this.requests.set(items); this.loading.set(false); },
      error: e => { this.error.set(apiErrorMessage(e)); this.loading.set(false); },
    });
  }

  inspect(item: OrganizerRequest): void {
    if (this.busy()) return;
    this.historyRequest?.unsubscribe();
    this.selected.set(item);
    this.action.set(null);
    this.actionError.set(null);
    this.history.set([]);
    this.historyError.set(null);
    this.historyLoading.set(true);
    this.historyRequest = this.api.history(item.solicitanteId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: items => { this.history.set(items); this.historyLoading.set(false); },
      error: e => { this.historyError.set(apiErrorMessage(e)); this.historyLoading.set(false); },
    });
  }

  choose(choice: 'aprobar' | 'rechazar'): void {
    this.action.set(choice);
    this.actionError.set(null);
    this.rejectForm.reset();
  }

  close(): void {
    if (this.busy()) return;
    this.historyRequest?.unsubscribe();
    this.selected.set(null);
    this.action.set(null);
  }

  resolve(): void {
    const item = this.selected();
    const action = this.action();
    if (!item || !action || this.busy()) return;
    if (action === 'rechazar' && this.rejectForm.invalid) {
      this.rejectForm.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.actionError.set(null);
    const request = action === 'aprobar'
      ? this.api.approve(item.id)
      : this.api.reject(item.id, this.rejectForm.controls.motivo.value.trim());
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: resolved => {
        this.requests.update(items => items.filter(x => x.id !== resolved.id));
        this.info.set(`Solicitud de ${resolved.nombreSolicitante} ${resolved.estado === 'APROBADA' ? 'aprobada' : 'rechazada'} correctamente.`);
        this.busy.set(false);
        this.close();
      },
      error: err => {
        this.busy.set(false);
        this.actionError.set(apiErrorMessage(err));
        if (err?.status === 409 || err?.status === 404) this.load();
      },
    });
  }
}
