package com.tfg.ticketflow.dto.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class ConfirmacionVerificacionEmailDTO {
    @NotBlank
    @Pattern(regexp = "[A-Za-z0-9_-]{43}")
    private String codigo;
    public ConfirmacionVerificacionEmailDTO() {}
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
}
