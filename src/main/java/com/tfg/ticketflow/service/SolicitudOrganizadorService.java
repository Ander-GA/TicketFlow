package com.tfg.ticketflow.service;

import java.time.Clock;
import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tfg.ticketflow.dto.usuario.SolicitudOrganizadorRespuestaDTO;
import com.tfg.ticketflow.entity.SolicitudOrganizador;
import com.tfg.ticketflow.entity.SolicitudOrganizador.EstadoSolicitud;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.exception.ConflictoNegocioException;
import com.tfg.ticketflow.exception.RecursoNoEncontradoException;
import com.tfg.ticketflow.repository.SolicitudOrganizadorRepository;
import com.tfg.ticketflow.repository.UsuarioRepository;

@Service
public class SolicitudOrganizadorService {

    private final SolicitudOrganizadorRepository solicitudRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    public SolicitudOrganizadorService(SolicitudOrganizadorRepository solicitudRepository,
            UsuarioRepository usuarioRepository, Clock reservasClock) {
        this.solicitudRepository = solicitudRepository;
        this.usuarioRepository = usuarioRepository;
        this.clock = reservasClock;
    }

    // Una sola solicitud pendiente por comprador, incluso ante peticiones simultáneas.
    @Transactional
    public SolicitudOrganizadorRespuestaDTO solicitar(String email, String motivo) {
        String motivoNormalizado = normalizarTexto(motivo, "El motivo es obligatorio.");

        Usuario comprador = usuarioRepository.findBloqueadoByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el usuario."));

        if (!Boolean.TRUE.equals(comprador.getActivo())
                || comprador.getRol() != Usuario.Rol.COMPRADOR) {
            throw new ConflictoNegocioException("Solo un comprador activo puede presentar la solicitud.");
        }

        if (!Boolean.TRUE.equals(comprador.getEmailVerificado())) {
            throw new ConflictoNegocioException("Debes verificar tu correo electrónico antes de solicitar el rol de organizador.");
        }

        if (solicitudRepository.existsBySolicitanteIdAndEstado(
                comprador.getId(), EstadoSolicitud.PENDIENTE)) {
            throw new ConflictoNegocioException("Ya tienes una solicitud pendiente de resolución.");
        }

        SolicitudOrganizador solicitud = new SolicitudOrganizador(
                comprador, motivoNormalizado, clock.instant());

        return new SolicitudOrganizadorRespuestaDTO(solicitudRepository.save(solicitud));
    }

    @Transactional(readOnly = true)
    public List<SolicitudOrganizadorRespuestaDTO> obtenerMisSolicitudes(String email) {
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el usuario."));

        if (!Boolean.TRUE.equals(usuario.getActivo())
                || (usuario.getRol() != Usuario.Rol.COMPRADOR && usuario.getRol() != Usuario.Rol.ORGANIZADOR)) {
            throw new AccessDeniedException("No tienes permisos para consultar solicitudes propias.");
        }

        return solicitudRepository.findBySolicitanteIdOrderByFechaSolicitudDescIdDesc(usuario.getId())
                .stream().map(SolicitudOrganizadorRespuestaDTO::new).toList();
    }

    @Transactional(readOnly = true)
    public List<SolicitudOrganizadorRespuestaDTO> obtenerPendientes(String emailAdministrador) {
        comprobarAdministrador(emailAdministrador);

        return solicitudRepository.findByEstadoOrderByFechaSolicitudAscIdAsc(EstadoSolicitud.PENDIENTE)
                .stream().map(SolicitudOrganizadorRespuestaDTO::new).toList();
    }

    @Transactional(readOnly = true)
    public List<SolicitudOrganizadorRespuestaDTO> obtenerTodas(String emailAdministrador) {
        comprobarAdministrador(emailAdministrador);
        return solicitudRepository.findAllByOrderByFechaSolicitudDescIdDesc().stream().map(SolicitudOrganizadorRespuestaDTO::new).toList();
    }

    @Transactional(readOnly = true)
    public List<SolicitudOrganizadorRespuestaDTO> obtenerHistorialDeSolicitante(
            Long solicitanteId, String emailAdministrador) {
        comprobarAdministrador(emailAdministrador);
        if (solicitanteId == null || solicitanteId <= 0) {
            throw new IllegalArgumentException("El identificador del solicitante no es válido.");
        }
        return solicitudRepository.findBySolicitanteIdOrderByFechaSolicitudDescIdDesc(solicitanteId)
                .stream().map(SolicitudOrganizadorRespuestaDTO::new).toList();
    }

    // Bloqueo obligatorio en este orden: solicitante -> solicitud.
    @Transactional
    public SolicitudOrganizadorRespuestaDTO aprobar(Long solicitudId, String emailAdministrador) {
        Usuario administrador = comprobarAdministrador(emailAdministrador);
        Long solicitanteId = obtenerSolicitanteId(solicitudId);

        Usuario comprador = usuarioRepository.bloquearPorId(solicitanteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el solicitante."));

        SolicitudOrganizador solicitud = obtenerSolicitudBloqueada(solicitudId);
        comprobarPendienteYComprador(solicitud, comprador);

        // El cambio de rol y la aprobación son atómicos.
        comprador.setRol(Usuario.Rol.ORGANIZADOR);
        solicitud.aprobar(administrador, clock.instant());

        return new SolicitudOrganizadorRespuestaDTO(solicitud);
    }

    @Transactional
    public SolicitudOrganizadorRespuestaDTO rechazar(
            Long solicitudId, String emailAdministrador, String motivo) {

        String motivoNormalizado = normalizarTexto(motivo, "El motivo del rechazo es obligatorio.");
        Usuario administrador = comprobarAdministrador(emailAdministrador);
        Long solicitanteId = obtenerSolicitanteId(solicitudId);

        Usuario comprador = usuarioRepository.bloquearPorId(solicitanteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el solicitante."));

        SolicitudOrganizador solicitud = obtenerSolicitudBloqueada(solicitudId);
        comprobarPendienteYComprador(solicitud, comprador);

        solicitud.rechazar(administrador, motivoNormalizado, clock.instant());
        return new SolicitudOrganizadorRespuestaDTO(solicitud);
    }

    private Usuario comprobarAdministrador(String email) {
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new AccessDeniedException("No tienes permisos de administración."));

        if (!Boolean.TRUE.equals(usuario.getActivo())
                || usuario.getRol() != Usuario.Rol.ADMIN) {
            throw new AccessDeniedException("No tienes permisos de administración.");
        }
        return usuario;
    }

    private Long obtenerSolicitanteId(Long solicitudId) {
        return solicitudRepository.obtenerSolicitanteId(solicitudId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado la solicitud."));
    }

    private SolicitudOrganizador obtenerSolicitudBloqueada(Long solicitudId) {
        return solicitudRepository.buscarParaResolver(solicitudId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado la solicitud."));
    }

    private void comprobarPendienteYComprador(SolicitudOrganizador solicitud, Usuario comprador) {
        if (solicitud.getEstado() != EstadoSolicitud.PENDIENTE) {
            throw new ConflictoNegocioException("La solicitud ya ha sido resuelta.");
        }
        if (!Boolean.TRUE.equals(comprador.getActivo())
                || comprador.getRol() != Usuario.Rol.COMPRADOR) {
            throw new ConflictoNegocioException("El solicitante ya no puede convertirse en organizador.");
        }
    }

    private String normalizarTexto(String texto, String mensaje) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException(mensaje);
        }
        String normalizado = texto.trim();
        if (normalizado.length() > 500) {
            throw new IllegalArgumentException("El texto no puede superar los 500 caracteres.");
        }
        return normalizado;
    }
}
