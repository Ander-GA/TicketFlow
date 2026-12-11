package com.tfg.ticketflow.entity;

import java.time.Instant;
import java.math.BigDecimal;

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

    // Precio realmente aplicado a EMISION/REVENTA. Null para operaciones sin precio registrado.
    @Column(name = "precio_operacion", precision = 10, scale = 2)
    private BigDecimal precioOperacion;

    // Solo se utiliza para un movimiento de VALIDACION exitoso.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "validador_id")
    private Usuario validador;

    private Instant notificacionLeida;

    public void marcarLeida(Instant ahora) { if (notificacionLeida == null) notificacionLeida = ahora; }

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

    public MovimientoEntrada(Entrada entrada, TipoMovimiento tipo,
            Usuario propietarioAnterior, Usuario propietarioNuevo, Instant fechaMovimiento,
            BigDecimal precioOperacion, Usuario validador) {
        this(entrada, tipo, propietarioAnterior, propietarioNuevo, fechaMovimiento);
        if (precioOperacion != null && precioOperacion.signum() < 0) {
            throw new IllegalArgumentException("El precio no puede ser negativo.");
        }
        if (validador != null && tipo != TipoMovimiento.VALIDACION) {
            throw new IllegalArgumentException("Solo una validación puede tener validador.");
        }
        this.precioOperacion = precioOperacion;
        this.validador = validador;
    }

    public Long getId() { return id; }
    public Entrada getEntrada() { return entrada; }
    public TipoMovimiento getTipo() { return tipo; }
    public Usuario getPropietarioAnterior() { return propietarioAnterior; }
    public Usuario getPropietarioNuevo() { return propietarioNuevo; }
    public Instant getFechaMovimiento() { return fechaMovimiento; }
    public BigDecimal getPrecioOperacion() { return precioOperacion; }
    public Usuario getValidador() { return validador; }
}
