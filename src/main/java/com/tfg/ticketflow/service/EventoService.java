
package com.tfg.ticketflow.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tfg.ticketflow.entity.Evento;
import com.tfg.ticketflow.entity.Evento.PoliticaPrecioReventa;
import com.tfg.ticketflow.entity.Entrada;
import com.tfg.ticketflow.entity.MovimientoEntrada;
import com.tfg.ticketflow.entity.MovimientoEntrada.TipoMovimiento;
import com.tfg.ticketflow.entity.Reserva.EstadoReserva;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.exception.ConflictoNegocioException;
import com.tfg.ticketflow.exception.RecursoNoEncontradoException;
import com.tfg.ticketflow.repository.EventoRepository;
import com.tfg.ticketflow.repository.EntradaRepository;
import com.tfg.ticketflow.repository.MovimientoEntradaRepository;
import com.tfg.ticketflow.repository.ReservaRepository;
import com.tfg.ticketflow.repository.TipoEntradaRepository;

@Service
public class EventoService {

        private final EventoRepository eventoRepository;
        private final TipoEntradaRepository tipoEntradaRepository;
        private final ReservaRepository reservaRepository;
        private final EntradaRepository entradaRepository;
        private final MovimientoEntradaRepository movimientoEntradaRepository;
        private final com.tfg.ticketflow.repository.PublicacionReventaRepository reventas;
        private final Clock clock;

        public EventoService(
                EventoRepository eventoRepository,
                TipoEntradaRepository tipoEntradaRepository,
                ReservaRepository reservaRepository,
                EntradaRepository entradaRepository,
                MovimientoEntradaRepository movimientoEntradaRepository,
                com.tfg.ticketflow.repository.PublicacionReventaRepository reventas,
                Clock reservasClock) {

                this.eventoRepository = eventoRepository;
                this.tipoEntradaRepository = tipoEntradaRepository;
                this.reservaRepository = reservaRepository;
                this.entradaRepository = entradaRepository;
                this.movimientoEntradaRepository = movimientoEntradaRepository;
                this.reventas = reventas;
                this.clock = reservasClock;
        }

        // Buscar un evento por su identificador
        public Optional<Evento> buscarPorId(Long id) {
                return eventoRepository.findById(id);
        }

        // Obtener todos los eventos
        public List<Evento> obtenerTodos() {
                return eventoRepository.findAll();
        }

        // Crear un evento
        public Evento crearEvento(String titulo, String descripcion,
                LocalDateTime fechaInicio, LocalDateTime fechaFin,
                String ubicacion, String direccion,
                Integer aforoMaximo, Usuario organizador) {
                return crearEvento(titulo, descripcion, fechaInicio, fechaFin,
                        ubicacion, direccion, aforoMaximo, null, organizador);
        }

        public Evento crearEvento(String titulo, String descripcion,
                LocalDateTime fechaInicio, LocalDateTime fechaFin,
                String ubicacion, String direccion, Integer aforoMaximo,
                LocalDateTime fechaInicioVentaGeneral, Usuario organizador) {
                return crearEvento(titulo, descripcion, fechaInicio, fechaFin,
                        ubicacion, direccion, aforoMaximo, fechaInicioVentaGeneral,
                        null, null, null, organizador);
        }

        @Transactional
        public Evento crearEvento(String titulo, String descripcion,
                LocalDateTime fechaInicio, LocalDateTime fechaFin,
                String ubicacion, String direccion, Integer aforoMaximo,
                LocalDateTime fechaInicioVentaGeneral, PoliticaPrecioReventa politica,
                BigDecimal porcentaje, LocalDateTime limiteReventa, Usuario organizador) {

                validarPolitica(politica, porcentaje, limiteReventa, fechaInicio);
                validarFechas(fechaInicio, fechaFin, fechaInicioVentaGeneral);
                validarAforo(aforoMaximo);

                Evento evento = new Evento(
                        titulo.trim(),
                        descripcion.trim(),
                        fechaInicio,
                        fechaFin,
                        ubicacion.trim(),
                        direccion.trim(),
                        null, // La imagen se sube por separado
                        aforoMaximo,
                        organizador
                );
                evento.setFechaInicioVentaGeneral(fechaInicioVentaGeneral);
                evento.setPoliticaPrecioReventa(
                        politica == null ? PoliticaPrecioReventa.PRECIO_ORIGINAL : politica);
                evento.setPorcentajeMaximoReventa(porcentaje);
                evento.setFechaLimiteReventa(limiteReventa);

                return eventoRepository.save(evento);
        }

