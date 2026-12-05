import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { SessionStore } from './session.store';

/** Token solo para nuestra API. Un 401 protegido limpia la sesión local. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const store = inject(SessionStore);
  const token = store.token();
  const ourApi = req.url.startsWith('/api/v1/');
  const publicEventGet = req.method === 'GET' && /^\/api\/v1\/eventos(?:\/\d+)?(?:\/tipos-entrada(?:\/\d+\/disponibilidad)?)?$/.test(req.url);
  const protectedRequest = ourApi && !publicEventGet && !/\/api\/v1\/(?:auth\/login|usuarios\/registro|usuarios\/verificacion-email\/|validadores\/activar)/.test(req.url);
  const outgoing = token && protectedRequest ? req.clone({
    setHeaders: { Authorization: `Bearer ${token}` },
  }) : req;
  return next(outgoing).pipe(catchError((err: unknown) => {
    if (protectedRequest && token && store.token() === token
      && err instanceof HttpErrorResponse && err.status === 401) {
      store.clear();
    }
    return throwError(() => err);
  }));
};
