package com.tfg.ticketflow.dto.compra;

import java.time.Instant;

import com.tfg.ticketflow.entity.Entrada;
import com.tfg.ticketflow.entity.Entrada.EstadoEntrada;

public class EntradaRespuestaDTO {

    private final Long id;
    private final String codigo;
    private final Long compraId;
    private final Long eventoId;
    private final String tituloEvento;
    private final Long tipoEntradaId;
    private final String nombreTipoEntrada;
    private final Long propietarioId;
    private final EstadoEntrada estado;
    private final Instant fechaEmision;

    public EntradaRespuestaDTO(Entrada entrada) {
        this(entrada, true);
    }

    public EntradaRespuestaDTO(Entrada entrada, boolean incluirCodigo) {
        this.id = entrada.getId();
        this.codigo = incluirCodigo ? entrada.getCodigo() : null;
        this.compraId = entrada.getCompra().getId();
        this.eventoId = entrada.getEvento().getId();
        this.tituloEvento = entrada.getEvento().getTitulo();
        this.tipoEntradaId = entrada.getTipoEntrada().getId();
        this.nombreTipoEntrada = entrada.getTipoEntrada().getNombre();
        this.propietarioId = entrada.getPropietario().getId();
        this.estado = entrada.getEstado();
        this.fechaEmision = entrada.getFechaEmision();
    }

    public Long getId() { return id; }
    public String getCodigo() { return codigo; }
    public Long getCompraId() { return compraId; }
    public Long getEventoId() { return eventoId; }
    public String getTituloEvento() { return tituloEvento; }
    public Long getTipoEntradaId() { return tipoEntradaId; }
    public String getNombreTipoEntrada() { return nombreTipoEntrada; }
    public Long getPropietarioId() { return propietarioId; }
    public EstadoEntrada getEstado() { return estado; }
    public Instant getFechaEmision() { return fechaEmision; }
}