        // Obtener todos los eventos publicados
        public List<Evento> obtenerEventosPublicados() {
                return eventoRepository.findByEstado(
                        Evento.EstadoEvento.PUBLICADO);
        }

        // Obtener eventos publicados aplicando filtros opcionales
        public List<Evento> obtenerEventosPublicados(
                String titulo, String ubicacion) {

                String tituloFiltro = (titulo == null || titulo.isBlank())
                        ? null : titulo.trim();

                String ubicacionFiltro = (ubicacion == null || ubicacion.isBlank())
                        ? null : ubicacion.trim();

                return eventoRepository.buscarEventosFiltrados(
                        Evento.EstadoEvento.PUBLICADO,
                        tituloFiltro,
                        ubicacionFiltro
                );
        }

        // Buscar un evento publicado por su identificador
        public Optional<Evento> buscarEventoPublicado(Long id) {

                Optional<Evento> evento = eventoRepository.findById(id);

                if (evento.isEmpty()
                        || evento.get().getEstado()
                        != Evento.EstadoEvento.PUBLICADO) {
                return Optional.empty();
                }

                return evento;
        }

        // Obtener todos los eventos de un organizador
        public List<Evento> obtenerEventosDelOrganizador(Usuario organizador) {
                return eventoRepository.findByOrganizador(organizador);
        }

        // Actualizar los datos generales de un evento
        @Transactional
        public Evento actualizarEvento(Long id, Usuario organizador,
                String titulo, String descripcion,
                LocalDateTime fechaInicio, LocalDateTime fechaFin,
                String ubicacion, String direccion,
                Integer aforoMaximo) {
                return actualizarEvento(id, organizador, titulo, descripcion,
                        fechaInicio, fechaFin, ubicacion, direccion, aforoMaximo, null, false);
        }

        @Transactional
        public Evento actualizarEvento(Long id, Usuario organizador,
                String titulo, String descripcion,
                LocalDateTime fechaInicio, LocalDateTime fechaFin,
                String ubicacion, String direccion, Integer aforoMaximo,
                LocalDateTime nuevaFechaVenta, boolean incluyeFechaVenta) {
                return actualizarEvento(id, organizador, titulo, descripcion,
                        fechaInicio, fechaFin, ubicacion, direccion, aforoMaximo,
                        nuevaFechaVenta, incluyeFechaVenta, null, null, null, false, false);
        }

