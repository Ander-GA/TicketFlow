import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { RolesService } from './roles.service';

describe('RolesService', () => {
  let api: RolesService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting()]});
    api = TestBed.inject(RolesService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('envía el motivo como DTO al solicitar rol de organizador', () => {
    api.apply('Organizar conciertos').subscribe();
    const request = http.expectOne('/api/v1/usuarios/solicitudes-organizador');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({motivo: 'Organizar conciertos'});
    request.flush({id: 1});
  });

  it('consulta las pendientes y permite revisar el historial por solicitante', () => {
    api.pending().subscribe();
    const inbox = http.expectOne('/api/v1/admin/solicitudes-organizador');
    expect(inbox.request.method).toBe('GET');
    inbox.flush([]);
    api.history(14).subscribe();
    const history = http.expectOne('/api/v1/admin/solicitudes-organizador/historial/14');
    expect(history.request.method).toBe('GET');
    history.flush([]);
  });

  it('consulta también las solicitudes resueltas mediante el filtro todas', () => {
    api.allRequests().subscribe(items=>expect(items.length).toBe(2));
    const req=http.expectOne('/api/v1/admin/solicitudes-organizador?todas=true');
    expect(req.request.method).toBe('GET');
    req.flush([{id:1,estado:'APROBADA'},{id:2,estado:'RECHAZADA'}]);
  });

  it('envía el rechazo al endpoint correcto con su motivo obligatorio', () => {
    api.reject(3, 'Información insuficiente').subscribe();
    const request = http.expectOne('/api/v1/admin/solicitudes-organizador/3/rechazar');
    expect(request.request.method).toBe('PATCH');
    expect(request.request.body).toEqual({motivo: 'Información insuficiente'});
    request.flush({id: 3});
  });

  it('crea un validador sin asignarle una contraseña', () => {
    api.createValidator({nombre: 'Sara', apellidos: 'Pérez', email: 'sara@example.com', telefono: null}).subscribe();
    const request = http.expectOne('/api/v1/organizador/validadores');
    expect(request.request.method).toBe('POST');
    expect(Object.prototype.hasOwnProperty.call(request.request.body, 'password')).toBe(false);
    expect(request.request.body.telefono).toBeNull();
    request.flush({id: 33, codigoActivacion: 'a'.repeat(43)});
  });

  it('la activación pública solo envía el código y contraseña nueva', () => {
    api.activateValidator('a'.repeat(43), 'Secreto-123').subscribe();
    const request = http.expectOne('/api/v1/validadores/activar');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({codigo: 'a'.repeat(43), passwordNueva: 'Secreto-123'});
    request.flush({id: 33});
  });
  it('separa suspensión, reactivación, archivado y recuperación', () => {
    for (const [action, request] of [
      ['suspender', api.suspendValidator(7)],
      ['reactivar', api.reactivateValidator(7)],
      ['archivar', api.archiveValidator(7)],
      ['recuperar', api.recoverValidator(7)],
    ] as const) {
      request.subscribe();
      const r = http.expectOne('/api/v1/organizador/validadores/7/' + action);
      expect(r.request.method).toBe(action === 'recuperar' ? 'POST' : 'PATCH');
      r.flush({});
    }
  });
});
