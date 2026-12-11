package com.tfg.ticketflow.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.tfg.ticketflow.entity.Entrada;
import com.tfg.ticketflow.entity.Entrada.EstadoEntrada;

public interface EntradaRepository extends JpaRepository<Entrada, Long> {

    @org.springframework.data.jpa.repository.Query("select e.evento.id from Entrada e where e.id=:id")
    Optional<Long> eventoId(Long id);

    Optional<Entrada> findByCodigo(String codigo);

    @EntityGraph(attributePaths = {"evento", "propietario"})
    Optional<Entrada> findByIdAndPropietarioId(Long id, Long propietarioId);

    @EntityGraph(attributePaths = {"compra", "evento", "tipoEntrada", "propietario"})
    List<Entrada> findByCompraIdOrderByIdAsc(Long compraId);

    @EntityGraph(attributePaths = {"compra", "evento", "tipoEntrada", "propietario"})
    List<Entrada> findByPropietarioIdOrderByIdDesc(Long propietarioId);

    @EntityGraph(attributePaths = {"propietario"})
    List<Entrada> findByEventoIdAndEstado(Long eventoId, EstadoEntrada estado);
}
