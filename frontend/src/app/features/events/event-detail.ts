import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, EMPTY, forkJoin, map, of, switchMap } from 'rxjs';
import { EventItem, TicketAvailability, TicketType, TicketWithAvailability } from '../../core/models/event.model';
import { esFuturo, euros, fechaLarga, resumenError } from '../../core/models/event-format';
import { BuyerService } from '../../core/services/buyer.service';
import { SessionStore } from '../../core/auth/session.store';
import { apiErrorMessage } from '../../core/models/api-errors';
import { Feedback } from '../../core/ui/feedback';
import { EventsService } from '../../core/services/events.service';

@Component({
  selector: 'app-event-detail',
  imports: [RouterLink],
  templateUrl: './event-detail.html',
  styleUrl: './event-detail.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EventDetail {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(EventsService);
  private readonly buyer = inject(BuyerService);
  private readonly router = inject(Router);
  private readonly session = inject(SessionStore);
  private readonly feedback = inject(Feedback);
  readonly authenticated = this.session.authenticated;
  readonly canBuy = computed(() => ['COMPRADOR','ORGANIZADOR'].includes(this.session.jwtRole() ?? ''));
  readonly reserving = signal<number | null>(null);
  readonly quantities = signal<Record<number, number>>({});
  quantity(id: number) { return this.quantities()[id] ?? 1; }
  maxQuantity(item: TicketWithAvailability) { return Math.min(10, item.disponibilidad?.plazasDisponibles ?? 0); }
  changeQuantity(item: TicketWithAvailability, delta: number) {
    this.quantities.update(q => ({...q, [item.tipo.id]: Math.max(1, Math.min(this.maxQuantity(item), this.quantity(item.tipo.id) + delta))}));
  }
  reserve(item: TicketWithAvailability): void {
    const event = this.evento();
    if (!event || this.reserving() !== null || this.estadoVenta(item.tipo, item.disponibilidad) !== 'Disponibles') return;
    if (!this.authenticated()) {
      void this.router.navigate(['/acceso'], {queryParams: {returnUrl: '/eventos/' + event.id}}); return;
    }
    const quantity = this.quantity(item.tipo.id);
    if (!this.canBuy() || quantity < 1 || quantity > this.maxQuantity(item)) return;
    this.reserving.set(item.tipo.id);
    this.buyer.reserve(event.id, item.tipo.id, quantity).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: r => { this.reserving.set(null); this.feedback.show('success', r.estado === 'ACTIVA' ? 'Reserva creada. Revisa el plazo antes de confirmar.' : 'Se ha recuperado la reserva original.'); void this.router.navigate(['/mis-entradas'], {queryParams: {reserva: r.id}}); },
      error: err => {
        this.reserving.set(null);
        this.feedback.show('error', apiErrorMessage(err) + ' Puedes reintentar o consultar Mis entradas.');
        this.api.disponibilidad(event.id, item.tipo.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: disponibilidad => { if(this.evento()?.id === event.id) this.modalidades.update(xs => xs.map(x => x.tipo.id === item.tipo.id ? {...x, disponibilidad} : x)); },
          error: () => {},
        });
      },
    });
  }
  private readonly destroyRef = inject(DestroyRef);
  readonly evento = signal<EventItem | null>(null);
  readonly modalidades = signal<TicketWithAvailability[]>([]);
  readonly cargando = signal(true);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly fechaLarga = fechaLarga;
  readonly euros = euros;
  readonly esFuturo = esFuturo;
  readonly mapa = computed(() => {
    const e = this.evento();
    return e ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${e.direccion}, ${e.ubicacion}`)}` : '';
  });

  constructor() {
    this.route.paramMap.pipe(
      switchMap(params => {
        const id = Number(params.get('id'));
        this.cargando.set(true);
        this.error.set(null);
        this.evento.set(null);
        this.modalidades.set([]);
        this.quantities.set({});
        if (!Number.isSafeInteger(id) || id <= 0) {
          this.error.set('Identificador de evento no válido.');
          this.cargando.set(false);
          return EMPTY;
        }
        return forkJoin({ evento: this.api.obtener(id), tipos: this.api.listarTipos(id) }).pipe(
          switchMap(({ evento, tipos }) => {
            if (!tipos.length) return of({ evento, modalidades: [] as TicketWithAvailability[] });
            return forkJoin(tipos.map(tipo =>
              this.api.disponibilidad(id, tipo.id).pipe(
                map(disponibilidad => ({ tipo, disponibilidad })),
                // Un fallo de disponibilidad no debe ocultar todo el evento.
                catchError(() => of({ tipo, disponibilidad: null })),
              )
            )).pipe(map(modalidades => ({ evento, modalidades })));
          }),
          catchError(error => {
            this.error.set(resumenError(error));
            this.cargando.set(false);
            return EMPTY;
          }),
        );
      }),
      takeUntilDestroyed(),
    ).subscribe({
      next: ({ evento, modalidades }) => {
        this.evento.set(evento);
        this.modalidades.set(modalidades);
        this.cargando.set(false);
      },
    });
  }

  estadoVenta(tipo: TicketType, disponibilidad: TicketAvailability | null): string {
    const evento = this.evento();
    if (!evento || !esFuturo(evento.fechaInicio)) return 'Evento pasado';
    if (!disponibilidad) return 'Disponibilidad no confirmada';
    if (tipo.fechaInicioVentaEfectiva && new Date(tipo.fechaInicioVentaEfectiva).getTime() > Date.now()) {
      return 'Venta próximamente';
    }
    if (!disponibilidad.ventaAbierta) return 'Venta no disponible';
    if (disponibilidad.plazasDisponibles <= 0) return 'Agotadas';
    return 'Disponibles';
  }
}
