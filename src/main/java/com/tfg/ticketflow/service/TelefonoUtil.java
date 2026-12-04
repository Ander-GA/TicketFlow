package com.tfg.ticketflow.service;

/** Valida y normaliza telefonos nacionales/internacionales a un formato sin espacios. */
public final class TelefonoUtil {

    private TelefonoUtil() {
    }

    public static String normalizar(String telefono) {
        if (telefono == null || telefono.isBlank()) {
            return null;
        }
        String valor = telefono.trim();
        // De 9 a 15 digitos, con prefijo '+' opcional y espacios interiores opcionales.
        if (!valor.matches("\\+?(?:[0-9] ?){8,14}[0-9]")) {
            throw new IllegalArgumentException(
                    "El telefono debe contener entre 9 y 15 digitos y no puede incluir letras.");
        }
        return valor.replace(" ", "");
    }
}
