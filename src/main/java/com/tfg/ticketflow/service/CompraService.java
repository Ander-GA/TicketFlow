package com.tfg.ticketflow.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.tfg.ticketflow.dto.compra.CompraRespuestaDTO;
import com.tfg.ticketflow.dto.compra.EntradaRespuestaDTO;
import com.tfg.ticketflow.entity.Compra;
import com.tfg.ticketflow.entity.Entrada;
import com.tfg.ticketflow.entity.Evento;
import com.tfg.ticketflow.entity.MovimientoEntrada;
import com.tfg.ticketflow.entity.MovimientoEntrada.TipoMovimiento;
import com.tfg.ticketflow.entity.Reserva;
import com.tfg.ticketflow.entity.Reserva.EstadoReserva;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.exception.ConflictoNegocioException;
import com.tfg.ticketflow.exception.RecursoNoEncontradoException;
import com.tfg.ticketflow.repository.CompraRepository;
import com.tfg.ticketflow.repository.EntradaRepository;
import com.tfg.ticketflow.repository.EventoRepository;
import com.tfg.ticketflow.repository.MovimientoEntradaRepository;
import com.tfg.ticketflow.repository.ReservaRepository;
import com.tfg.ticketflow.repository.UsuarioRepository;

@Service
public class CompraService {

    private final CompraRepository compraRepository;
    private final EntradaRepository entradaRepository;
    private final MovimientoEntradaRepository movimientoEntradaRepository;
    private final ReservaRepository reservaRepository;
    private final EventoRepository eventoRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    public CompraService(CompraRepository compraRepository,
            EntradaRepository entradaRepository,
            MovimientoEntradaRepository movimientoEntradaRepository,
            ReservaRepository reservaRepository,
            EventoRepository eventoRepository,
            UsuarioRepository usuarioRepository,
            Clock reservasClock) {
        this.compraRepository = compraRepository;
        this.entradaRepository = entradaRepository;
        this.movimientoEntradaRepository = movimientoEntradaRepository;
        this.reservaRepository = reservaRepository;
        this.eventoRepository = eventoRepository;
        this.usuarioRepository = usuarioRepository;
        this.clock = reservasClock;
    }

    // Confirmar reserva, crear compra, emitir entradas y registrar sus movimientos.
    // Tras esperar los bloqueos, la consulta debe ver la compra que acaba de confirmarse.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CompraRespuestaDTO confirmarCompra(Long reservaId, String emailComprador) {
        if (reservaId == null || reservaId <= 0) {
            throw new IllegalArgumentException("El identificador de la reserva no es válido.");
        }

        // Lecturas previas sin bloqueo para conocer el evento de la reserva propia.
        Usuario usuarioConsultado = usuarioRepository.findByEmail(emailComprador)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el usuario."));
        Long eventoId = reservaRepository
                .obtenerEventoIdDeReservaPropia(reservaId, usuarioConsultado.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado tu reserva."));

        // Mantener el orden de bloqueos de ReservaService: EVENTO -> USUARIO -> RESERVA.
        Evento evento = eventoRepository.bloquearPorId(eventoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el evento."));
        Usuario usuario = usuarioRepository.findBloqueadoByEmail(emailComprador)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el usuario."));
        if (!Boolean.TRUE.equals(usuario.getActivo())
                || (usuario.getRol() != Usuario.Rol.COMPRADOR
                    && usuario.getRol() != Usuario.Rol.ORGANIZADOR)) {
            throw new ConflictoNegocioException("El usuario no puede realizar compras.");
        }

        Reserva reserva = reservaRepository.bloquearReservaPropia(reservaId, usuario.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado tu reserva."));

        // Idempotencia: confirmar dos veces la MISMA reserva devuelve la misma compra.
        Compra existente = compraRepository.findByReservaId(reservaId).orElse(null);
        if (existente != null) {
            return respuestaCompra(existente);
        }

        Instant ahora = clock.instant();
        if (reserva.getEstado() != EstadoReserva.ACTIVA
                || !reserva.getFechaExpiracion().isAfter(ahora)) {
            throw new ConflictoNegocioException("La reserva ya no está activa o ha caducado.");
        }
        if (evento.getEstado() != Evento.EstadoEvento.PUBLICADO
                || !ahora.isBefore(evento.getFechaInicio()
                        .atZone(clock.getZone()).toInstant())) {
            throw new ConflictoNegocioException("El evento ya no admite compras.");
        }

        // Respetamos el precio y la cantidad congelados al crear la reserva.
        // No comprobamos activo del tipo: desactivar detiene nuevas reservas,
        // pero no invalida las que ya se realizaron correctamente.
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        Compra compra = compraRepository.save(new Compra(reserva, ahora));

        List<Entrada> entradasEmitidas = new ArrayList<>();
        for (int i = 0; i < reserva.getCantidad(); i++) {
            Entrada entrada = entradaRepository.save(new Entrada(compra, reserva, ahora));
            entradasEmitidas.add(entrada);
            movimientoEntradaRepository.save(new MovimientoEntrada(
                    entrada, TipoMovimiento.EMISION, null, usuario, ahora, reserva.getPrecioUnitario(), null));
        }

        return new CompraRespuestaDTO(compra, entradasEmitidas);
    }

    @Transactional(readOnly = true)
    public List<CompraRespuestaDTO> obtenerMisCompras(String email) {
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el usuario."));
        return compraRepository.findByCompradorIdOrderByFechaCompraDescIdDesc(usuario.getId())
                .stream().map(c -> respuestaCompra(c, false)).toList();
    }

    @Transactional(readOnly = true)
    public List<EntradaRespuestaDTO> obtenerMisEntradas(String email) {
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado el usuario."));
        return entradaRepository.findByPropietarioIdOrderByIdDesc(usuario.getId())
                .stream().map(EntradaRespuestaDTO::new).toList();
    }

    private CompraRespuestaDTO respuestaCompra(Compra compra) {
        return respuestaCompra(compra, true);
    }

    private CompraRespuestaDTO respuestaCompra(Compra compra, boolean incluirCodigos) {
        return new CompraRespuestaDTO(compra,
                entradaRepository.findByCompraIdOrderByIdAsc(compra.getId()), incluirCodigos);
    }
}
