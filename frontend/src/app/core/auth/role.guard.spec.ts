import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, provideRouter, Router, RouterStateSnapshot } from '@angular/router';
import { firstValueFrom, of, throwError, type Observable } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { roleGuard } from './role.guard';
import { SessionStore } from './session.store';

describe('roleGuard', () => {
  const state = { url: '/organizador/validadores' } as RouterStateSnapshot;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: SessionStore, useValue: { token: () => 'jwt', jwtRole: () => 'ORGANIZADOR' } },
        { provide: AuthService, useValue: { refreshProfile: () => of({ rol: 'ORGANIZADOR' }) } },
      ],
    });
  });

  it('permite consultar el historial como organizador tras renovar la sesión', async () => {
    const result = TestBed.runInInjectionContext(() =>
      roleGuard(['COMPRADOR', 'ORGANIZADOR'])(new ActivatedRouteSnapshot(), state),
    );
    expect(await firstValueFrom(result as Observable<unknown>)).toBe(true);
  });

  it('redirige al perfil si el rol vigente no tiene acceso', async () => {
    const result = TestBed.runInInjectionContext(() =>
      roleGuard(['ADMIN'])(new ActivatedRouteSnapshot(), state),
    );
    const denied = TestBed.inject(Router).createUrlTree(['/mi-cuenta'], { queryParams: { permisos: '1' } });
    expect(await firstValueFrom(result as Observable<unknown>)).toEqual(denied);
  });

  it('pide iniciar sesión de nuevo cuando el perfil rechaza el JWT anterior', async () => {
    let token: string | null = 'jwt-anterior';
    TestBed.overrideProvider(SessionStore, {
      useValue: { token: () => token, jwtRole: () => 'COMPRADOR' },
    });
    TestBed.overrideProvider(AuthService, {
      useValue: {
        refreshProfile: () => throwError(() => {
          token = null;
          return new Error('Sesión invalidada');
        }),
      },
    });
    const result = TestBed.runInInjectionContext(() =>
      roleGuard(['ORGANIZADOR'])(new ActivatedRouteSnapshot(), state),
    );
    const login = TestBed.inject(Router).createUrlTree(['/acceso'], {
      queryParams: { returnUrl: state.url, sesionNoValida: '1' },
    });
    expect(await firstValueFrom(result as Observable<unknown>)).toEqual(login);
  });
});
