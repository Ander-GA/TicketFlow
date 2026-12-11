package com.tfg.ticketflow.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.tfg.ticketflow.entity.SolicitudOrganizador;
import com.tfg.ticketflow.entity.SolicitudOrganizador.EstadoSolicitud;

import jakarta.persistence.LockModeType;

public interface SolicitudOrganizadorRepository extends JpaRepository<SolicitudOrganizador, Long> {

    @EntityGraph(attributePaths = {"solicitante", "administrador"})
    List<SolicitudOrganizador> findAllByOrderByFechaSolicitudDescIdDesc();

    boolean existsBySolicitanteIdAndEstado(Long solicitanteId, EstadoSolicitud estado);

    @EntityGraph(attributePaths = {"solicitante", "administrador"})
    List<SolicitudOrganizador> findBySolicitanteIdOrderByFechaSolicitudDescIdDesc(Long solicitanteId);

    @EntityGraph(attributePaths = {"solicitante", "administrador"})
    List<SolicitudOrganizador> findByEstadoOrderByFechaSolicitudAscIdAsc(EstadoSolicitud estado);

    // Primero identificamos al solicitante; después bloqueamos su fila.
    @Query("SELECT s.solicitante.id FROM SolicitudOrganizador s WHERE s.id = :id")
    Optional<Long> obtenerSolicitanteId(@Param("id") Long id);

    // Siempre se invoca después de bloquear al usuario solicitante.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SolicitudOrganizador s WHERE s.id = :id")
    Optional<SolicitudOrganizador> buscarParaResolver(@Param("id") Long id);
}
