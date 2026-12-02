package com.tfg.ticketflow;

import java.time.LocalDateTime;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.tfg.ticketflow.entity.Evento;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.repository.EventoRepository;
import com.tfg.ticketflow.repository.UsuarioRepository;

@Component
@Profile("local")
public class DataInitializer implements CommandLineRunner {

        private final UsuarioRepository usuarioRepository;
        private final EventoRepository eventoRepository;
        private final PasswordEncoder passwordEncoder;

        public DataInitializer(UsuarioRepository usuarioRepository,
                EventoRepository eventoRepository,
                PasswordEncoder passwordEncoder) {
                this.usuarioRepository = usuarioRepository;
                this.eventoRepository = eventoRepository;
                this.passwordEncoder = passwordEncoder;
        }

        @Override
        public void run(String... args) {
                // Datos exclusivamente locales de demostración.
                // No se modifican las contraseñas ni los roles de usuarios existentes.
                crearUsuarioSiNoExiste("Administrador", "TicketFlow",
                        "admin@ticketflow.com", "TicketFlow123!",
                        Usuario.Rol.ADMIN, "600111111");

                crearUsuarioSiNoExiste("Ander", "Gonzalez Alonso",
                        "ander@ticketflow.com", "TicketFlow123!",
                        Usuario.Rol.COMPRADOR, "600222222");

                crearUsuarioSiNoExiste("Organizador", "Pruebas",
                        "organizador@ticketflow.com", "TicketFlow123!",
                        Usuario.Rol.ORGANIZADOR, null);

                crearUsuarioSiNoExiste("Validador", "Pruebas",
                        "validador@ticketflow.com", "TicketFlow123!",
                        Usuario.Rol.VALIDADOR, null);

                Usuario organizador = usuarioRepository.findByEmail("organizador@ticketflow.com")
                        .orElseThrow(() -> new IllegalStateException(
                                "No se ha encontrado el organizador de demostración."));

                if (organizador.getRol() != Usuario.Rol.ORGANIZADOR) {
                throw new IllegalStateException(
                        "El usuario de demostración debe tener rol ORGANIZADOR.");
                }

                // Corregir una sola vez el validador creado por versiones antiguas del inicializador.
                // No cambiamos su contraseña, estado activo ni otros datos existentes.
                Usuario validador = usuarioRepository.findByEmail("validador@ticketflow.com")
                        .orElseThrow(() -> new IllegalStateException(
                                "No se ha encontrado el validador de demostración."));

                if (validador.getRol() == Usuario.Rol.VALIDADOR
                        && validador.getOrganizadorResponsable() == null) {
                validador.setOrganizadorResponsable(organizador);
                usuarioRepository.save(validador);
                }

                // Eventos de demostración. Si el título ya existe para el organizador,
                // no lo modificamos, aunque haya cambiado su estado o su aforo.
                crearEventoSiNoExiste(
                        "Concierto de música en directo",
                        "Una noche de música en directo con diferentes artistas.",
                        LocalDateTime.now().plusDays(7).withHour(20).withMinute(0).withSecond(0).withNano(0),
                        null, "Bilbao", "Bilbao Arena", null, 500, organizador,
                        Evento.EstadoEvento.PUBLICADO);

                crearEventoSiNoExiste(
                        "Festival de verano",
                        "Festival con música, actividades y actuaciones en directo.",
                        LocalDateTime.now().plusDays(14).withHour(18).withMinute(0).withSecond(0).withNano(0),
                        null, "Donostia", "Plaza de la Trinidad", null, 1500, organizador,
                        Evento.EstadoEvento.PUBLICADO);

                crearEventoSiNoExiste(
                        "Conferencia de tecnología",
                        "Encuentro dedicado a las nuevas tendencias tecnológicas.",
                        LocalDateTime.now().plusDays(21).withHour(10).withMinute(0).withSecond(0).withNano(0),
                        null, "Madrid", "Palacio de Congresos", null, 300, organizador,
                        Evento.EstadoEvento.PUBLICADO);

                crearEventoSiNoExiste(
                        "Torneo de videojuegos",
                        "Competición presencial de videojuegos con diferentes categorías.",
                        LocalDateTime.now().plusDays(30).withHour(16).withMinute(0).withSecond(0).withNano(0),
                        null, "Bilbao", "BEC - Barakaldo", null, 200, organizador,
                        Evento.EstadoEvento.PUBLICADO);

                crearEventoSiNoExiste(
                        "Evento en preparación",
                        "Este evento todavía no está disponible para el público.",
                        LocalDateTime.now().plusDays(10),
                        null, "Bilbao", "Lugar pendiente de confirmar", null, 100, organizador,
                        Evento.EstadoEvento.BORRADOR);
        }

        private void crearUsuarioSiNoExiste(String nombre, String apellidos,
                String email, String password, Usuario.Rol rol, String telefono) {
                if (usuarioRepository.existsByEmail(email)) {
                return;
                }

                Usuario usuario = new Usuario(nombre, apellidos, email,
                        passwordEncoder.encode(password), rol, telefono);
                usuario.setEmailVerificado(true); // Solo cuentas ficticias del perfil local.
                usuarioRepository.save(usuario);
        }

        private void crearEventoSiNoExiste(String titulo, String descripcion,
                LocalDateTime fechaInicio, LocalDateTime fechaFin,
                String ubicacion, String direccion, String imagen,
                Integer aforoMaximo, Usuario organizador,
                Evento.EstadoEvento estado) {

                if (eventoRepository.existsByTituloAndOrganizador(titulo, organizador)) {
                return;
                }

                Evento evento = new Evento(titulo, descripcion, fechaInicio, fechaFin,
                        ubicacion, direccion, imagen, aforoMaximo, organizador);
                evento.setEstado(estado);
                eventoRepository.save(evento);
        }
}
