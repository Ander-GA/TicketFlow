package com.tfg.ticketflow.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.tfg.ticketflow.entity.MovimientoEntrada;

public interface MovimientoEntradaRepository extends JpaRepository<MovimientoEntrada, Long> {

    List<MovimientoEntrada> findByPropietarioNuevoIdAndTipoAndNotificacionLeidaIsNull(Long id, MovimientoEntrada.TipoMovimiento tipo);

    List<MovimientoEntrada> findByEntradaIdOrderByFechaMovimientoAscIdAsc(Long entradaId);
}
