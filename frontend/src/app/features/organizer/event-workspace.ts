import { ListPage, ListPageControls } from '../../core/ui/list-page';
import { feedbackSignal } from '../../core/ui/feedback';
import { ModalDirective } from '../../core/ui/modal.directive';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, inject, signal } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { forkJoin, Observable } from 'rxjs';
import { apiErrorMessage, apiFieldErrors } from '../../core/models/api-errors';
import { euros } from '../../core/models/event-format';
import type { EventItem, TicketType } from '../../core/models/event.model';
import type { ValidatorAccount } from '../../core/models/roles.model';
import { OrganizerEventsService, EventDraft, EventAction, TicketDraft } from '../../core/services/organizer-events.service';
import { RolesService } from '../../core/services/roles.service';

const blankEvent = (): EventDraft => ({
  titulo: '', descripcion: '', fechaInicio: '', fechaFin: null, ubicacion: '', direccion: '',
  aforoMaximo: null, fechaInicioVentaGeneral: null, politicaPrecioReventa: 'PRECIO_ORIGINAL',
  porcentajeMaximoReventa: null, fechaLimiteReventa: null,
});
const blankTicket = (): TicketDraft => ({nombre: '', descripcion: null, precio: 0, cantidadTotal: null, fechaInicioVenta: null});
const dateInput = (value?: string | null) => value ? value.slice(0, 16) : null;
const preserveDate = (value: string | null, old?: string | null): string | null =>
  value && old && value === dateInput(old) ? old : value || null;

