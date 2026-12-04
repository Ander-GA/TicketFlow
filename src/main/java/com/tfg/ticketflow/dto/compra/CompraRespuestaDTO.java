package com.tfg.ticketflow.dto.compra;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.tfg.ticketflow.entity.Compra;
import com.tfg.ticketflow.entity.Compra.EstadoCompra;
import com.tfg.ticketflow.entity.Entrada;

public class CompraRespuestaDTO {

    private final Long id;
    private final Long reservaId;
    private final Long compradorId;
    private final Instant fechaCompra;
    private final BigDecimal importeTotal;
    private final EstadoCompra estado;
    private final List<EntradaRespuestaDTO> entradas;

    public CompraRespuestaDTO(Compra compra, List<Entrada> entradas) {
        this(compra, entradas, true);
    }

    public CompraRespuestaDTO(Compra compra, List<Entrada> entradas, boolean incluirCodigos) {
        this.id = compra.getId();
        this.reservaId = compra.getReserva().getId();
        this.compradorId = compra.getComprador().getId();
        this.fechaCompra = compra.getFechaCompra();
        this.importeTotal = compra.getImporteTotal();
        this.estado = compra.getEstado();
        this.entradas = entradas.stream().map(e -> new EntradaRespuestaDTO(e,
                incluirCodigos && e.getPropietario().getId().equals(compra.getComprador().getId()))).toList();
    }

    public Long getId() { return id; }
    public Long getReservaId() { return reservaId; }
    public Long getCompradorId() { return compradorId; }
    public Instant getFechaCompra() { return fechaCompra; }
    public BigDecimal getImporteTotal() { return importeTotal; }
    public EstadoCompra getEstado() { return estado; }
    public List<EntradaRespuestaDTO> getEntradas() { return entradas; }
}
