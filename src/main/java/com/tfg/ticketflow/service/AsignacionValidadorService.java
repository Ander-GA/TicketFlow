package com.tfg.ticketflow.service;

import com.tfg.ticketflow.dto.evento.EventoRespuestaDTO;
import com.tfg.ticketflow.dto.usuario.ValidadorRespuestaDTO;
import com.tfg.ticketflow.entity.*;
import com.tfg.ticketflow.exception.*;
import com.tfg.ticketflow.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class AsignacionValidadorService {
    private final EventoRepository eventos;
    private final UsuarioRepository usuarios;
    private final AsignacionValidadorRepository asignaciones;

    public AsignacionValidadorService(EventoRepository eventos, UsuarioRepository usuarios,
            AsignacionValidadorRepository asignaciones) {
        this.eventos = eventos;
        this.usuarios = usuarios;
        this.asignaciones = asignaciones;
    }

    @Transactional(readOnly = true)
    public List<ValidadorRespuestaDTO> listar(Long eventoId, String email) {
        Usuario organizador = usuario(email, Usuario.Rol.ORGANIZADOR);
        eventos.findByIdAndOrganizador(eventoId, organizador).orElseThrow(this::noEncontrado);
        return asignaciones.findByEventoId(eventoId).stream()
                .map(a -> new ValidadorRespuestaDTO(a.getValidador())).toList();
    }

    @Transactional
    public void cambiar(Long eventoId, Long validadorId, String email, boolean asignar) {
        Usuario organizador = usuario(email, Usuario.Rol.ORGANIZADOR);
        Evento evento = eventos.buscarParaModificar(eventoId, organizador).orElseThrow(this::noEncontrado);
        Usuario validador = usuarios.bloquearValidadorDelOrganizador(validadorId, organizador.getId(),
                Usuario.Rol.VALIDADOR).orElseThrow(this::noEncontrado);
        if (evento.getEstado() == Evento.EstadoEvento.CANCELADO
                || evento.getEstado() == Evento.EstadoEvento.FINALIZADO) {
            throw new ConflictoNegocioException("No se puede cambiar el equipo de un evento cerrado.");
        }
        var existente = asignaciones.findByEventoIdAndValidadorId(eventoId, validadorId);
        if (asignar) {
            if (validador.getEstadoValidador() == Usuario.EstadoValidador.ARCHIVADO) {
                throw new ConflictoNegocioException("No se puede asignar una cuenta archivada.");
            }
            if (existente.isEmpty()) asignaciones.save(new AsignacionValidador(evento, validador));
        } else {
            existente.ifPresent(asignaciones::delete);
        }
    }

    @Transactional(readOnly = true)
    public List<EventoRespuestaDTO> misEventos(String email) {
        Usuario validador = usuario(email, Usuario.Rol.VALIDADOR);
        if (validador.getOrganizadorResponsable() == null) return List.of();
        return asignaciones.findByValidadorId(validador.getId()).stream()
                .map(AsignacionValidador::getEvento)
                .filter(e -> e.getEstado() == Evento.EstadoEvento.PUBLICADO)
                .filter(e -> e.getOrganizador().getId().equals(validador.getOrganizadorResponsable().getId()))
                .map(EventoRespuestaDTO::new).toList();
    }

    private Usuario usuario(String email, Usuario.Rol rol) {
        Usuario u = usuarios.findByEmail(email).orElseThrow(() -> new AccessDeniedException("Cuenta no válida."));
        if (u.getRol() != rol || !Boolean.TRUE.equals(u.getActivo()))
            throw new AccessDeniedException("No tienes permisos.");
        return u;
    }
    private RecursoNoEncontradoException noEncontrado() {
        return new RecursoNoEncontradoException("No se ha encontrado el recurso de tu organización.");
    }
}
