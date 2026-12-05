import { FormControl, FormGroup } from '@angular/forms';
import { PHONE_PATTERN, samePasswordValidator } from './field-validators';

describe('Validadores compatibles con Spring Boot', () => {
  it('admite teléfonos nacionales, internacionales y campo opcional', () => {
    for (const phone of ['', '600123456', '600 123 456', '+34600123456', '+34 600 123 456']) {
      expect(PHONE_PATTERN.test(phone)).toBe(true);
    }
  });

  it('rechaza letras y formatos inválidos', () => {
    for (const phone of ['string', '60012AB56', '12345', '++34600123456', '600-123-456']) {
      expect(PHONE_PATTERN.test(phone)).toBe(false);
    }
  });

  it('detecta la confirmación de contraseña diferente', () => {
    const group = new FormGroup({
      password: new FormControl('ClaveSegura123'),
      confirmPassword: new FormControl('Distinta123'),
    }, {validators: samePasswordValidator()});
    expect(group.hasError('passwordMismatch')).toBe(true);
    group.controls.confirmPassword.setValue('ClaveSegura123');
    expect(group.hasError('passwordMismatch')).toBe(false);
  });
});
