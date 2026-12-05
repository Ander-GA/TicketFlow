import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthService } from './auth.service';
import { SessionStore } from '../auth/session.store';
import { authInterceptor } from '../auth/auth.interceptor';
import type { AuthResponse, UserProfile } from '../models/auth.model';

const usuario: UserProfile = {
  id: 21, nombre: 'Ana', apellidos: 'Pérez', email: 'ana@example.test', telefono: null,
  rol: 'COMPRADOR', fechaRegistro: '2026-12-05T13:00:00', emailVerificado: false,
};
const jwt = 'eyJhbGciOiJIUzI1NiJ9.' + btoa(JSON.stringify({exp: Math.floor(Date.now()/1000) + 3600}))
  .replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_') + '.firma';
const respuesta: AuthResponse = { accessToken: jwt, tokenType: 'Bearer', usuario };

describe('AuthService e interceptor', () => {
  let api: AuthService;
  let store: SessionStore;
  let http: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting(),
      ],
    });
    api = TestBed.inject(AuthService);
    store = TestBed.inject(SessionStore);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => { http.verify(); store.clear(); });

  it('login correcto guarda sesión, y /perfil recibe el JWT', () => {
    api.login('ana@example.test', 'ClaveSegura123').subscribe();
    const login = http.expectOne('/api/v1/auth/login');
    expect(login.request.headers.has('Authorization')).toBe(false);
    login.flush(respuesta);
    expect(store.usuario()?.nombre).toBe('Ana');
    api.refreshProfile().subscribe();
    const perfil = http.expectOne('/api/v1/usuarios/perfil');
    expect(perfil.request.headers.get('Authorization')).toBe('Bearer ' + jwt);
    perfil.flush({...usuario, nombre: 'Ana María'});
    expect(store.usuario()?.nombre).toBe('Ana María');
  });

  it('rechaza login incorrecto sin guardar sesión', () => {
    api.login('ana@example.test', 'incorrecta').subscribe({error: () => {}});
    http.expectOne('/api/v1/auth/login').flush({mensaje: 'Correo o contraseña incorrectos.'}, {status: 401, statusText: 'Unauthorized'});
    expect(store.token()).toBeNull();
  });

  it('una petición protegida que recibe 401 limpia la sesión', () => {
    store.start(respuesta);
    api.refreshProfile().subscribe({error: () => {}});
    http.expectOne('/api/v1/usuarios/perfil').flush({}, {status: 401, statusText: 'Unauthorized'});
    expect(store.authenticated()).toBe(false);
  });

  it('un 401 de una sesión anterior conserva la sesión actual', () => {
    store.start(respuesta);
    api.refreshProfile().subscribe({error: () => {}});
    const perfil = http.expectOne('/api/v1/usuarios/perfil');

    const nuevoToken = jwt.replace('.firma', '.firma-nueva');
    store.start({...respuesta, accessToken: nuevoToken});
    perfil.flush({}, {status: 401, statusText: 'Unauthorized'});

    expect(store.token()).toBe(nuevoToken);
  });

  it('el cambio de contraseña cierra la sesión al confirmar el backend', () => {
    store.start(respuesta);
    api.changePassword({passwordActual: 'ClaveSegura123', passwordNueva: 'NuevaClave123'}).subscribe();
    const request = http.expectOne('/api/v1/usuarios/perfil/password');
    expect(request.request.method).toBe('PUT');
    expect(request.request.headers.get('Authorization')).toBe('Bearer ' + jwt);
    request.flush(null, {status: 204, statusText: 'No Content'});
    expect(store.token()).toBeNull();
  });

  it('registro transmite teléfono nulo y no envía autorización', () => {
    api.register({nombre: 'Ana', apellidos: 'Pérez', email: 'ana@example.test', password: 'ClaveSegura123', telefono: null}).subscribe();
    const request = http.expectOne('/api/v1/usuarios/registro');
    expect(request.request.body.telefono).toBeNull();
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush(usuario);
  });

  it('un código de verificación se envía por POST', () => {
    api.confirmVerification('A'.repeat(43)).subscribe();
    const request = http.expectOne('/api/v1/usuarios/verificacion-email/confirmar');
    expect(request.request.method).toBe('POST');
    expect(request.request.body.codigo).toBe('A'.repeat(43));
    request.flush(null, {status: 204, statusText: 'No Content'});
  });
});
