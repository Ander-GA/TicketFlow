package com.tfg.ticketflow.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.tfg.ticketflow.entity.Usuario;

import jakarta.persistence.LockModeType;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

        Optional<Usuario> findByEmail(String email);

        boolean existsByEmail(String email);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        Optional<Usuario> findByCodigoVerificacionEmailHash(String codigoVerificacionEmailHash);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        Optional<Usuario> findBloqueadoByEmail(String email);

        // Se utiliza durante la resolución de solicitudes de organizador.
        // Lista los empleados de un organizador, sin exponer los de otra empresa.
        // El bloqueo impide utilizar el mismo código en dos activaciones concurrentes.
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        Optional<Usuario> findByCodigoActivacionHash(String codigoActivacionHash);

        List<Usuario> findByRolAndOrganizadorResponsableIdOrderByIdAsc(
                Usuario.Rol rol, Long organizadorId);

        // Busca al empleado con bloqueo para desactivar una cuenta sin datos obsoletos.
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("""
                SELECT u FROM Usuario u
                WHERE u.id = :validadorId AND u.rol = :rol
                AND u.organizadorResponsable.id = :organizadorId
                """)
        Optional<Usuario> bloquearValidadorDelOrganizador(
                @Param("validadorId") Long validadorId,
                @Param("organizadorId") Long organizadorId,
                @Param("rol") Usuario.Rol rol);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT u FROM Usuario u WHERE u.id = :id")
        Optional<Usuario> bloquearPorId(@Param("id") Long id);
}
