package com.tfg.ticketflow.dto.usuario;

import java.time.Instant;

import com.tfg.ticketflow.entity.Usuario;

// La respuesta de alta/regeneración incorpora el código UNA SOLA VEZ.
// La consulta normal de empleados usa ValidadorRespuestaDTO y nunca expone el código.
public class ValidadorCreacionRespuestaDTO extends ValidadorRespuestaDTO {

    private final String codigoActivacion;
    private final Instant fechaExpiracionCodigo;

    public ValidadorCreacionRespuestaDTO(Usuario validador, String codigoActivacion) {
        super(validador);
        this.codigoActivacion = codigoActivacion;
        this.fechaExpiracionCodigo = validador.getCodigoActivacionExpiracion();
    }

    public String getCodigoActivacion() { return codigoActivacion; }
    public Instant getFechaExpiracionCodigo() { return fechaExpiracionCodigo; }
}
