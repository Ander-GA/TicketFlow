package com.tfg.ticketflow.dto.usuario;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public class SolicitudVerificacionEmailDTO {
    @NotBlank @Email private String email;
    public SolicitudVerificacionEmailDTO() {}
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
