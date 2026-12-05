import { computed, Injectable, signal } from '@angular/core';
import type { AuthResponse, UserProfile, UserRole } from '../models/auth.model';

const STORAGE_KEY = 'ticketflow.session.v1';

/** Persistencia por pestaña: nunca guardamos contraseñas. El backend sigue siendo la autoridad. */
@Injectable({ providedIn: 'root' })
export class SessionStore {
  private readonly cached = this.readSession();
  readonly token = signal<string | null>(this.cached?.accessToken ?? null);
  readonly usuario = signal<UserProfile | null>(this.cached?.usuario ?? null);
  readonly authenticated = computed(() => Boolean(this.token()));
  /** El rol autorizado está FIRMADO dentro del JWT, no en el perfil local. */
  readonly jwtRole = computed<UserRole | null>(() => {
    const jwt = this.token();
    if (!jwt) return null;
    try {
      const payload = JSON.parse(atob(jwt.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))) as {rol?: UserRole};
      return payload.rol ?? null;
    } catch { return null; }
  });

  start(response: AuthResponse): void {
    this.token.set(response.accessToken);
    this.usuario.set(response.usuario);
    try { sessionStorage.setItem(STORAGE_KEY, JSON.stringify(response)); } catch { /* Bloqueo del navegador */ }
  }

  updateUser(usuario: UserProfile): void {
    if (!this.token()) return;
    this.usuario.set(usuario);
    try { sessionStorage.setItem(STORAGE_KEY, JSON.stringify({
      accessToken: this.token(), tokenType: 'Bearer', usuario,
    })); } catch { /* Se conserva la sesión solo en memoria */ }
  }

  clear(): void {
    this.token.set(null);
    this.usuario.set(null);
    try { sessionStorage.removeItem(STORAGE_KEY); } catch { /* Ignorable */ }
  }

  private readSession(): AuthResponse | null {
    try {
      const raw = sessionStorage.getItem(STORAGE_KEY);
      if (!raw) return null;
      const value = JSON.parse(raw) as AuthResponse;
      if (!value?.accessToken || !value?.usuario || !value?.usuario.email) return null;
      // Comprobación de experiencia de usuario, no sustituye la validación JWT del servidor.
      const payload = JSON.parse(atob(value.accessToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))) as {exp?: number};
      if (typeof payload.exp !== 'number' || Date.now() >= payload.exp * 1000) {
        sessionStorage.removeItem(STORAGE_KEY);
        return null;
      }
      return value;
    } catch {
      try { sessionStorage.removeItem(STORAGE_KEY); } catch { /* Ignorable */ }
      return null;
    }
  }
}
