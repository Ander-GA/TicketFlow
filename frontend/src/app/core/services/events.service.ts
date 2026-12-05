import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { EventFilters, EventItem, TicketAvailability, TicketType } from '../models/event.model';

@Injectable({ providedIn: 'root' })
export class EventsService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1';

  listar(filtros: EventFilters = {}): Observable<EventItem[]> {
    let params = new HttpParams();
    if (filtros.titulo?.trim()) params = params.set('titulo', filtros.titulo.trim());
    if (filtros.ubicacion?.trim()) params = params.set('ubicacion', filtros.ubicacion.trim());
    return this.http.get<EventItem[]>(`${this.base}/eventos`, { params });
  }

  obtener(id: number): Observable<EventItem> {
    return this.http.get<EventItem>(`${this.base}/eventos/${id}`);
  }

  listarTipos(id: number): Observable<TicketType[]> {
    return this.http.get<TicketType[]>(`${this.base}/eventos/${id}/tipos-entrada`);
  }

  disponibilidad(eventoId: number, tipoId: number): Observable<TicketAvailability> {
    return this.http.get<TicketAvailability>(
      `${this.base}/eventos/${eventoId}/tipos-entrada/${tipoId}/disponibilidad`
    );
  }
}
