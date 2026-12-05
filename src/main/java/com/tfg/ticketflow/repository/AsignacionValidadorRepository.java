package com.tfg.ticketflow.repository;

import com.tfg.ticketflow.entity.AsignacionValidador;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AsignacionValidadorRepository extends JpaRepository<AsignacionValidador, Long> {
    List<AsignacionValidador> findByEventoId(Long eventoId);
    List<AsignacionValidador> findByValidadorId(Long validadorId);
    Optional<AsignacionValidador> findByEventoIdAndValidadorId(Long eventoId, Long validadorId);
}
