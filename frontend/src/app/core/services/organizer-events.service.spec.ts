import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { OrganizerEventsService, EventDraft } from './organizer-events.service';

describe('OrganizerEventsService', () => {
  let api: OrganizerEventsService;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting()]});
    api = TestBed.inject(OrganizerEventsService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('crea un borrador con condiciones de venta y consulta solo los eventos propios', () => {
    const draft: EventDraft = {titulo: 'Festival', descripcion: 'Música', fechaInicio: '2030-03-01T18:00', fechaFin: null,
      ubicacion: 'Bilbao', direccion: 'Calle 1', aforoMaximo: 100, fechaInicioVentaGeneral: null,
      politicaPrecioReventa: 'PRECIO_ORIGINAL', porcentajeMaximoReventa: null, fechaLimiteReventa: null};
    api.create(draft).subscribe();
    const create = http.expectOne('/api/v1/eventos');
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual(draft);
    create.flush({id: 10, estado:'BORRADOR'});
    api.list().subscribe();
    const list = http.expectOne('/api/v1/eventos/mis-eventos');
    expect(list.request.method).toBe('GET');
    list.flush([]);
  });

  it('sube imagen como multipart con la clave archivo', () => {
    const image = new File(['jpg'], 'foto.jpg', {type:'image/jpeg'});
    api.image(1, image).subscribe();
    const req = http.expectOne('/api/v1/eventos/1/imagen');
    expect(req.request.method).toBe('POST');
    expect(req.request.body instanceof FormData).toBe(true);
    expect(req.request.body.get('archivo').name).toBe('foto.jpg');
    req.flush({id:1});
  });

  it('usa los endpoints privados para gestión de tipos, estados y asignación', () => {
    api.types(7).subscribe();
    http.expectOne('/api/v1/eventos/7/tipos-entrada/gestion').flush([]);
    api.toggleType(7,8,false).subscribe();
    const toggle = http.expectOne('/api/v1/eventos/7/tipos-entrada/8/activo');
    expect(toggle.request.body).toEqual({activo:false}); toggle.flush({});
    api.transition(7,'publicar').subscribe();
    const publish = http.expectOne('/api/v1/eventos/7/publicar');
    expect(publish.request.method).toBe('PATCH'); publish.flush({});
    api.assign(7,4,true).subscribe();
    const assign = http.expectOne('/api/v1/eventos/7/validadores/4');
    expect(assign.request.method).toBe('PUT'); assign.flush(null);
    api.assign(7,4,false).subscribe();
    const remove = http.expectOne('/api/v1/eventos/7/validadores/4');
    expect(remove.request.method).toBe('DELETE'); remove.flush(null);
    api.validatorEvents().subscribe();
    http.expectOne('/api/v1/validador/eventos').flush([]);
  });
});
