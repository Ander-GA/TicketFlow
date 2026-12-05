package com.tfg.ticketflow.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "asignaciones_validadores", uniqueConstraints = @UniqueConstraint(
        name = "uk_evento_validador", columnNames = {"evento_id", "validador_id"}))
public class AsignacionValidador {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    private Evento evento;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "validador_id", nullable = false)
    private Usuario validador;

    protected AsignacionValidador() {}
    public AsignacionValidador(Evento evento, Usuario validador) {
        this.evento = evento;
        this.validador = validador;
    }
    public Evento getEvento() { return evento; }
    public Usuario getValidador() { return validador; }
}
