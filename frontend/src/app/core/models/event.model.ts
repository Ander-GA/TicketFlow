/** Respuestas del backend Spring Boot. Mantener sincronizadas con los DTO del API. */
export type ResalePolicy = "PRECIO_ORIGINAL" | "PORCENTAJE_MAXIMO" | "SIN_LIMITE";

export interface EventItem {
  id: number;
  titulo: string;
  descripcion: string;
  fechaInicio: string; // LocalDateTime ISO del backend, horario local del evento.
  fechaFin: string | null;
  ubicacion: string;
  direccion: string;
  imagen: string | null;
  aforoMaximo: number | null;
  estado: 'BORRADOR' | 'PUBLICADO' | 'CANCELADO' | 'FINALIZADO';
  organizadorId: number;
  organizadorNombre: string;
  fechaInicioVentaGeneral: string | null;
  politicaPrecioReventa?: ResalePolicy;
  porcentajeMaximoReventa?: number | null;
  fechaLimiteReventa?: string | null;
}

export interface TicketType {
  id: number;
  eventoId: number;
  nombre: string;
  descripcion: string | null;
  precio: number;
  cantidadTotal: number;
  activo: boolean;
  fechaInicioVenta: string | null;
  fechaInicioVentaEfectiva: string | null;
  condicionesBloqueadas?: boolean;
}

export interface TicketAvailability {
  eventoId: number;
  tipoEntradaId: number;
  cantidadTotal: number;
  plazasComprometidas: number;
  plazasDisponibles: number;
  fechaInicioVenta: string | null;
  ventaAbierta: boolean;
}

export interface EventFilters {
  titulo?: string;
  ubicacion?: string;
}

export interface TicketWithAvailability {
  tipo: TicketType;
  disponibilidad: TicketAvailability | null;
}
