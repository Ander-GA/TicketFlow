import { inject } from '@angular/core';
import type { CanActivateFn } from '@angular/router';
import { Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { SessionStore } from './session.store';
import type { UserRole } from '../models/auth.model';

/**
 * Refresca el perfil y compara el rol actual con el rol firmado en el JWT.
 * El perfil puede cambiar tras una aprobación; un JWT antiguo NO recibe permisos nuevos.
 * La seguridad de la API depende exclusivamente de Spring Security.
 */
export function roleGuard(allowed: readonly UserRole[]): CanActivateFn {
  return (_route, state) => {
    const router = inject(Router);
    const session = inject(SessionStore);
    const login = router.createUrlTree(['/acceso'], {queryParams: {returnUrl: state.url}});
    if (!session.token()) return login;
    const denied = session.jwtRole() === 'VALIDADOR' && !allowed.includes('VALIDADOR')
      ? router.createUrlTree(['/validador/eventos'])
      : router.createUrlTree(['/mi-cuenta'], {queryParams: {permisos: '1'}});

    return inject(AuthService).refreshProfile().pipe(
      map(profile => {
        const role = session.jwtRole();
        return role === profile.rol && allowed.includes(role) ? true : denied;
      }),
      // Un fallo de conexión NO equivale a credenciales incorrectas.
      // Se conserva la sesión salvo que el interceptor reciba un 401.
      catchError(() => of(session.token() ? denied : router.createUrlTree(['/acceso'], {
        queryParams: {returnUrl: state.url, sesionNoValida: '1'},
      }))),
    );
  };
}
