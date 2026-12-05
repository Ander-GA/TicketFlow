import { HttpErrorResponse } from '@angular/common/http';

export interface ValidationErrors { [field: string]: string }
interface ApiFailure { mensaje?: string; errores?: ValidationErrors }

export function apiErrorMessage(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) return 'Ha ocurrido un error inesperado. Inténtalo de nuevo.';
  if (error.status === 0) return 'No se pudo conectar con TicketFlow. Comprueba que Spring Boot esté iniciado.';
  const body: ApiFailure = error.error && typeof error.error === 'object' ? error.error : {};
  if (body.errores?.['general']) return body.errores['general'];
  if (body.mensaje) return body.mensaje;
  if (error.status === 401) return 'Sesión caducada o credenciales incorrectas.';
  if (error.status === 403) return 'No tienes permiso para realizar esta operación.';
  if (error.status === 409) return 'La operación no puede completarse por un conflicto.';
  if (error.status >= 500) return 'El servidor no ha podido completar la operación. Inténtalo más tarde.';
  return 'No se pudo completar la operación.';
}

export function apiFieldErrors(error: unknown): ValidationErrors {
  if (!(error instanceof HttpErrorResponse)) return {};
  const data = error.error as ApiFailure | null;
  return data?.errores && typeof data.errores === 'object' ? data.errores : {};
}

