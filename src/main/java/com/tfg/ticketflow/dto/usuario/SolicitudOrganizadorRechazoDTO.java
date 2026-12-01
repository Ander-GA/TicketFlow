package com.tfg.ticketflow.dto.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class SolicitudOrganizadorRechazoDTO {

    @NotBlank(message = "Debes indicar el motivo del rechazo")
    @Size(max = 500, message = "El motivo del rechazo no puede superar los 500 caracteres")
    private String motivo;

    public SolicitudOrganizadorRechazoDTO() {
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }
}