        @Transactional
        public Evento actualizarEvento(Long id, Usuario organizador,
                String titulo, String descripcion,
                LocalDateTime fechaInicio, LocalDateTime fechaFin,
                String ubicacion, String direccion, Integer aforoMaximo,
                LocalDateTime nuevaFechaVenta, boolean incluyeFechaVenta,
                PoliticaPrecioReventa nuevaPolitica, BigDecimal nuevoPorcentaje,
                LocalDateTime nuevoLimiteReventa, boolean incluyePolitica,
                boolean incluyeLimiteReventa) {

                Evento evento =
                        eventoRepository.buscarParaModificar(id, organizador)
                                .orElseThrow(() ->
                                        new RecursoNoEncontradoException(
                                                "No se ha encontrado el evento o no pertenece al organizador."));

                if (evento.getEstado() == Evento.EstadoEvento.CANCELADO
                        || evento.getEstado() == Evento.EstadoEvento.FINALIZADO) {
                throw new ConflictoNegocioException(
                        "No se puede modificar un evento cancelado o finalizado.");
                }

                if (evento.getEstado() == Evento.EstadoEvento.PUBLICADO
                        && fechaInicio != null && !fechaInicio.equals(evento.getFechaInicio())
                        && haLlegado(fechaInicio)) {
                throw new ConflictoNegocioException(
                        "La nueva fecha de inicio de un evento publicado debe ser futura.");
                }

                LocalDateTime fechaVentaActual = evento.getFechaInicioVentaGeneral();
                if (evento.getEstado() == Evento.EstadoEvento.PUBLICADO
                        && incluyeFechaVenta && !Objects.equals(nuevaFechaVenta, fechaVentaActual)) {
                throw new ConflictoNegocioException(
                        "No se puede cambiar la fecha general de venta de un evento publicado.");
                }

                LocalDateTime fechaVenta = incluyeFechaVenta ? nuevaFechaVenta : fechaVentaActual;
                validarFechas(fechaInicio, fechaFin, fechaVenta);
                validarAforo(aforoMaximo);
                PoliticaPrecioReventa politicaActual = evento.getPoliticaPrecioReventa();
                PoliticaPrecioReventa politica = incluyePolitica && nuevaPolitica != null
                        ? nuevaPolitica : politicaActual;
                BigDecimal porcentajeActual = evento.getPorcentajeMaximoReventa();
                BigDecimal porcentaje = nuevoPorcentaje;
                if (porcentaje == null && politica == PoliticaPrecioReventa.PORCENTAJE_MAXIMO) {
                        porcentaje = porcentajeActual;
                }
                LocalDateTime limite = incluyeLimiteReventa
                        ? nuevoLimiteReventa : evento.getFechaLimiteReventa();
                validarPolitica(politica, porcentaje, limite, fechaInicio);
                boolean cambiaPolitica = politica != politicaActual
                        || !Objects.equals(normalizarPorcentaje(porcentaje), normalizarPorcentaje(porcentajeActual))
                        || !Objects.equals(limite, evento.getFechaLimiteReventa());
                if (cambiaPolitica && reservaRepository.existsByEventoId(id)) {
                        throw new ConflictoNegocioException(
                                "No se puede cambiar la política de reventa tras la primera reserva.");
                }

                boolean cambiaFechaOUbicacion = !Objects.equals(fechaInicio, evento.getFechaInicio())
                        || !Objects.equals(fechaFin, evento.getFechaFin())
                        || !Objects.equals(ubicacion.trim(), evento.getUbicacion())
                        || !Objects.equals(direccion.trim(), evento.getDireccion());
                if (cambiaFechaOUbicacion && hayCompromisos(id)) {
                throw new ConflictoNegocioException(
                        "No se pueden cambiar fechas ni ubicación con entradas comprometidas.");
                }

                validarFechasDeLosTipos(id, fechaInicio);

                // Evitar reducir el aforo por debajo de las plazas asignadas
                Long cantidadAsignada =
                        tipoEntradaRepository.sumarCantidadTotal(id);

                if (aforoMaximo < cantidadAsignada) {
                throw new ConflictoNegocioException(
                        "El aforo no puede ser inferior a las entradas ya asignadas.");
                }

                evento.setTitulo(titulo.trim());
                evento.setDescripcion(descripcion.trim());
                evento.setFechaInicio(fechaInicio);
                evento.setFechaFin(fechaFin);
                evento.setUbicacion(ubicacion.trim());
                evento.setDireccion(direccion.trim());
                evento.setAforoMaximo(aforoMaximo);
                evento.setFechaInicioVentaGeneral(fechaVenta);
                evento.setPoliticaPrecioReventa(politica);
                evento.setPorcentajeMaximoReventa(porcentaje);
                evento.setFechaLimiteReventa(limite);

                // No modificamos evento.getImagen()

                return eventoRepository.save(evento);
        }

        private BigDecimal normalizarPorcentaje(BigDecimal porcentaje) {
                return porcentaje == null ? null : porcentaje.stripTrailingZeros();
        }

