import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { SessionStore } from './session.store';
import { AuthService } from '../services/auth.service';

/** Aparte de comprobar el token local, validamos la sesión contra /perfil. */
export const authGuard: CanActivateFn = (_route, state) => {
  const session = inject(SessionStore);
  const router = inject(Router);
  if (!session.token()) return router.createUrlTree(['/acceso'], {queryParams: {returnUrl: state.url}});
  return inject(AuthService).refreshProfile().pipe(
    map(() => true),
    catchError(() => of(router.createUrlTree(['/acceso'], {
      queryParams: {returnUrl: state.url, sesionNoValida: session.token() ? null : '1'},
    }))),
  );
};
