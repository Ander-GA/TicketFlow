/** Contratos de SolicitudOrganizadorRespuestaDTO y ValidadorRespuestaDTO. */
export type RequestStatus = 'PENDIENTE' | 'APROBADA' | 'RECHAZADA';

export interface OrganizerRequest {
  id: number;
  solicitanteId: number;
  nombreSolicitante: string;
  emailSolicitante: string;
  motivo: string;
  estado: RequestStatus;
  fechaSolicitud: string;
  fechaResolucion: string | null;
  administradorId: number | null;
  nombreAdministrador: string | null;
  observacionResolucion: string | null;
}

export interface ValidatorAccount {
  id: number;
  nombre: string;
  apellidos: string;
  email: string;
  telefono: string | null;
  activo: boolean;
  emailVerificado: boolean;
  fechaRegistro: string;
  organizadorId: number;
}

export interface NewValidator extends ValidatorAccount {
  codigoActivacion: string;
  fechaExpiracionCodigo: string;
}

export interface ValidatorCreateRequest {
  nombre: string;
  apellidos: string;
  email: string;
  telefono: string | null;
}
