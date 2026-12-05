import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import type { EventItem, ResalePolicy, TicketType } from '../models/event.model';
import type { ValidatorAccount } from '../models/roles.model';

export interface EventDraft {
  titulo: string; descripcion: string; fechaInicio: string; fechaFin: string | null;
  ubicacion: string; direccion: string; aforoMaximo: number | null;
  fechaInicioVentaGeneral: string | null; politicaPrecioReventa: ResalePolicy;
  porcentajeMaximoReventa: number | null; fechaLimiteReventa: string | null;
}
export interface TicketDraft {
  nombre: string; descripcion: string | null; precio: number | null;
  cantidadTotal: number | null; fechaInicioVenta: string | null;
}
export type EventAction = 'publicar' | 'retirar' | 'cancelar' | 'finalizar';

@Injectable({providedIn: 'root'})
export class OrganizerEventsService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/eventos';
  list() { return this.http.get<EventItem[]>(`${this.base}/mis-eventos`); }
  create(data: EventDraft) { return this.http.post<EventItem>(this.base, data); }
  update(id: number, data: EventDraft) { return this.http.put<EventItem>(`${this.base}/${id}`, data); }
  transition(id: number, action: EventAction) { return this.http.patch<EventItem>(`${this.base}/${id}/${action}`, {}); }
  image(id: number, file: File) {
    const data = new FormData();
    data.append('archivo', file);
    return this.http.post<EventItem>(`${this.base}/${id}/imagen`, data);
  }
  types(id: number) { return this.http.get<TicketType[]>(`${this.base}/${id}/tipos-entrada/gestion`); }
  createType(id: number, data: TicketDraft) { return this.http.post<TicketType>(`${this.base}/${id}/tipos-entrada`, data); }
  updateType(id: number, typeId: number, data: TicketDraft) {
    return this.http.put<TicketType>(`${this.base}/${id}/tipos-entrada/${typeId}`, data);
  }
  toggleType(id: number, typeId: number, activo: boolean) {
    return this.http.patch<TicketType>(`${this.base}/${id}/tipos-entrada/${typeId}/activo`, {activo});
  }
  deleteType(id: number, typeId: number) {
    return this.http.delete<void>(`${this.base}/${id}/tipos-entrada/${typeId}`);
  }
  assigned(id: number) { return this.http.get<ValidatorAccount[]>(`${this.base}/${id}/validadores`); }
  assign(id: number, validatorId: number, assign: boolean) {
    const url = `${this.base}/${id}/validadores/${validatorId}`;
    return assign ? this.http.put<void>(url, {}) : this.http.delete<void>(url);
  }
  validatorEvents() { return this.http.get<EventItem[]>('/api/v1/validador/eventos'); }
}
