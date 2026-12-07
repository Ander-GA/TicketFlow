import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { catchError, tap, throwError } from 'rxjs';
import { DigitalTicket, Purchase, Reservation, ReservationRequest } from '../models/buyer.model';
import { SessionStore } from '../auth/session.store';

@Injectable({providedIn: 'root'})
export class BuyerService {
  private readonly http = inject(HttpClient);
  private readonly session = inject(SessionStore);
  private readonly pending = new Map<string, string>();
  private readonly base = '/api/v1';

  reserve(eventoId: number, tipoEntradaId: number, cantidad: number) {
    // An ambiguous network failure may mean the reservation was actually created.
    // Persist the key per account and exact intent before making the request.
    const slot = 'ticketflow.reserve.v1:' + this.session.usuario()?.id + ':' + eventoId + ':' + tipoEntradaId + ':' + cantidad;
    let key = this.pending.get(slot);
    try { key ||= sessionStorage.getItem(slot) || undefined; } catch { /* memory fallback */ }
    key ||= globalThis.crypto.randomUUID?.() ?? Array.from(globalThis.crypto.getRandomValues(new Uint8Array(24)), x => x.toString(16).padStart(2, '0')).join('');
    this.pending.set(slot, key);
    try { sessionStorage.setItem(slot, key); } catch { /* memory fallback */ }
    const clear = () => {
      this.pending.delete(slot);
      try { sessionStorage.removeItem(slot); } catch { /* memory fallback */ }
    };
    const body: ReservationRequest = {eventoId, tipoEntradaId, cantidad, claveIdempotencia: key};
    return this.http.post<Reservation>(this.base + '/reservas', body).pipe(
      tap(() => clear()),
      catchError((error: unknown) => {
        // Only clear on definitive client-side rejection, not a lost response.
        if (error instanceof HttpErrorResponse && error.status >= 400 && error.status < 500 &&
          ![401, 408, 429].includes(error.status)) clear();
        return throwError(() => error);
      }),
    );
  }
  reservations() { return this.http.get<Reservation[]>(this.base + '/reservas/mis-reservas'); }
  reservation(id: number) { return this.http.get<Reservation>(this.base + '/reservas/' + id); }
  cancel(id: number) { return this.http.patch<Reservation>(this.base + '/reservas/' + id + '/cancelar', {}); }
  confirm(id: number) { return this.http.post<Purchase>(this.base + '/compras', {reservaId: id}); }
  purchases() { return this.http.get<Purchase[]>(this.base + '/compras/mis-compras'); }
  tickets() { return this.http.get<DigitalTicket[]>(this.base + '/entradas/mis-entradas'); }
}
