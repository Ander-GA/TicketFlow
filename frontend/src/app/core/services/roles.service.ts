import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import type { NewValidator, OrganizerRequest, ValidatorAccount, ValidatorCreateRequest } from '../models/roles.model';

/** Único punto de integración con las rutas de gestión de roles del backend. */
@Injectable({providedIn: 'root'})
export class RolesService {
  private readonly http = inject(HttpClient);
  private readonly users = '/api/v1/usuarios/solicitudes-organizador';
  private readonly admin = '/api/v1/admin/solicitudes-organizador';
  private readonly staff = '/api/v1/organizador/validadores';

  myRequests() { return this.http.get<OrganizerRequest[]>(this.users); }
  apply(motivo: string) { return this.http.post<OrganizerRequest>(this.users, {motivo}); }

  allRequests() { return this.http.get<OrganizerRequest[]>(this.admin, {params:{todas:true}}); }
  pending() { return this.http.get<OrganizerRequest[]>(this.admin); }
  history(userId: number) { return this.http.get<OrganizerRequest[]>(`${this.admin}/historial/${userId}`); }
  approve(id: number) { return this.http.patch<OrganizerRequest>(`${this.admin}/${id}/aprobar`, {}); }
  reject(id: number, motivo: string) {
    return this.http.patch<OrganizerRequest>(`${this.admin}/${id}/rechazar`, {motivo});
  }

  validators() { return this.http.get<ValidatorAccount[]>(this.staff); }
  createValidator(data: ValidatorCreateRequest) { return this.http.post<NewValidator>(this.staff, data); }
  regenerateCode(id: number) { return this.http.post<NewValidator>(`${this.staff}/${id}/regenerar-codigo`, {}); }
  deactivateValidator(id: number) { return this.http.patch<ValidatorAccount>(`${this.staff}/${id}/desactivar`, {}); }
  suspendValidator(id: number) { return this.http.patch<ValidatorAccount>(`${this.staff}/${id}/suspender`, {}); }
  reactivateValidator(id: number) { return this.http.patch<ValidatorAccount>(`${this.staff}/${id}/reactivar`, {}); }
  archiveValidator(id: number) { return this.http.patch<ValidatorAccount>(`${this.staff}/${id}/archivar`, {}); }
  recoverValidator(id: number) { return this.http.post<NewValidator>(`${this.staff}/${id}/recuperar`, {}); }
  activateValidator(codigo: string, passwordNueva: string) {
    return this.http.post<ValidatorAccount>('/api/v1/validadores/activar', {codigo, passwordNueva});
  }
}
