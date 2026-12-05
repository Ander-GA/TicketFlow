import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { EventsService } from './events.service';

describe('EventsService', () => {
  let service: EventsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(EventsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('consulta el catálogo con filtros escapados correctamente', () => {
    service.listar({ titulo: 'Concierto & Rock', ubicacion: 'Bilbao' }).subscribe(resultado => {
      expect(resultado).toEqual([]);
    });
    const request = http.expectOne(req => req.method === 'GET' && req.url === '/api/v1/eventos');
    expect(request.request.params.get('titulo')).toBe('Concierto & Rock');
    expect(request.request.params.get('ubicacion')).toBe('Bilbao');
    request.flush([]);
  });

  it('consulta modalidades y su disponibilidad sin modificar el backend', () => {
    service.listarTipos(3).subscribe(resultado => expect(resultado).toEqual([]));
    http.expectOne('/api/v1/eventos/3/tipos-entrada').flush([]);

    service.disponibilidad(3, 5).subscribe(resultado => expect(resultado.plazasDisponibles).toBe(7));
    http.expectOne('/api/v1/eventos/3/tipos-entrada/5/disponibilidad').flush({
      eventoId: 3, tipoEntradaId: 5, cantidadTotal: 10, plazasComprometidas: 3,
      plazasDisponibles: 7, fechaInicioVenta: null, ventaAbierta: true,
    });
  });
});
