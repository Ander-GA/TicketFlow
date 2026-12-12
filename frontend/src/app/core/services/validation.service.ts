import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';

export interface ValidationResult {
  entradaId: number;
  evento: string;
  tipoEntrada: string;
  nombreTitular: string;
  fechaValidacion: string;
}

@Injectable({providedIn: 'root'})
export class ValidationService {
  private readonly http = inject(HttpClient);
  validate(eventId: number, codigo: string) {
    return this.http.post<ValidationResult>(`/api/v1/validador/eventos/${eventId}/validar`, {codigo});
  }
  scan(eventId: number, pixels: ArrayBuffer) {
    return this.http.post<ValidationResult>(`/api/v1/validador/eventos/${eventId}/escanear`, pixels,
      {headers: {'Content-Type': 'application/octet-stream'}});
  }
}
