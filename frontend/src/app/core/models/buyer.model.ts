export interface ReservationRequest {
  eventoId: number;
  tipoEntradaId: number;
  cantidad: number;
  claveIdempotencia: string;
}
export interface Reservation {
  id: number;
  eventoId: number;
  tipoEntradaId: number;
  nombreTipoEntrada: string;
  cantidad: number;
  precioUnitario: number;
  importeTotal: number;
  fechaCreacion: string;
  fechaExpiracion: string;
  estado: 'ACTIVA' | 'CADUCADA' | 'CANCELADA' | 'CONFIRMADA';
}
export interface DigitalTicket {
  id: number;
  codigo: string | null;
  compraId: number;
  eventoId: number;
  tituloEvento: string;
  tipoEntradaId: number;
  nombreTipoEntrada: string;
  propietarioId: number;
  estado: 'VIGENTE' | 'UTILIZADA' | 'ANULADA';
  fechaEmision: string;
}
export interface Purchase {
  id: number;
  reservaId: number;
  compradorId: number;
  fechaCompra: string;
  importeTotal: number;
  estado: 'CONFIRMADA';
  entradas: DigitalTicket[];
}
export function remainingSeconds(r: Reservation, now: number): number {
  return r.estado === 'ACTIVA' ? Math.max(0, Math.ceil((Date.parse(r.fechaExpiracion) - now) / 1000)) : 0;
}
export function countdown(seconds: number): string {
  return Math.floor(seconds / 60).toString().padStart(2, '0') + ':' + (seconds % 60).toString().padStart(2, '0');
}
