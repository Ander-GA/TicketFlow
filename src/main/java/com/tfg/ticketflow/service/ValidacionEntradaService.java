package com.tfg.ticketflow.service;

import java.time.Clock;
import java.time.Instant;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.tfg.ticketflow.entity.*;
import com.tfg.ticketflow.exception.*;
import com.tfg.ticketflow.repository.*;

@Service
public class ValidacionEntradaService {
    private final EventoRepository eventos;
    private final UsuarioRepository usuarios;
    private final AsignacionValidadorRepository asignaciones;
    private final EntradaRepository entradas;
    private final PublicacionReventaRepository publicaciones;
    private final MovimientoEntradaRepository movimientos;
    private final EntradaQrCodec codec;
    private final Clock clock;

    public ValidacionEntradaService(EventoRepository eventos, UsuarioRepository usuarios,
            AsignacionValidadorRepository asignaciones, EntradaRepository entradas,
            PublicacionReventaRepository publicaciones, MovimientoEntradaRepository movimientos,
            EntradaQrCodec codec, Clock reservasClock) {
        this.eventos = eventos; this.usuarios = usuarios; this.asignaciones = asignaciones;
        this.entradas = entradas; this.publicaciones = publicaciones; this.movimientos = movimientos;
        this.codec = codec; this.clock = reservasClock;
    }

    public record Resultado(Long entradaId, String evento, String tipoEntrada, String nombreTitular, Instant fechaValidacion) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Resultado validar(Long eventoId, String email, String token) {
        String codigo = codec.leer(token).toString();
        // Mismo orden que compra, reventa y asignaciones: evento, usuario, entrada.
        Evento evento = eventos.bloquearPorId(eventoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Evento no encontrado."));
        Usuario validador = usuarios.findBloqueadoByEmail(email)
                .orElseThrow(() -> new AccessDeniedException("Cuenta no válida."));
        if (validador.getRol() != Usuario.Rol.VALIDADOR ||
                !Boolean.TRUE.equals(validador.getActivo()) ||
                validador.getEstadoValidador() != Usuario.EstadoValidador.ACTIVO ||
                validador.getOrganizadorResponsable() == null ||
                !evento.getOrganizador().getId().equals(validador.getOrganizadorResponsable().getId()) ||
                asignaciones.findByEventoIdAndValidadorId(eventoId, validador.getId()).isEmpty()) {
            throw new AccessDeniedException("No tienes acceso a este evento.");
        }
        if (evento.getEstado() != Evento.EstadoEvento.PUBLICADO) {
            throw new ConflictoNegocioException("El evento no está abierto para validación.");
        }
        // La lectura ocurre después del bloqueo: una reventa puede haber rotado el código.
        Entrada entrada = entradas.findByCodigo(codigo)
                .filter(e -> e.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new RecursoNoEncontradoException("Entrada no válida para este evento."));
        if (entrada.getEstado() == Entrada.EstadoEntrada.UTILIZADA) {
            throw new ConflictoNegocioException("Entrada ya utilizada. No permitir el acceso.");
        }
        if (entrada.getEstado() != Entrada.EstadoEntrada.VIGENTE) {
            throw new ConflictoNegocioException("Entrada anulada o no vigente.");
        }
        Instant ahora = clock.instant();
        entrada.setEstado(Entrada.EstadoEntrada.UTILIZADA);
        publicaciones.findByEntradaIdAndEstado(entrada.getId(), PublicacionReventa.Estado.ACTIVA)
                .ifPresent(p -> p.retirar(ahora));
        movimientos.save(new MovimientoEntrada(entrada, MovimientoEntrada.TipoMovimiento.VALIDACION,
                entrada.getPropietario(), entrada.getPropietario(), ahora, null, validador));
        return new Resultado(entrada.getId(), evento.getTitulo(), entrada.getTipoEntrada().getNombre(),
                entrada.getPropietario().getNombre() + " " + entrada.getPropietario().getApellidos(), ahora);
    }
}
