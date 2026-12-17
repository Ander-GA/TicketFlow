package com.tfg.ticketflow;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.tfg.ticketflow.entity.Evento;
import com.tfg.ticketflow.entity.Evento.EstadoEvento;
import com.tfg.ticketflow.entity.Evento.PoliticaPrecioReventa;
import com.tfg.ticketflow.entity.SolicitudOrganizador;
import com.tfg.ticketflow.entity.TipoEntrada;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.repository.EventoRepository;
import com.tfg.ticketflow.repository.SolicitudOrganizadorRepository;
import com.tfg.ticketflow.repository.TipoEntradaRepository;
import com.tfg.ticketflow.repository.UsuarioRepository;

/**
 * Datos ficticios EXCLUSIVAMENTE para los perfiles local y docker-demo.
 * Solo incorpora registros de demostracion ausentes, sin borrar ni restaurar cambios existentes.
 * Usar una BD local de desarrollo; nunca habilitar cuentas de prueba en produccion.
 */
@Component
@Profile({"local", "docker-demo"})
public class DataInitializer implements CommandLineRunner {

        private static final String PASSWORD_DEMO_LOCAL = "TicketFlow123!";

        @Value("${ticketflow.demo.password:TicketFlow123!}")
        private String passwordDemo = PASSWORD_DEMO_LOCAL;
        private static final String ORGANIZADOR_EMAIL = "organizador@ticketflow.com";
        private static final String ADMIN_EMAIL = "admin@ticketflow.com";

        private final UsuarioRepository usuarios;
        private final EventoRepository eventos;
        private final TipoEntradaRepository tipos;
        private final SolicitudOrganizadorRepository solicitudes;
        private final PasswordEncoder passwordEncoder;

        public DataInitializer(UsuarioRepository usuarios, EventoRepository eventos,
                TipoEntradaRepository tipos, SolicitudOrganizadorRepository solicitudes,
                PasswordEncoder passwordEncoder) {
                this.usuarios = usuarios;
                this.eventos = eventos;
                this.tipos = tipos;
                this.solicitudes = solicitudes;
                this.passwordEncoder = passwordEncoder;
        }

