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
@Table(name = "movimientos_entrada", indexes = {
        @Index(name = "idx_movimiento_entrada_fecha", columnList = "entrada_id, fecha_movimiento")
})
public class MovimientoEntrada {

    public enum TipoMovimiento {
        EMISION, TRANSFERENCIA, REVENTA, VALIDACION, ANULACION
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entrada_id", nullable = false)
    private Entrada entrada;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoMovimiento tipo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "propietario_anterior_id")
    private Usuario propietarioAnterior;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "propietario_nuevo_id")
    private Usuario propietarioNuevo;

    @Column(name = "fecha_movimiento", nullable = false)
    private Instant fechaMovimiento;

    public MovimientoEntrada() {
    }

    public MovimientoEntrada(Entrada entrada, TipoMovimiento tipo,
            Usuario propietarioAnterior, Usuario propietarioNuevo, Instant fechaMovimiento) {
        this.entrada = entrada;
        this.tipo = tipo;
        this.propietarioAnterior = propietarioAnterior;
        this.propietarioNuevo = propietarioNuevo;
        this.fechaMovimiento = fechaMovimiento;
    }

    public Long getId() { return id; }
    public Entrada getEntrada() { return entrada; }
    public TipoMovimiento getTipo() { return tipo; }
    public Usuario getPropietarioAnterior() { return propietarioAnterior; }
    public Usuario getPropietarioNuevo() { return propietarioNuevo; }
    public Instant getFechaMovimiento() { return fechaMovimiento; }
}
