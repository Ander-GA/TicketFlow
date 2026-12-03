package com.tfg.ticketflow.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.tfg.ticketflow.entity.Compra;

public interface CompraRepository extends JpaRepository<Compra, Long> {

    Optional<Compra> findByReservaId(Long reservaId);

    List<Compra> findByCompradorIdOrderByFechaCompraDescIdDesc(Long compradorId);
}
