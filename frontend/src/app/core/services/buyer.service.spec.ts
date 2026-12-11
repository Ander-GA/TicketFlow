import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { BuyerService } from './buyer.service';
import { SessionStore } from '../auth/session.store';
import { countdown, remainingSeconds, type Reservation } from '../models/buyer.model';

describe('BuyerService', () => {
  let api: BuyerService;
  let http: HttpTestingController;
  const reservation = {id:1, eventoId:3, tipoEntradaId:4, nombreTipoEntrada:'General', cantidad:2,
    precioUnitario:15, importeTotal:30, fechaCreacion:'2026-12-06T10:00:00Z', fechaExpiracion:'2026-12-06T10:10:00Z', estado:'ACTIVA'} as const;
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),
      {provide:SessionStore,useValue:{usuario:()=>({id:7})}}]});
    api = TestBed.inject(BuyerService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => {http.verify();sessionStorage.clear();});
  it('retains the same idempotency key after an ambiguous network failure and stores it per account', () => {
    api.reserve(3,4,2).subscribe({error:()=>{}});
    const first = http.expectOne('/api/v1/reservas');
    expect(first.request.body.cantidad).toBe(2);
    const key = first.request.body.claveIdempotencia;
    expect(key.length).toBeGreaterThanOrEqual(16);
    expect(sessionStorage.getItem('ticketflow.reserve.v1:7:3:4:2')).toBe(key);
    first.error(new ProgressEvent('error'));
    api.reserve(3,4,2).subscribe(r=>expect(r.id).toBe(1));
    const retry = http.expectOne('/api/v1/reservas');
    expect(retry.request.body.claveIdempotencia).toBe(key);
    retry.flush(reservation);
    expect(sessionStorage.getItem('ticketflow.reserve.v1:7:3:4:2')).toBeNull();
    api.reserve(3,4,2).subscribe();
    const next = http.expectOne('/api/v1/reservas');
    expect(next.request.body.claveIdempotencia).not.toBe(key);
    next.flush(reservation);
  });
  it('uses a new key after a definitive rejection', () => {
    api.reserve(3,4,2).subscribe({error:()=>{}});
    const first = http.expectOne('/api/v1/reservas');
    const key = first.request.body.claveIdempotencia;
    first.flush({mensaje:'Sin plazas'}, {status:409,statusText:'Conflict'});
    api.reserve(3,4,2).subscribe();
    const retry = http.expectOne('/api/v1/reservas');
    expect(retry.request.body.claveIdempotencia).not.toBe(key);
    retry.flush(reservation);
  });
  it('confirms with reservation ID only, never the displayed price', () => {
    api.confirm(9).subscribe();
    const r = http.expectOne('/api/v1/compras');
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toEqual({reservaId:9});
    r.flush({id:5,entradas:[]});
  });
  it('calls own-resource endpoints and cancels the requested reservation', () => {
    api.reservations().subscribe(); http.expectOne('/api/v1/reservas/mis-reservas').flush([]);
    api.purchases().subscribe(); http.expectOne('/api/v1/compras/mis-compras').flush([]);
    api.tickets().subscribe(); http.expectOne('/api/v1/entradas/mis-entradas').flush([]);
    api.cancel(4).subscribe(); const r = http.expectOne('/api/v1/reservas/4/cancelar');
    expect(r.request.method).toBe('PATCH'); r.flush({...reservation,estado:'CANCELADA'});
  });
  it('requests the current QR only from the own ticket endpoint', () => {
    const qr = {imagen:'data:image/png;base64,AAAA'};
    api.qr(9).subscribe(result => expect(result).toEqual(qr));
    const r = http.expectOne('/api/v1/entradas/9/qr');
    expect(r.request.method).toBe('GET');
    r.flush(qr);
  });
  it('requests all resale filter types independently from the available groups', () => {
    api.resaleTypes(3).subscribe(types=>expect(types.map(t=>t.nombre)).toEqual(['General','VIP']));
    http.expectOne('/api/v1/eventos/3/reventas/tipos').flush([{id:4,nombre:'General'},{id:5,nombre:'VIP'}]);
  });
  it('reuses the resale purchase key after a network failure', () => {
    api.buyResale(3,4,10,2).subscribe({error:()=>{}});
    const first=http.expectOne('/api/v1/eventos/3/reventas/comprar');
    const key=first.request.body.clave;
    expect(first.request.body.cantidad).toBe(2);
    first.error(new ProgressEvent('error'));
    api.buyResale(3,4,10,2).subscribe(ids=>expect(ids).toEqual([1,2]));
    const retry=http.expectOne('/api/v1/eventos/3/reventas/comprar');
    expect(retry.request.body.clave).toBe(key);
    retry.flush([1,2]);
  });
  it('counts down from the server expiry; never extends deadline by refreshing', () => {
    expect(remainingSeconds(reservation,Date.parse('2026-12-06T10:08:59Z'))).toBe(61);
    expect(countdown(61)).toBe('01:01');
    expect(remainingSeconds(reservation,Date.parse(reservation.fechaExpiracion))).toBe(0);
    expect(remainingSeconds({...reservation,estado:'CONFIRMADA'} as Reservation,Date.parse(reservation.fechaCreacion))).toBe(0);
  });
});
