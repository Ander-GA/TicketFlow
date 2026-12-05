import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

// Misma sintaxis de teléfono que el backend (UsuarioRegistroDTO y PerfilActualizacionDTO).
export const PHONE_PATTERN = /^\s*$|^\s*\+?(?:[0-9] ?){8,14}[0-9]\s*$/;

export const notBlank: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  return typeof control.value === 'string' && !control.value.trim() ? {required: true} : null;
};

export function samePasswordValidator(passwordField = 'password', confirmField = 'confirmPassword'): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    const password = group.get(passwordField)?.value;
    const confirm = group.get(confirmField)?.value;
    return password === confirm ? null : {passwordMismatch: true};
  };
}
