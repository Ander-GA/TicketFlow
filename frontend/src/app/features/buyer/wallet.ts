import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, forkJoin, of, timer } from 'rxjs';
import { EventsService } from '../../core/services/events.service';
import { BuyerService } from '../../core/services/buyer.service';
import { Reservation, Purchase, DigitalTicket, countdown, remainingSeconds } from '../../core/models/buyer.model';
import { euros } from '../../core/models/event-format';
import { apiErrorMessage } from '../../core/models/api-errors';
import { feedbackSignal, Feedback } from '../../core/ui/feedback';
import { ModalDirective } from '../../core/ui/modal.directive';

@Component({
  selector:'app-wallet', imports:[DatePipe, RouterLink, ModalDirective],
  templateUrl:'./wallet.html', styleUrl:'./wallet.scss', changeDetection:ChangeDetectionStrategy.OnPush
})
export class Wallet {
  private readonly api = inject(BuyerService);
  private readonly events = inject(EventsService);
  private readonly destroy = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  private readonly feedback = inject(Feedback);
  readonly tab = signal<'reservas'|'entradas'|'compras'>(this.route.snapshot.queryParamMap.has('reserva') ? 'reservas' : 'entradas');
  readonly titles = signal<Record<number,string>>({});
  readonly reservations = signal<Reservation[]>([]);
  readonly tickets = signal<DigitalTicket[]>([]);
  readonly purchases = signal<Purchase[]>([]);
  readonly loading = signal(true);
  readonly error = feedbackSignal<string>('', 'error');
  readonly now = signal(Date.now());
  readonly busy = signal(false);
  readonly dialog = signal<{reservation: Reservation; action:'confirmar'|'cancelar'} | null>(null);
  readonly selectedTicket = signal<DigitalTicket | null>(null);
  readonly focusReservation = Number(this.route.snapshot.queryParamMap.get('reserva'));
  readonly activeCount = computed(() => this.reservations().filter(r => this.remaining(r) > 0).length);
  readonly euros = euros;
  readonly countdown = countdown;
  constructor() {
    timer(0, 1000).pipe(takeUntilDestroyed()).subscribe(() => this.now.set(Date.now()));
    this.load();
  }
  remaining(r: Reservation) { return remainingSeconds(r, this.now()); }
  state(r: Reservation) { return r.estado === 'ACTIVA' && !this.remaining(r) ? 'CADUCADA' : r.estado; }
  load() {
    this.loading.set(true); this.error.set('');
    forkJoin({reservations:this.api.reservations(), tickets:this.api.tickets(), purchases:this.api.purchases()})
      .pipe(takeUntilDestroyed(this.destroy)).subscribe({
        next: x => {this.reservations.set(x.reservations); this.tickets.set(x.tickets); this.purchases.set(x.purchases); this.loading.set(false); this.now.set(Date.now());
          const known = Object.fromEntries([...x.tickets, ...x.purchases.flatMap(p => p.entradas)].map(t => [t.eventoId, t.tituloEvento]));
          this.titles.set(known);
          // Resolve active reservation titles from the public catalog, without making the wallet depend on it.
          for (const id of new Set(x.reservations.filter(r => r.estado === 'ACTIVA' && !known[r.eventoId]).map(r => r.eventoId))) {
            this.events.obtener(id).pipe(catchError(() => of(null)),takeUntilDestroyed(this.destroy)).subscribe(e => {
              if (e) this.titles.update(t => ({...t,[id]:e.titulo}));
            });
          }
        },
        error: e => {this.loading.set(false); this.error.set(apiErrorMessage(e));}
      });
  }
  ask(r: Reservation, action: 'confirmar'|'cancelar') {
    if (this.busy() || this.remaining(r) <= 0) return;
    this.dialog.set({reservation:r, action});
  }
  execute() {
    const d = this.dialog();
    if (!d || this.busy()) return;
    if (d.action === 'confirmar' && !this.remaining(d.reservation)) {
      this.dialog.set(null); this.error.set('La reserva ha caducado. Selecciona de nuevo tus entradas.'); this.load(); return;
    }
    this.busy.set(true); this.dialog.set(null);
    if (d.action === 'confirmar') {
      this.api.confirm(d.reservation.id).pipe(takeUntilDestroyed(this.destroy)).subscribe({
        next: () => {this.busy.set(false); this.tab.set('entradas'); this.feedback.show('success','Compra simulada confirmada. Tus entradas están disponibles.'); this.load();},
        error: e => this.failed(e),
      });
    } else {
      this.api.cancel(d.reservation.id).pipe(takeUntilDestroyed(this.destroy)).subscribe({
        next: () => {this.busy.set(false); this.feedback.show('success','Reserva cancelada.'); this.load();},
        error: e => this.failed(e),
      });
    }
  }
  private failed(e: unknown) {
    this.busy.set(false); this.feedback.show('error', apiErrorMessage(e) + ' Consulta el estado antes de reintentar.'); this.load();
  }
}
