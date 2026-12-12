import { ListPage, ListPageControls } from '../../core/ui/list-page';
import { feedbackSignal } from '../../core/ui/feedback';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import type { Subscription } from 'rxjs';
import { RolesService } from '../../core/services/roles.service';
import { apiErrorMessage } from '../../core/models/api-errors';
import { notBlank } from '../../core/models/field-validators';
import type { OrganizerRequest, RequestStatus } from '../../core/models/roles.model';

@Component({
  selector: 'app-organizer-admin',
  imports: [ListPageControls, DatePipe, DecimalPipe, ReactiveFormsModule],
  templateUrl: './organizer-requests.html',
  styleUrls: ['../roles/roles.scss','./organizer-requests.scss'],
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
  readonly status = signal<RequestStatus|'TODAS'>('PENDIENTE');
  readonly sort = signal('antiguas');
  readonly from = signal('');
  readonly to = signal('');
  readonly counts = computed(()=>({TODAS:this.requests().length,PENDIENTE:this.requests().filter(x=>x.estado==='PENDIENTE').length,APROBADA:this.requests().filter(x=>x.estado==='APROBADA').length,RECHAZADA:this.requests().filter(x=>x.estado==='RECHAZADA').length}));
  readonly visible = computed(() => {
    const q = this.search().trim().toLocaleLowerCase();
    const localDate = (value:string) => {const d=new Date(value);return d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0');};
    return this.requests().filter(x => (this.status()==='TODAS'||x.estado===this.status()) &&
      [x.nombreSolicitante,x.emailSolicitante,x.motivo,x.nombreAdministrador,x.observacionResolucion].join(' ').toLocaleLowerCase().includes(q) &&
      (!this.from()||localDate(x.fechaSolicitud)>=this.from()) && (!this.to()||localDate(x.fechaSolicitud)<=this.to()))
      .sort((a,b)=>this.sort()==='nombre'?a.nombreSolicitante.localeCompare(b.nombreSolicitante,'es'):
        this.sort()==='recientes'?Date.parse(b.fechaSolicitud)-Date.parse(a.fechaSolicitud)||b.id-a.id:
        Date.parse(a.fechaSolicitud)-Date.parse(b.fechaSolicitud)||a.id-b.id);
  });
  readonly page = new ListPage(this.visible);
  countFor(st:string){return this.counts()[st as keyof ReturnType<typeof this.counts>] ?? 0;}
  clearFilters(){this.page.reset();this.status.set('TODAS');this.search.set('');this.from.set('');this.to.set('');this.sort.set('antiguas');}
  readonly selected = signal<OrganizerRequest | null>(null);
  readonly history = signal<OrganizerRequest[]>([]);
  readonly historyPage = new ListPage(this.history,5);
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
    this.api.allRequests().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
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
    this.history.set([]); this.historyPage.reset();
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
    if (!item || item.estado !== 'PENDIENTE' || !action || this.busy()) return;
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
        this.requests.update(items => items.map(x => x.id === resolved.id ? resolved : x));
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
