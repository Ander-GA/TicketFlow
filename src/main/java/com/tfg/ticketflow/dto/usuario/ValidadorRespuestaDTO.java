package com.tfg.ticketflow.dto.usuario;

import java.time.LocalDateTime;

import com.tfg.ticketflow.entity.Usuario;

public class ValidadorRespuestaDTO {

    private final Long id;
    private final String nombre;
    private final String apellidos;
    private final String email;
    private final String telefono;
    private final Boolean activo;
    private final Usuario.EstadoValidador estado;
    private final Boolean emailVerificado;
    private final LocalDateTime fechaRegistro;
    private final Long organizadorId;

    public ValidadorRespuestaDTO(Usuario validador) {
        this.id = validador.getId();
        this.nombre = validador.getNombre();
        this.apellidos = validador.getApellidos();
        this.email = validador.getEmail();
        this.telefono = validador.getTelefono();
        this.activo = validador.getActivo();
        this.estado = validador.getEstadoValidador();
        this.emailVerificado = validador.getEmailVerificado();
        this.fechaRegistro = validador.getFechaRegistro();
        this.organizadorId = validador.getOrganizadorResponsable().getId();
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getApellidos() { return apellidos; }
    public String getEmail() { return email; }
    public String getTelefono() { return telefono; }
    public Usuario.EstadoValidador getEstado() { return estado; }
    public Boolean getActivo() { return activo; }
    public Boolean getEmailVerificado() { return emailVerificado; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public Long getOrganizadorId() { return organizadorId; }
}
