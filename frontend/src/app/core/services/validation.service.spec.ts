import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ValidationService } from './validation.service';

describe('ValidationService', () => {
  let api: ValidationService;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({providers:[provideHttpClient(), provideHttpClientTesting()]});
    api = TestBed.inject(ValidationService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('envía el código como texto al evento seleccionado', () => {
    api.validate(5,'TF2:abcd').subscribe();
    const r = http.expectOne('/api/v1/validador/eventos/5/validar');
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toEqual({codigo:'TF2:abcd'});
    r.flush({entradaId:1,tipoEntrada:'VIP'});
  });
  it('envía exclusivamente los píxeles de la captura', () => {
    const pixels = new ArrayBuffer(480*480);
    api.scan(7,pixels).subscribe();
    const r = http.expectOne('/api/v1/validador/eventos/7/escanear');
    expect(r.request.method).toBe('POST');
    expect(r.request.headers.get('Content-Type')).toBe('application/octet-stream');
    expect(r.request.body).toBe(pixels);
    r.flush({entradaId:1});
  });
});
