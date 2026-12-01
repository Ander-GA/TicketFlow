package com.tfg.ticketflow.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "solicitudes_organizador", indexes = {
        @Index(name = "idx_solicitud_estado_fecha", columnList = "estado, fecha_solicitud"),
        @Index(name = "idx_solicitud_solicitante_estado", columnList = "solicitante_id, estado")
})
public class SolicitudOrganizador {

    public enum EstadoSolicitud {
        PENDIENTE, APROBADA, RECHAZADA
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "solicitante_id", nullable = false)
    private Usuario solicitante;

    @Column(nullable = false, length = 500)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoSolicitud estado;

    @Column(name = "fecha_solicitud", nullable = false)
    private Instant fechaSolicitud;

    @Column(name = "fecha_resolucion")
    private Instant fechaResolucion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "administrador_id")
    private Usuario administrador;

    @Column(name = "observacion_resolucion", length = 500)
    private String observacionResolucion;

    public SolicitudOrganizador() {
    }

    public SolicitudOrganizador(Usuario solicitante, String motivo, Instant fechaSolicitud) {
        this.solicitante = solicitante;
        this.motivo = motivo;
        this.fechaSolicitud = fechaSolicitud;
        this.estado = EstadoSolicitud.PENDIENTE;
    }

    public void aprobar(Usuario administrador, Instant fechaResolucion) {
        this.estado = EstadoSolicitud.APROBADA;
        this.administrador = administrador;
        this.fechaResolucion = fechaResolucion;
        this.observacionResolucion = null;
    }

    public void rechazar(Usuario administrador, String observacion, Instant fechaResolucion) {
        this.estado = EstadoSolicitud.RECHAZADA;
        this.administrador = administrador;
        this.fechaResolucion = fechaResolucion;
        this.observacionResolucion = observacion;
    }

    public Long getId() { return id; }
    public Usuario getSolicitante() { return solicitante; }
    public String getMotivo() { return motivo; }
    public EstadoSolicitud getEstado() { return estado; }
    public Instant getFechaSolicitud() { return fechaSolicitud; }
    public Instant getFechaResolucion() { return fechaResolucion; }
    public Usuario getAdministrador() { return administrador; }
    public String getObservacionResolucion() { return observacionResolucion; }
}
