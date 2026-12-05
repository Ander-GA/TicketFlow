import { inject } from '@angular/core';
import { Router, type CanActivateFn } from '@angular/router';
import { SessionStore } from './session.store';

/** El catálogo sigue siendo público, pero el validador tiene su propio espacio operativo. */
export const nonValidatorGuard: CanActivateFn = () => {
  const session = inject(SessionStore);
  return session.jwtRole() === 'VALIDADOR'
    ? inject(Router).createUrlTree(['/validador/eventos']) : true;
};
