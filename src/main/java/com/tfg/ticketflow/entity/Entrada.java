package com.tfg.ticketflow.entity;

import java.time.Instant;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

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
@Table(name = "entradas", indexes = {
        @Index(name = "idx_entrada_propietario", columnList = "propietario_id"),
        @Index(name = "idx_entrada_evento_estado", columnList = "evento_id, estado")
})
public class Entrada {

    public enum EstadoEntrada {
        VIGENTE, UTILIZADA, ANULADA
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Credencial opaca del titular actual; se renueva al cambiar de propietario.
    @Column(nullable = false, unique = true, length = 36)
    private String codigo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "compra_id", nullable = false)
    private Compra compra;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    private Evento evento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tipo_entrada_id", nullable = false)
    private TipoEntrada tipoEntrada;

    // Inicialmente propietario = comprador. Transferencias y reventas lo cambiarán.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "propietario_id", nullable = false)
    private Usuario propietario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoEntrada estado;

    @Column(name = "fecha_emision", nullable = false)
    private Instant fechaEmision;

    public Entrada() {
    }

    public Entrada(Compra compra, Reserva reserva, Instant fechaEmision) {
        this.codigo = UUID.randomUUID().toString();
        this.compra = compra;
        this.evento = reserva.getEvento();
        this.tipoEntrada = reserva.getTipoEntrada();
        this.propietario = reserva.getUsuario();
        this.estado = EstadoEntrada.VIGENTE;
        this.fechaEmision = fechaEmision;
    }

    public BigDecimal getPrecioOriginal() { return compra.getReserva().getPrecioUnitario(); }

    // Mismo cálculo para informar al titular y validar la publicación.
    public BigDecimal getPrecioMaximoReventa() {
        BigDecimal original = getPrecioOriginal();
        return switch (evento.getPoliticaPrecioReventa()) {
            case PRECIO_ORIGINAL -> original;
            case PORCENTAJE_MAXIMO -> original.multiply(BigDecimal.ONE.add(
                    java.util.Optional.ofNullable(evento.getPorcentajeMaximoReventa())
                            .orElse(BigDecimal.ZERO).movePointLeft(2))).setScale(2, RoundingMode.DOWN);
            case SIN_LIMITE -> null;
        };
    }

    public Long getId() { return id; }
    public String getCodigo() { return codigo; }
    public Compra getCompra() { return compra; }
    public Evento getEvento() { return evento; }
    public TipoEntrada getTipoEntrada() { return tipoEntrada; }
    public Usuario getPropietario() { return propietario; }
    public EstadoEntrada getEstado() { return estado; }
    public void setEstado(EstadoEntrada estado) { this.estado = estado; }
    public void setPropietario(Usuario propietario) {
        if (!java.util.Objects.equals(this.propietario.getId(), propietario.getId())) {
            this.codigo = UUID.randomUUID().toString();
        }
        this.propietario = propietario;
    }
    public Instant getFechaEmision() { return fechaEmision; }
}