        private void validarPolitica(PoliticaPrecioReventa politica, BigDecimal porcentaje,
                LocalDateTime limite, LocalDateTime inicio) {
                PoliticaPrecioReventa efectiva = politica == null
                        ? PoliticaPrecioReventa.PRECIO_ORIGINAL : politica;
                if (efectiva == PoliticaPrecioReventa.PORCENTAJE_MAXIMO) {
                        if (porcentaje == null || porcentaje.signum() < 0 || porcentaje.scale() > 2
                                || porcentaje.compareTo(new BigDecimal("10000")) > 0) {
                                throw new IllegalArgumentException(
                                        "El porcentaje máximo requiere un número no negativo y hasta dos decimales.");
                        }
                } else if (porcentaje != null) {
                        throw new IllegalArgumentException(
                                "El porcentaje solo se usa con PORCENTAJE_MAXIMO.");
                }
                if (limite != null && (inicio == null || !limite.isBefore(inicio))) {
                        throw new IllegalArgumentException(
                                "La fecha límite de reventa debe ser anterior al evento.");
                }
        }

        // Publicar un evento
        @Transactional
        public Evento publicarEvento(Long id, Usuario organizador) {

                Evento evento =
                        eventoRepository.buscarParaModificar(id, organizador)
                                .orElseThrow(() ->
                                        new RecursoNoEncontradoException(
                                                "No se ha encontrado el evento o no pertenece al organizador."));

                if (evento.getEstado() != Evento.EstadoEvento.BORRADOR) {
                throw new ConflictoNegocioException(
                        "Solo se pueden publicar eventos en borrador.");
                }

                if (haLlegado(evento.getFechaInicio())) {
                throw new ConflictoNegocioException(
                        "No se puede publicar un evento cuya fecha de inicio ya ha pasado.");
                }

                if (evento.getAforoMaximo() == null
                        || evento.getAforoMaximo() <= 0) {
                throw new ConflictoNegocioException(
                        "No se puede publicar un evento sin un aforo máximo válido.");
                }

                validarFechas(evento.getFechaInicio(), evento.getFechaFin(), evento.getFechaInicioVentaGeneral());
                validarFechasDeLosTipos(id, evento.getFechaInicio());

                if (!tipoEntradaRepository.existsByEventoIdAndActivoTrueAndCantidadTotalGreaterThan(id, 0)) {
                throw new ConflictoNegocioException(
                        "Debes configurar al menos un tipo de entrada activo con plazas antes de publicar.");
                }

                if (tipoEntradaRepository.sumarCantidadTotal(id) > evento.getAforoMaximo()) {
                throw new ConflictoNegocioException("Las entradas asignadas superan el aforo.");
                }

                evento.setEstado(Evento.EstadoEvento.PUBLICADO);

                return eventoRepository.save(evento);
        }

        // Cancelar un evento
        @Transactional
        public Evento cancelarEvento(Long id, Usuario organizador) {

                Evento evento =
                        eventoRepository.buscarParaModificar(id, organizador)
                                .orElseThrow(() ->
                                        new RecursoNoEncontradoException(
                                                "No se ha encontrado el evento o no pertenece al organizador."));

                if (evento.getEstado() == Evento.EstadoEvento.CANCELADO) {
                throw new ConflictoNegocioException(
                        "El evento ya está cancelado.");
                }

                if (evento.getEstado() == Evento.EstadoEvento.FINALIZADO) {
                throw new ConflictoNegocioException(
                        "No se puede cancelar un evento finalizado.");
                }

                Instant ahora = clock.instant();
                reservaRepository.cancelarActivasDelEvento(id, EstadoReserva.ACTIVA, EstadoReserva.CANCELADA, ahora);
                for (Entrada entrada : entradaRepository.findByEventoIdAndEstado(
                        id, Entrada.EstadoEntrada.VIGENTE)) {
                        entrada.setEstado(Entrada.EstadoEntrada.ANULADA);
                        movimientoEntradaRepository.save(new MovimientoEntrada(
                                entrada, TipoMovimiento.ANULACION, null, null, ahora));
                }
                reventas.cerrarEvento(id, com.tfg.ticketflow.entity.PublicacionReventa.Estado.ACTIVA, com.tfg.ticketflow.entity.PublicacionReventa.Estado.RETIRADA, ahora);
                evento.setEstado(Evento.EstadoEvento.CANCELADO);

                return eventoRepository.save(evento);
        }

