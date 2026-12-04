package com.tfg.ticketflow.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.tfg.ticketflow.entity.Entrada;
import com.tfg.ticketflow.entity.Entrada.EstadoEntrada;

public interface EntradaRepository extends JpaRepository<Entrada, Long> {

    @EntityGraph(attributePaths = {"compra", "evento", "tipoEntrada", "propietario"})
    List<Entrada> findByCompraIdOrderByIdAsc(Long compraId);

    @EntityGraph(attributePaths = {"compra", "evento", "tipoEntrada", "propietario"})
    List<Entrada> findByPropietarioIdOrderByIdDesc(Long propietarioId);

    @EntityGraph(attributePaths = {"propietario"})
    List<Entrada> findByEventoIdAndEstado(Long eventoId, EstadoEntrada estado);
}
