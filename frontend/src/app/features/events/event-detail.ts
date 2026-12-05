import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, EMPTY, forkJoin, map, of, switchMap } from 'rxjs';
import { EventItem, TicketAvailability, TicketType, TicketWithAvailability } from '../../core/models/event.model';
import { esFuturo, euros, fechaLarga, resumenError } from '../../core/models/event-format';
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
  readonly evento = signal<EventItem | null>(null);
  readonly modalidades = signal<TicketWithAvailability[]>([]);
  readonly cargando = signal(true);
  readonly error = signal<string | null>(null);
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