        // Finalizar un evento
        @Transactional
        public Evento finalizarEvento(Long id, Usuario organizador) {

                Evento evento =
                        eventoRepository.buscarParaModificar(id, organizador)
                                .orElseThrow(() ->
                                        new RecursoNoEncontradoException(
                                                "No se ha encontrado el evento o no pertenece al organizador."));

                if (evento.getEstado() != Evento.EstadoEvento.PUBLICADO) {
                throw new ConflictoNegocioException(
                        "Solo se pueden finalizar eventos publicados.");
                }

                LocalDateTime fechaLimite = evento.getFechaFin() != null
                        ? evento.getFechaFin()
                        : evento.getFechaInicio();

                if (!haLlegado(fechaLimite)) {
                throw new ConflictoNegocioException(
                        "El evento todavía no puede finalizarse.");
                }

                reventas.cerrarEvento(id, com.tfg.ticketflow.entity.PublicacionReventa.Estado.ACTIVA, com.tfg.ticketflow.entity.PublicacionReventa.Estado.RETIRADA, clock.instant());
                evento.setEstado(Evento.EstadoEvento.FINALIZADO);

                return eventoRepository.save(evento);
        }

        // Retirar un evento publicado
        @Transactional
        public Evento retirarEvento(Long id, Usuario organizador) {

                Evento evento =
                        eventoRepository.buscarParaModificar(id, organizador)
                                .orElseThrow(() ->
                                        new RecursoNoEncontradoException(
                                                "No se ha encontrado el evento o no pertenece al organizador."));

                if (evento.getEstado() != Evento.EstadoEvento.PUBLICADO) {
                throw new ConflictoNegocioException(
                        "Solo se pueden retirar eventos publicados.");
                }

                if (hayCompromisos(id)) {
                throw new ConflictoNegocioException(
                        "No se puede retirar el evento mientras tenga entradas comprometidas.");
                }

                evento.setEstado(Evento.EstadoEvento.BORRADOR);

                return eventoRepository.save(evento);
        }

        private boolean haLlegado(LocalDateTime fecha) {
                return !clock.instant().isBefore(fecha.atZone(clock.getZone()).toInstant());
        }

        private boolean hayCompromisos(Long id) {
                return reservaRepository.contarCompromisosPorEvento(id,
                        EstadoReserva.ACTIVA, EstadoReserva.CONFIRMADA, clock.instant()) > 0;
        }

        private void validarFechas(LocalDateTime inicio, LocalDateTime fin, LocalDateTime fechaVenta) {
                if (inicio == null) {
                throw new IllegalArgumentException("La fecha de inicio es obligatoria.");
                }
                if (fin != null && !fin.isAfter(inicio)) {
                throw new IllegalArgumentException("La fecha de fin debe ser posterior a la fecha de inicio.");
                }
                if (fechaVenta != null && !fechaVenta.isBefore(inicio)) {
                throw new IllegalArgumentException("La venta general debe comenzar antes del inicio del evento.");
                }
        }

        private void validarFechasDeLosTipos(Long eventoId, LocalDateTime inicio) {
                if (tipoEntradaRepository.existsByEventoIdAndFechaInicioVentaGreaterThanEqual(eventoId, inicio)) {
                throw new ConflictoNegocioException(
                        "La venta de todos los tipos de entrada debe comenzar antes del inicio del evento.");
                }
        }

        // Validar el aforo máximo
        private void validarAforo(Integer aforoMaximo) {

                if (aforoMaximo == null || aforoMaximo <= 0) {
                throw new IllegalArgumentException(
                        "El aforo máximo debe ser mayor que cero.");
                }
        }
}
