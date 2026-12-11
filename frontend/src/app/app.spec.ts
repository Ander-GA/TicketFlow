import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { App } from './app';
import { routes } from './app.routes';

describe('App', () => {
  it('muestra la navegación principal de TicketFlow', async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('TicketFlow');
    expect(fixture.nativeElement.textContent).toContain('Explorar eventos');
  });

  it('confirma el código del enlace de Spring Boot y lo retira de la URL', async () => {
    TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const router = TestBed.inject(Router);
    const http = TestBed.inject(HttpTestingController);
    const codigo = 'A'.repeat(43);

    await router.navigateByUrl('/?verificarEmail=' + codigo);
    expect(router.url).toBe('/verificar-email?codigo=' + codigo);
    fixture.detectChanges();
    const request = http.expectOne('/api/v1/usuarios/verificacion-email/confirmar');
    expect(request.request.body).toEqual({ codigo });
    request.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect(router.url).toBe('/verificar-email');
    expect(fixture.nativeElement.textContent).toContain('Correo verificado');
    http.verify();
  });
});
