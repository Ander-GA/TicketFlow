package com.tfg.ticketflow.dto.usuario;

import java.time.Instant;

import com.tfg.ticketflow.entity.SolicitudOrganizador;
import com.tfg.ticketflow.entity.SolicitudOrganizador.EstadoSolicitud;
import com.tfg.ticketflow.entity.Usuario;

public class SolicitudOrganizadorRespuestaDTO {

    private final Long id;
    private final Long solicitanteId;
    private final String nombreSolicitante;
    private final String emailSolicitante;
    private final String motivo;
    private final EstadoSolicitud estado;
    private final Instant fechaSolicitud;
    private final Instant fechaResolucion;
    private final Long administradorId;
    private final String nombreAdministrador;
    private final String observacionResolucion;

    public SolicitudOrganizadorRespuestaDTO(SolicitudOrganizador solicitud) {
        Usuario solicitante = solicitud.getSolicitante();
        Usuario administrador = solicitud.getAdministrador();

        this.id = solicitud.getId();
        this.solicitanteId = solicitante.getId();
        this.nombreSolicitante = solicitante.getNombre() + " " + solicitante.getApellidos();
        this.emailSolicitante = solicitante.getEmail();
        this.motivo = solicitud.getMotivo();
        this.estado = solicitud.getEstado();
        this.fechaSolicitud = solicitud.getFechaSolicitud();
        this.fechaResolucion = solicitud.getFechaResolucion();
        this.administradorId = administrador == null ? null : administrador.getId();
        this.nombreAdministrador = administrador == null ? null
                : administrador.getNombre() + " " + administrador.getApellidos();
        this.observacionResolucion = solicitud.getObservacionResolucion();
    }

    public Long getId() { return id; }
    public Long getSolicitanteId() { return solicitanteId; }
    public String getNombreSolicitante() { return nombreSolicitante; }
    public String getEmailSolicitante() { return emailSolicitante; }
    public String getMotivo() { return motivo; }
    public EstadoSolicitud getEstado() { return estado; }
    public Instant getFechaSolicitud() { return fechaSolicitud; }
    public Instant getFechaResolucion() { return fechaResolucion; }
    public Long getAdministradorId() { return administradorId; }
    public String getNombreAdministrador() { return nombreAdministrador; }
    public String getObservacionResolucion() { return observacionResolucion; }
}