        @Override
        @Transactional
        public void run(String... args) {
                // No crear cuentas de demo con una contrasena vacia o invalida.
                if (passwordDemo == null || passwordDemo.length() < 8
                        || passwordDemo.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                        throw new IllegalStateException("La contrasena de demostracion debe tener al menos 8 caracteres y un maximo de 72 bytes.");
                }
                Usuario admin = crearUsuarioSiNoExiste("Administrador", "TicketFlow",
                        ADMIN_EMAIL, Usuario.Rol.ADMIN, "600111111", true);
                crearUsuarioSiNoExiste("Ander", "Gonzalez Alonso",
                        "ander@ticketflow.com", Usuario.Rol.COMPRADOR, "600222222", true);
                Usuario organizador = crearUsuarioSiNoExiste("Organizador", "Pruebas",
                        ORGANIZADOR_EMAIL, Usuario.Rol.ORGANIZADOR, null, true);
                Usuario validador = crearUsuarioSiNoExiste("Validador", "Pruebas",
                        "validador@ticketflow.com", Usuario.Rol.VALIDADOR, null, true);

                // Unicamente se completa la relacion en el validador antiguo de demostracion.
                if (validador.getRol() == Usuario.Rol.VALIDADOR
                        && validador.getOrganizadorResponsable() == null) {
                validador.setOrganizadorResponsable(organizador);
                }
                if (organizador.getRol() != Usuario.Rol.ORGANIZADOR
                        || admin.getRol() != Usuario.Rol.ADMIN) {
                throw new IllegalStateException("Los usuarios de demostracion no tienen sus roles esperados.");
                }

                crearUsuarioSiNoExiste("Comprador", "Demostracion",
                        "demo.comprador@ticketflow.test", Usuario.Rol.COMPRADOR, "600333333", true);
                crearUsuarioSiNoExiste("Comprador", "Sin verificar",
                        "demo.sinverificar@ticketflow.test", Usuario.Rol.COMPRADOR, null, false);
                Usuario solicitantePendiente = crearUsuarioSiNoExiste("Solicitud", "Pendiente",
                        "demo.pendiente@ticketflow.test", Usuario.Rol.COMPRADOR, null, true);
                Usuario solicitanteConHistorial = crearUsuarioSiNoExiste("Solicitud", "Con historial",
                        "demo.historial@ticketflow.test", Usuario.Rol.COMPRADOR, null, true);

                crearSolicitudesSiNoExisten(admin, solicitantePendiente, solicitanteConHistorial);

                LocalDateTime hoy = LocalDateTime.now().withSecond(0).withNano(0);

                // Concierto publicado: general, VIP, gratuita e inactiva. Aforo 80, 75 asignadas.
                Evento concierto = crearEventoSiNoExiste("DEMO | Concierto con entradas disponibles",
                        "Prueba de reservas, compras multiples, plazas gratuitas y tipos desactivados.",
                        hoy.plusDays(14).withHour(20).withMinute(0), EstadoEvento.PUBLICADO,
                        80, organizador, PoliticaPrecioReventa.PORCENTAJE_MAXIMO,
                        new BigDecimal("20.00"), hoy.plusDays(14).withHour(18).withMinute(0), null);
                if (concierto != null) {
                crearTipo(concierto, "General", "Acceso general", "25.00", 50, true, null);
                crearTipo(concierto, "VIP", "Acceso preferente", "60.00", 10, true, null);
                crearTipo(concierto, "Gratuita", "Entrada sin coste", "0.00", 10, true, null);
                crearTipo(concierto, "Desactivada", "No visible en el catalogo publico",
                        "15.00", 5, false, null);
                }

                // Cupo pequeno: comprobar disponibilidad y reservas simultaneas.
                Evento cupo = crearEventoSiNoExiste("DEMO | Cupo limitado",
                        "Para comprobar limites de aforo e idempotencia.",
                        hoy.plusDays(12).withHour(19).withMinute(0), EstadoEvento.PUBLICADO,
                        8, organizador, PoliticaPrecioReventa.PRECIO_ORIGINAL,
                        null, null, null);
                if (cupo != null) {
                crearTipo(cupo, "General", "Cuatro plazas", "12.00", 4, true, null);
                crearTipo(cupo, "VIP", "Dos plazas", "30.00", 2, true, null);
                }

                // Venta general y tipo de entrada que comienzan en el futuro.
                LocalDateTime ventaProxima = hoy.plusDays(2).withHour(9).withMinute(0);
                Evento preventa = crearEventoSiNoExiste("DEMO | Venta todavia no iniciada",
                        "Debe aparecer publicado, pero no permitir comprar hasta la apertura de venta.",
                        hoy.plusDays(21).withHour(18).withMinute(0), EstadoEvento.PUBLICADO,
                        100, organizador, PoliticaPrecioReventa.SIN_LIMITE,
                        null, null, ventaProxima);
                if (preventa != null) {
                crearTipo(preventa, "General", "Se habilita con la venta general",
                        "20.00", 80, true, null);
                crearTipo(preventa, "Preventa tardia", "Apertura especifica posterior",
                        "18.00", 10, true, ventaProxima.plusDays(1));
                }

                // Borrador SIN tipos para probar el rechazo de publicacion.
                crearEventoSiNoExiste("DEMO | Borrador sin tipos",
                        "No debe aparecer en el catalogo publico. No se puede publicar sin un tipo activo.",
                        hoy.plusDays(30).withHour(16).withMinute(0), EstadoEvento.BORRADOR,
                        60, organizador, PoliticaPrecioReventa.PRECIO_ORIGINAL,
                        null, null, null);

                Evento cancelado = crearEventoSiNoExiste("DEMO | Evento cancelado",
                        "No debe admitir reservas ni aparecer en el catalogo publico.",
                        hoy.plusDays(10).withHour(18).withMinute(0), EstadoEvento.CANCELADO,
                        40, organizador, PoliticaPrecioReventa.PRECIO_ORIGINAL,
                        null, null, null);
                if (cancelado != null) {
                crearTipo(cancelado, "General", "Solo para consultas administrativas",
                        "10.00", 20, true, null);
                }


                Evento finalizado = crearEventoSiNoExiste("DEMO | Evento finalizado",
                        "Evento pasado y finalizado: no admite reservas.",
                        hoy.minusDays(5).withHour(19).withMinute(0), EstadoEvento.FINALIZADO,
                        50, organizador, PoliticaPrecioReventa.PRECIO_ORIGINAL,
                        null, null, null);
                if (finalizado != null) {
                crearTipo(finalizado, "General", "Solo para consultas administrativas",
                        "10.00", 30, true, null);
                }
        }

