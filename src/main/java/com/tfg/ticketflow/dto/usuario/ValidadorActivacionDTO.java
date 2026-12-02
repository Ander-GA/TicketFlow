package com.tfg.ticketflow.dto.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class ValidadorActivacionDTO {

    @NotBlank(message = "El código de activación es obligatorio")
    @Pattern(regexp = "[A-Za-z0-9_-]{43}", message = "El código de activación no es válido")
    private String codigo;

    @NotBlank(message = "La contraseña es obligatoria")
    @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
    private String passwordNueva;

    public ValidadorActivacionDTO() {
    }

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getPasswordNueva() { return passwordNueva; }
    public void setPasswordNueva(String passwordNueva) { this.passwordNueva = passwordNueva; }
}
