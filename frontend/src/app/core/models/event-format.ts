/** El backend devuelve LocalDateTime sin zona. Para esta primera versión el navegador interpreta la hora local. */
export function fechaLocal(iso: string): Date {
  return new Date(iso);
}

export function diaEvento(iso: string): string {
  return new Intl.DateTimeFormat('es-ES', { day: '2-digit' }).format(fechaLocal(iso));
}

export function mesEvento(iso: string): string {
  return new Intl.DateTimeFormat('es-ES', { month: 'short' }).format(fechaLocal(iso)).replace('.', '').toUpperCase();
}

export function fechaLarga(iso: string): string {
  return new Intl.DateTimeFormat('es-ES', {
    weekday: 'long', day: 'numeric', month: 'long', year: 'numeric',
    hour: '2-digit', minute: '2-digit',
  }).format(fechaLocal(iso));
}

export function esFuturo(iso: string): boolean {
  return fechaLocal(iso).getTime() > Date.now();
}

export function euros(importe: number): string {
  return new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' }).format(importe);
}

export function resumenError(error: unknown): string {
  if (typeof error === 'object' && error !== null && 'status' in error) {
    const e = error as { status?: number; error?: { errores?: { general?: string }; mensaje?: string } };
    if (e.status === 0) return 'No se ha podido contactar con el servidor. Comprueba que Spring Boot esté iniciado.';
    if (e.error?.errores?.general) return e.error.errores.general;
    if (e.error?.mensaje) return e.error.mensaje;
    if (e.status === 404) return 'No se ha encontrado el contenido solicitado.';
  }
  return 'No hemos podido obtener los datos. Inténtalo de nuevo.';
}