        private Usuario crearUsuarioSiNoExiste(String nombre, String apellidos, String email,
                Usuario.Rol rol, String telefono, boolean verificado) {
                return usuarios.findByEmail(email).orElseGet(() -> {
                Usuario usuario = new Usuario(nombre, apellidos, email,
                        passwordEncoder.encode(passwordDemo), rol, telefono);
                usuario.setEmailVerificado(verificado);
                return usuarios.save(usuario);
                });
        }

        // Los tipos se crean únicamente al insertar un evento nuevo.
        private Evento crearEventoSiNoExiste(String titulo, String descripcion,
                LocalDateTime fechaInicio, EstadoEvento estado, int aforo,
                Usuario organizador, PoliticaPrecioReventa politica,
                BigDecimal porcentaje, LocalDateTime limiteReventa,
                LocalDateTime inicioVenta) {
                if (eventos.findByTituloAndOrganizador(titulo, organizador).isPresent()) {
                return null;
                }
                Evento evento = new Evento(titulo, descripcion, fechaInicio, null,
                        "Bilbao", "Recinto de demostracion", null, aforo, organizador);
                evento.setFechaInicioVentaGeneral(inicioVenta);
                evento.setPoliticaPrecioReventa(politica);
                evento.setPorcentajeMaximoReventa(porcentaje);
                evento.setFechaLimiteReventa(limiteReventa);
                evento.setEstado(estado);
                return eventos.save(evento);
        }

        private void crearTipo(Evento evento, String nombre, String descripcion,
                String precio, int cantidad, boolean activo, LocalDateTime fechaVenta) {
                // Los cupos de los tipos deben respetar el aforo del evento.
                long asignadas = tipos.sumarCantidadTotal(evento.getId());
                if (evento.getAforoMaximo() == null || asignadas + cantidad > evento.getAforoMaximo()) {
                return;
                }
                TipoEntrada tipo = new TipoEntrada(nombre, descripcion,
                        new BigDecimal(precio), cantidad, fechaVenta, evento);
                tipo.setActivo(activo);
                tipos.save(tipo);
        }

        private void crearSolicitudesSiNoExisten(Usuario admin, Usuario pendiente,
                Usuario historial) {
                if (solicitudes.findBySolicitanteIdOrderByFechaSolicitudDescIdDesc(
                        pendiente.getId()).isEmpty()) {
                solicitudes.save(new SolicitudOrganizador(pendiente,
                        "Quiero organizar actividades en TicketFlow.", Instant.now()));
                }
                if (solicitudes.findBySolicitanteIdOrderByFechaSolicitudDescIdDesc(
                        historial.getId()).isEmpty()) {
                Instant fechaAnterior = Instant.now().minus(7, ChronoUnit.DAYS);
                SolicitudOrganizador rechazada = new SolicitudOrganizador(historial,
                        "Primera solicitud con datos insuficientes.", fechaAnterior);
                rechazada.rechazar(admin, "Faltan datos de la organizacion.",
                        fechaAnterior.plus(1, ChronoUnit.DAYS));
                solicitudes.save(rechazada);
                solicitudes.save(new SolicitudOrganizador(historial,
                        "Segunda solicitud, con informacion corregida.", Instant.now()));
                }
        }
}
