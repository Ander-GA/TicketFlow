export type UserRole = 'ADMIN' | 'ORGANIZADOR' | 'COMPRADOR' | 'VALIDADOR';

/** Contratos públicos de UsuarioRespuestaDTO / AuthRespuestaDTO en Spring Boot. */
export interface UserProfile {
  id: number;
  nombre: string;
  apellidos: string;
  email: string;
  telefono: string | null;
  rol: UserRole;
  fechaRegistro: string;
  emailVerificado: boolean;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: 'Bearer';
  usuario: UserProfile;
}

export interface RegisterRequest {
  nombre: string;
  apellidos: string;
  email: string;
  password: string;
  telefono: string | null;
}

export interface ProfileUpdateRequest {
  nombre: string;
  apellidos: string;
  telefono: string | null;
}

export interface ChangePasswordRequest {
  passwordActual: string;
  passwordNueva: string;
}
