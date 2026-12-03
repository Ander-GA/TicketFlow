package com.tfg.ticketflow.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "compras")
public class Compra {

    public enum EstadoCompra {
        CONFIRMADA
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Una reserva origina, como máximo, una compra.
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reserva_id", nullable = false, unique = true)
    private Reserva reserva;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comprador_id", nullable = false)
    private Usuario comprador;

    @Column(name = "fecha_compra", nullable = false)
    private Instant fechaCompra;

    @Column(name = "importe_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal importeTotal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCompra estado;

    public Compra() {
    }

    public Compra(Reserva reserva, Instant fechaCompra) {
        this.reserva = reserva;
        this.comprador = reserva.getUsuario();
        this.fechaCompra = fechaCompra;
        this.importeTotal = reserva.getImporteTotal();
        this.estado = EstadoCompra.CONFIRMADA;
    }

    public Long getId() { return id; }
    public Reserva getReserva() { return reserva; }
    public Usuario getComprador() { return comprador; }
    public Instant getFechaCompra() { return fechaCompra; }
    public BigDecimal getImporteTotal() { return importeTotal; }
    public EstadoCompra getEstado() { return estado; }
}
