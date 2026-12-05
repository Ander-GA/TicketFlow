import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Register } from './register';

describe('Formulario de registro', () => {
  let component: Register;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Register],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    component = TestBed.createComponent(Register).componentInstance;
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function datosValidos(): void {
    component.form.setValue({
      nombre: 'Ana', apellidos: 'Pérez', email: 'ana@example.test',
      telefono: '+34 600 123 456', password: 'ClaveSegura123', confirmPassword: 'ClaveSegura123',
    });
  }

  it('no envía al servidor teléfonos con letras', () => {
    datosValidos();
    component.form.controls.telefono.setValue('600ABCD56');
    component.submit();
    expect(component.form.controls.telefono.invalid).toBe(true);
    http.expectNone('/api/v1/usuarios/registro');
  });

  it('no envía contraseñas que no coinciden', () => {
    datosValidos();
    component.form.controls.confirmPassword.setValue('OtraClave123');
    component.submit();
    expect(component.form.hasError('passwordMismatch')).toBe(true);
    http.expectNone('/api/v1/usuarios/registro');
  });

  it('solo envía una petición si se pulsa dos veces durante el registro', () => {
    datosValidos();
    component.submit();
    component.submit();
    const request = http.expectOne('/api/v1/usuarios/registro');
    expect(request.request.body.telefono).toBe('+34 600 123 456');
    request.flush({mensaje: 'Ya existe una cuenta registrada con ese email.'}, {status: 400, statusText: 'Bad Request'});
    expect(component.loading()).toBe(false);
    expect(component.error()).toContain('Ya existe una cuenta');
  });
});
