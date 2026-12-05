package com.tfg.ticketflow.entity;

import java.time.Instant;
import java.time.LocalDateTime;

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
@Table(name = "usuarios", indexes = {
        @Index(name = "idx_usuarios_organizador_responsable", columnList = "organizador_responsable_id")
})
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, length = 150)
    private String apellidos;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Column(length = 20)
    private String telefono;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Rol rol;

    @Column(nullable = false)
    private LocalDateTime fechaRegistro;

    @Column(nullable = false)
    private Boolean emailVerificado = false;

    @Column(nullable = false)
    private Boolean activo = true;

    @Column(name = "codigo_verificacion_email_hash", unique = true, length = 64)
    private String codigoVerificacionEmailHash;

    @Column(name = "codigo_verificacion_email_expiracion")
    private Instant codigoVerificacionEmailExpiracion;

    @Column(name = "fecha_ultimo_envio_verificacion")
    private Instant fechaUltimoEnvioVerificacion;

    // Solo se asigna a cuentas VALIDADOR. Cada empleado pertenece a un organizador.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organizador_responsable_id")
    private Usuario organizadorResponsable;

    // Código aleatorio entregado al empleado: solo se guarda su SHA-256.
    @Column(name = "codigo_activacion_hash", unique = true, length = 64)
    private String codigoActivacionHash;

    @Column(name = "codigo_activacion_expiracion")
    private Instant codigoActivacionExpiracion;

    // Nullable para compatibilidad con cuentas anteriores a la fase 4.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_validador", length = 24)
    private EstadoValidador estadoValidador;

    @Column(name = "version_sesion")
    private Long versionSesion;

    public enum EstadoValidador { PENDIENTE, ACTIVO, SUSPENDIDO, ARCHIVADO }

    public EstadoValidador getEstadoValidador() {
        if (rol != Rol.VALIDADOR) return null;
        if (estadoValidador != null) return estadoValidador;
        if (Boolean.TRUE.equals(activo)) return EstadoValidador.ACTIVO;
        if (codigoActivacionHash != null) return EstadoValidador.PENDIENTE;
        // No sabemos si una cuenta antigua desactivada llegó a establecer contraseña.
        return EstadoValidador.ARCHIVADO;
    }
    public void setEstadoValidador(EstadoValidador estado) {
        this.estadoValidador = estado;
        this.activo = estado == EstadoValidador.ACTIVO;
    }
    public long getVersionSesion() { return versionSesion == null ? 0L : versionSesion; }
    public void invalidarSesiones() { this.versionSesion = getVersionSesion() + 1; }

    public enum Rol {
        ADMIN,
        ORGANIZADOR,
        COMPRADOR,
        VALIDADOR
    }

    public Usuario() {
    }

    public Usuario(String nombre, String apellidos, String email,
            String passwordHash, Rol rol, String telefono) {
        this.nombre = nombre;
        this.apellidos = apellidos;
        this.email = email;
        this.passwordHash = passwordHash;
        this.rol = rol;
        this.telefono = telefono;
        this.fechaRegistro = LocalDateTime.now();
        this.emailVerificado = false;
        this.activo = true;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getApellidos() { return apellidos; }
    public void setApellidos(String apellidos) { this.apellidos = apellidos; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public Rol getRol() { return rol; }
    public void setRol(Rol rol) { this.rol = rol; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }
    public Boolean getEmailVerificado() { return emailVerificado; }
    public void setEmailVerificado(Boolean emailVerificado) { this.emailVerificado = emailVerificado; }
    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }
    public String getCodigoVerificacionEmailHash() { return codigoVerificacionEmailHash; }
    public void setCodigoVerificacionEmailHash(String codigo) { this.codigoVerificacionEmailHash = codigo; }
    public Instant getCodigoVerificacionEmailExpiracion() { return codigoVerificacionEmailExpiracion; }
    public void setCodigoVerificacionEmailExpiracion(Instant fecha) { this.codigoVerificacionEmailExpiracion = fecha; }
    public Instant getFechaUltimoEnvioVerificacion() { return fechaUltimoEnvioVerificacion; }
    public void setFechaUltimoEnvioVerificacion(Instant fecha) { this.fechaUltimoEnvioVerificacion = fecha; }

    public Usuario getOrganizadorResponsable() { return organizadorResponsable; }
    public void setOrganizadorResponsable(Usuario organizadorResponsable) {
        this.organizadorResponsable = organizadorResponsable;
    }

    public String getCodigoActivacionHash() {
        return codigoActivacionHash;
    }

    public void setCodigoActivacionHash(String codigoActivacionHash) {
        this.codigoActivacionHash = codigoActivacionHash;
    }

    public Instant getCodigoActivacionExpiracion() {
        return codigoActivacionExpiracion;
    }

    public void setCodigoActivacionExpiracion(Instant codigoActivacionExpiracion) {
        this.codigoActivacionExpiracion = codigoActivacionExpiracion;
    }
}
