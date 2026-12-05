import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, switchMap, tap, map, of, catchError } from 'rxjs';
import { SessionStore } from '../auth/session.store';
import type {
  AuthResponse, ChangePasswordRequest, ProfileUpdateRequest, RegisterRequest, UserProfile,
} from '../models/auth.model';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly store = inject(SessionStore);
  private readonly base = '/api/v1/usuarios';

  login(email: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>('/api/v1/auth/login', {email: email.trim(), password})
      .pipe(tap(response => this.store.start(response)));
  }

  register(body: RegisterRequest): Observable<UserProfile> {
    return this.http.post<UserProfile>(`${this.base}/registro`, body);
  }

  requestVerification(email: string): Observable<void> {
    return this.http.post<void>(`${this.base}/verificacion-email/solicitar`, {email: email.trim()});
  }

  confirmVerification(codigo: string): Observable<void> {
    return this.http.post<void>(`${this.base}/verificacion-email/confirmar`, {codigo: codigo.trim()})
      .pipe(switchMap(() => this.store.token()
        ? this.refreshProfile().pipe(map(() => void 0), catchError(() => of(void 0)))
        : of(void 0)));
  }

  refreshProfile(): Observable<UserProfile> {
    return this.http.get<UserProfile>(`${this.base}/perfil`)
      .pipe(tap(profile => this.store.updateUser(profile)));
  }

  updateProfile(body: ProfileUpdateRequest): Observable<UserProfile> {
    return this.http.put<UserProfile>(`${this.base}/perfil`, body)
      .pipe(tap(profile => this.store.updateUser(profile)));
  }

  changePassword(body: ChangePasswordRequest): Observable<void> {
    return this.http.put<void>(`${this.base}/perfil/password`, body).pipe(
      tap(() => this.store.clear()), // Por seguridad solicitamos nuevo inicio de sesión.
    );
  }

  logout(): void { this.store.clear(); }
}