@Component({
  selector: 'app-event-workspace',
  imports: [ListPageControls, ModalDirective, FormsModule, DatePipe, DecimalPipe, RouterLink],
  templateUrl: './event-workspace.html',
  styleUrl: './event-workspace.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EventWorkspace {
  private readonly api = inject(OrganizerEventsService);
  private readonly roles = inject(RolesService);
  private readonly destroy = inject(DestroyRef);
  readonly events = signal<EventItem[]>([]);
  readonly selected = signal<EventItem | null>(null);
  readonly mode = signal<'list' | 'create' | 'edit'>('list');
  readonly tab = signal<'details' | 'tickets' | 'team' | 'preview'>('details');
  readonly loading = signal(true);
  readonly detailsLoading = signal(false);
  readonly detailError = signal(false);
  readonly busy = signal(false);
  readonly error = feedbackSignal<string>('', 'error');
  readonly success = feedbackSignal<string>('', 'success');
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  readonly wide = typeof window !== 'undefined' && window.matchMedia('(min-width:741px)').matches;
  readonly fieldErrors = signal<Record<string,string>>({});
  clearField(name: string) { this.fieldErrors.update(fields => {const copy = {...fields}; delete copy[name]; return copy;}); }
  private invalid(fields: Record<string,string>, message?: string): void {
    this.fieldErrors.set(fields);
    this.error.set(message || Object.values(fields).join(' · '));
    const first = Object.keys(fields).find(key => key !== 'general');
    if (!first) return;
    queueMicrotask(() => {
      const control = Array.from(this.host.nativeElement.querySelectorAll<HTMLElement>('form [name]')).find(e => e.getAttribute('name') === first && !e.hasAttribute('disabled'));
      if (control) {
        const closed = control.closest('details'); if (closed) closed.open = true;
        control.focus({preventScroll:true}); control.scrollIntoView({block:'center'});
      }
    });
  }
  private invalidForm(form: NgForm): void {
    form.control.markAllAsTouched();
    const fields: Record<string,string> = {};
    for (const [key, control] of Object.entries(form.controls)) if (control.invalid) {
      fields[key] = control.hasError('required') ? 'Este campo es obligatorio.' : 'Introduce un valor válido.';
    }
    this.invalid(fields, 'Revisa los campos señalados.');
  }
  readonly search = signal('');
  readonly filter = signal('ABIERTOS');
  readonly eventOrder = signal('recent');
  readonly typeFilter = signal('TODOS');
  readonly typeSearch = signal('');
  readonly teamFilter = signal('TODOS');
  readonly teamStatus = signal('TODOS');
  readonly teamSearch = signal('');
  readonly types = signal<TicketType[]>([]);
  readonly staff = signal<ValidatorAccount[]>([]);
  readonly assigned = signal<ValidatorAccount[]>([]);
  readonly ticketEditing = signal<TicketType | null>(null);
  readonly ticketFormOpen = signal(false);
  readonly confirmation = signal<{title: string; detail: string; action: () => void} | null>(null);
  readonly filtered = computed(() => this.events().filter(e =>
    (this.filter() === 'TODOS' || (this.filter()==='ABIERTOS'?['BORRADOR','PUBLICADO'].includes(e.estado):e.estado === this.filter())) &&
    [e.titulo, e.ubicacion].join(' ').toLowerCase().includes(this.search().trim().toLowerCase()))
    .sort((a,b)=>this.eventOrder()==='name'?a.titulo.localeCompare(b.titulo,'es'):this.eventOrder()==='old'?a.fechaInicio.localeCompare(b.fechaInicio):b.fechaInicio.localeCompare(a.fechaInicio)));
  readonly visibleTypes = computed(()=>this.types().filter(t=>(this.typeFilter()==='TODOS'||t.activo===(this.typeFilter()==='ACTIVOS'))&&t.nombre.toLocaleLowerCase().includes(this.typeSearch().trim().toLocaleLowerCase())));
  readonly visibleStaff = computed(()=>this.staff().filter(v=>(v.estado!=='ARCHIVADO'||this.isAssigned(v.id))&&(this.teamStatus()==='TODOS'||v.estado===this.teamStatus())&&(this.teamFilter()==='TODOS'||this.isAssigned(v.id)===(this.teamFilter()==='ASIGNADOS'))&&[v.nombre,v.apellidos,v.email].join(' ').toLocaleLowerCase().includes(this.teamSearch().trim().toLocaleLowerCase())));
  readonly eventPage = new ListPage(this.filtered);
  readonly typePage = new ListPage(this.visibleTypes);
  readonly teamPage = new ListPage(this.visibleStaff);
  readonly counts = computed(() => ({
    all: this.events().length,
    live: this.events().filter(e => e.estado === 'PUBLICADO').length,
    drafts: this.events().filter(e => e.estado === 'BORRADOR').length,
    closed: this.events().filter(e => ['CANCELADO', 'FINALIZADO'].includes(e.estado)).length,
  }));
  readonly capacity = computed(() => this.selected()?.aforoMaximo ?? 0);
  readonly allocated = computed(() => this.types().reduce((sum, t) => sum + t.cantidadTotal, 0));
  readonly capacityPercent = computed(() => this.capacity() ? Math.min(100, 100 * this.allocated() / this.capacity()) : 0);
  readonly editable = computed(() => !['CANCELADO', 'FINALIZADO'].includes(this.selected()?.estado ?? 'BORRADOR'));
  readonly publishReady = computed(() => !this.detailsLoading() && !this.detailError() && this.selected()?.estado === 'BORRADOR' &&
    !!this.capacity() && this.allocated() <= this.capacity() && this.types().some(t => t.activo && t.cantidadTotal > 0) &&
    new Date(this.selected()!.fechaInicio).getTime() > Date.now());
  readonly euros = euros;
  readonly states = ['ABIERTOS', 'TODOS', 'BORRADOR', 'PUBLICADO', 'CANCELADO', 'FINALIZADO'];
  draft = blankEvent();
  ticketDraft = blankTicket();
  file: File | null = null;

  constructor() { this.load(); }

  load(): void {
    this.error.set(''); this.loading.set(true);
    this.api.list().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: events => { this.events.set(events); this.loading.set(false); },
      error: e => { this.error.set(apiErrorMessage(e)); this.loading.set(false); },
    });
  }

  create(): void {
    this.clearMessages(); this.selected.set(null); this.types.set([]); this.assigned.set([]); this.staff.set([]);
    this.draft = blankEvent(); this.mode.set('create'); this.tab.set('details'); this.file = null;
    this.ticketFormOpen.set(false); this.detailsLoading.set(false);
  }
  open(event: EventItem): void {
    this.typeFilter.set("TODOS");this.typeSearch.set("");this.typePage.reset();this.teamFilter.set("TODOS");this.teamStatus.set("TODOS");this.teamSearch.set("");this.teamPage.reset();
    this.clearMessages(); this.selected.set(event); this.mode.set('edit'); this.tab.set('details'); this.file = null;
    this.ticketFormOpen.set(false); this.types.set([]); this.assigned.set([]); this.staff.set([]);
    this.fill(event); this.loadDetail(event.id);
  }
  back(): void {
    if (this.busy()) return;
    this.mode.set('list'); this.selected.set(null); this.clearMessages(); this.file = null;
  }
  private fill(e: EventItem) {
    this.draft = {
      titulo: e.titulo, descripcion: e.descripcion, fechaInicio: dateInput(e.fechaInicio) ?? '',
      fechaFin: dateInput(e.fechaFin), ubicacion: e.ubicacion, direccion: e.direccion, aforoMaximo: e.aforoMaximo,
      fechaInicioVentaGeneral: dateInput(e.fechaInicioVentaGeneral),
      politicaPrecioReventa: e.politicaPrecioReventa ?? 'PRECIO_ORIGINAL',
      porcentajeMaximoReventa: e.porcentajeMaximoReventa ?? null, fechaLimiteReventa: dateInput(e.fechaLimiteReventa),
    };
  }

  loadDetail(id: number): void {
    this.detailsLoading.set(true); this.detailError.set(false);
    forkJoin({types: this.api.types(id), assigned: this.api.assigned(id), staff: this.roles.validators()})
      .pipe(takeUntilDestroyed(this.destroy)).subscribe({
        next: data => { if (this.selected()?.id !== id) return;
          this.types.set(data.types); this.assigned.set(data.assigned); this.staff.set(data.staff); this.detailsLoading.set(false);
        },
        error: e => { if (this.selected()?.id !== id) return; this.error.set(apiErrorMessage(e)); this.detailsLoading.set(false); this.detailError.set(true); },
      });
  }

  save(form: NgForm): void {
    if (this.busy() || !this.editable()) return;
    this.fieldErrors.set({});
    if (form.invalid) { this.invalidForm(form); return; }
    const d = this.draft;
    if (!d.titulo.trim() || !d.descripcion.trim() || !d.ubicacion.trim() || !d.direccion.trim() ||
      !d.aforoMaximo || !Number.isInteger(d.aforoMaximo) || d.aforoMaximo < 1) {
      const fields: Record<string,string> = {};
      for (const key of ['titulo','descripcion','ubicacion','direccion'] as const) if (!d[key].trim()) fields[key] = 'Este campo es obligatorio.';
      if (!d.aforoMaximo || !Number.isInteger(d.aforoMaximo) || d.aforoMaximo < 1) fields['aforoMaximo'] = 'Introduce un aforo entero positivo.';
      this.invalid(fields); return;
    }
    const dates: Record<string,string> = {};
    if (d.fechaFin && d.fechaFin < d.fechaInicio) dates['fechaFin'] = 'La fecha de fin no puede ser anterior a la de inicio.';
    if (d.fechaInicioVentaGeneral && d.fechaInicioVentaGeneral >= d.fechaInicio) dates['fechaInicioVentaGeneral'] = 'La venta debe comenzar antes del evento.';
    if (d.fechaLimiteReventa && d.fechaLimiteReventa >= d.fechaInicio) dates['fechaLimiteReventa'] = 'La reventa debe terminar antes del evento.';
    if (Object.keys(dates).length) { this.invalid(dates); return; }
    if (d.politicaPrecioReventa === 'PORCENTAJE_MAXIMO' && (d.porcentajeMaximoReventa == null || d.porcentajeMaximoReventa < 0)) {
      this.invalid({porcentajeMaximoReventa:'Introduce un porcentaje de reventa válido.'}); return;
    }
    const original = this.selected();
    const data: EventDraft = {...d, titulo: d.titulo.trim(), descripcion: d.descripcion.trim(),
      ubicacion: d.ubicacion.trim(), direccion: d.direccion.trim(),
      fechaInicio: preserveDate(d.fechaInicio, original?.fechaInicio) ?? '',
      fechaFin: preserveDate(d.fechaFin, original?.fechaFin),
      fechaInicioVentaGeneral: preserveDate(d.fechaInicioVentaGeneral, original?.fechaInicioVentaGeneral),
      fechaLimiteReventa: preserveDate(d.fechaLimiteReventa, original?.fechaLimiteReventa),
      porcentajeMaximoReventa: d.politicaPrecioReventa === 'PORCENTAJE_MAXIMO' ? d.porcentajeMaximoReventa : null};
    const id = this.selected()?.id;
    this.run(id ? this.api.update(id, data) : this.api.create(data), e => {
      this.upsert(e); this.selected.set(e); this.mode.set('edit'); this.fill(e);
      if (!id) { this.tab.set('tickets'); this.loadDetail(e.id); }
    }, id ? 'Cambios guardados.' : 'Borrador creado. Añade tus tipos de entrada.');
  }

  chooseFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    if (file && (file.size > 5 * 1024 * 1024 || !['image/jpeg', 'image/png'].includes(file.type))) {
      this.error.set('Selecciona una imagen JPG o PNG de hasta 5 MB.'); input.value = ''; this.file = null; return;
    }
    this.file = file;
  }
  upload(): void {
    const event = this.selected();
    if (!event || !this.file || !this.editable()) return;
    this.run(this.api.image(event.id, this.file), result => { this.upsert(result); this.selected.set(result); this.file = null; }, 'Imagen guardada.');
  }

  editTicket(t?: TicketType): void {
    this.fieldErrors.set({});
    this.ticketEditing.set(t ?? null);
    this.ticketDraft = t ? {nombre: t.nombre, descripcion: t.descripcion, precio: t.precio,
      cantidadTotal: t.cantidadTotal, fechaInicioVenta: dateInput(t.fechaInicioVenta)} : blankTicket();
    this.ticketFormOpen.set(true);
  }
  saveTicket(form: NgForm): void {
    const event = this.selected(); const old = this.ticketEditing(); const d = this.ticketDraft;
    if (!event || this.busy() || !this.editable()) return;
    this.fieldErrors.set({});
    if (form.invalid) {this.invalidForm(form); return;}
    if (!d.nombre.trim() || !Number.isInteger(d.cantidadTotal) || (d.cantidadTotal ?? 0) < 1 ||
        d.precio == null || d.precio < 0 || Math.abs(d.precio * 100 - Math.round(d.precio * 100)) > 0.00001 ||
        (d.fechaInicioVenta && d.fechaInicioVenta >= event.fechaInicio.slice(0,16))) {
      const fields: Record<string,string> = {};
      if (!d.nombre.trim()) fields['nombre'] = 'Introduce un nombre.';
      if (!Number.isInteger(d.cantidadTotal) || (d.cantidadTotal ?? 0) < 1) fields['cantidadTotal'] = 'Introduce una cantidad entera positiva.';
      if (d.precio == null || d.precio < 0 || Math.abs(d.precio * 100 - Math.round(d.precio * 100)) > 0.00001) fields['precio'] = 'Introduce un precio positivo o cero, con hasta dos decimales.';
      if (d.fechaInicioVenta && d.fechaInicioVenta >= event.fechaInicio.slice(0,16)) fields['fechaInicioVenta'] = 'La venta debe comenzar antes del evento.';
      this.invalid(fields); return;
    }
    if (this.allocated() - (old?.cantidadTotal ?? 0) + (d.cantidadTotal ?? 0) > this.capacity()) {
      this.invalid({cantidadTotal:'La suma de plazas superaría el aforo máximo.'}); return;
    }
    const data = {...d, nombre: d.nombre.trim(), descripcion: d.descripcion?.trim() || null, fechaInicioVenta: preserveDate(d.fechaInicioVenta, old?.fechaInicioVenta)};
    const request = old ? this.api.updateType(event.id, old.id, data) : this.api.createType(event.id, data);
    this.run(request, () => { this.ticketFormOpen.set(false); this.loadDetail(event.id); }, 'Tipo de entrada guardado.');
  }
  toggleTicket(t: TicketType): void {
    const event = this.selected(); if (!event) return;
    this.ask(t.activo ? 'Desactivar tipo' : 'Activar tipo', 'La desactivación no libera el cupo asignado ni anula entradas emitidas.',
      () => this.run(this.api.toggleType(event.id, t.id, !t.activo), () => this.loadDetail(event.id), 'Estado actualizado.'));
  }
  deleteTicket(t: TicketType): void {
    const event = this.selected(); if (!event) return;
    this.ask('Eliminar tipo de entrada', 'Se eliminará un tipo sin reservas ni compras. Esta acción no se puede deshacer.',
      () => this.run(this.api.deleteType(event.id, t.id), () => this.loadDetail(event.id), 'Tipo eliminado.'));
  }

  isAssigned(id: number): boolean { return this.assigned().some(v => v.id === id); }
  changeAssignment(v: ValidatorAccount): void {
    const event = this.selected(); if (!event) return;
    const assign = !this.isAssigned(v.id);
    this.ask(assign ? 'Asignar a ' + v.nombre : 'Retirar a ' + v.nombre,
      assign ? 'Podrá ver este evento cuando esté publicado y su cuenta activa.' : 'Dejará de tener acceso a este evento.',
      () => this.run(this.api.assign(event.id, v.id, assign), () => this.loadDetail(event.id), 'Equipo del evento actualizado.'));
  }
  transition(action: EventAction): void {
    const event = this.selected(); if (!event) return;
    const messages = {
      publicar: 'El evento aparecerá en el catálogo. Spring Boot comprobará fechas, aforo y tipos de entrada.',
      retirar: 'Volverá a borrador si no existen entradas comprometidas.',
      cancelar: 'Se cancelarán las reservas activas y se anularán las entradas vigentes. No se puede deshacer.',
      finalizar: 'Solo se permite una vez alcanzada la fecha de finalización. El evento quedará cerrado y no podrás volver a publicarlo.',
    };
    this.ask(action[0].toUpperCase() + action.slice(1) + ' evento', messages[action],
      () => this.run(this.api.transition(event.id, action), result => { this.upsert(result); this.selected.set(result); this.fill(result); }, 'Estado actualizado.'));
  }
  ask(title: string, detail: string, action: () => void) { this.confirmation.set({title, detail, action}); }
  confirm(): void { const c = this.confirmation(); this.confirmation.set(null); c?.action(); }

  private upsert(e: EventItem) { this.events.update(xs => xs.some(x => x.id === e.id) ? xs.map(x => x.id === e.id ? e : x) : [e, ...xs]); }
  private clearMessages() { this.error.set(''); this.success.set(''); this.fieldErrors.set({}); }
  private run<T>(operation: Observable<T>, success: (value: T) => void, message: string): void {
    if (this.busy()) return;
    this.clearMessages(); this.busy.set(true);
    operation.pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: value => { this.busy.set(false); success(value); this.success.set(message); },
      error: e => { this.busy.set(false); const fields = apiFieldErrors(e); if (Object.keys(fields).length) this.invalid(fields); else this.error.set(apiErrorMessage(e)); },
    });
  }
}
