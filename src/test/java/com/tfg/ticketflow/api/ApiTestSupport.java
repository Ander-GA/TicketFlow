package com.tfg.ticketflow.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.tfg.ticketflow.entity.Evento;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.repository.CompraRepository;
import com.tfg.ticketflow.repository.AsignacionValidadorRepository;
import com.tfg.ticketflow.repository.EntradaRepository;
import com.tfg.ticketflow.repository.EventoRepository;
import com.tfg.ticketflow.repository.MovimientoEntradaRepository;
import com.tfg.ticketflow.repository.ReservaRepository;
import com.tfg.ticketflow.repository.SolicitudOrganizadorRepository;
import com.tfg.ticketflow.repository.TipoEntradaRepository;
import com.tfg.ticketflow.repository.UsuarioRepository;

import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource("classpath:application-test.properties")
abstract class ApiTestSupport {

    static final String LOGIN = "/api/v1/auth/login";
    static final String EVENTOS = "/api/v1/eventos";
    static final String PASSWORD = "TicketflowPruebas123!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository usuarios;
    @Autowired CompraRepository compras;
    @Autowired AsignacionValidadorRepository asignacionesValidadores;
    @Autowired EntradaRepository entradas;
    @Autowired MovimientoEntradaRepository movimientosEntrada;
    @Autowired EventoRepository eventos;
    @Autowired ReservaRepository reservas;
    @Autowired TipoEntradaRepository tiposEntrada;
    @Autowired SolicitudOrganizadorRepository solicitudesOrganizador;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    // El perfil Maven activa una BD real desechable, sin depender de MySQL local.
    // La URL jdbc:tc crea el contenedor automáticamente mediante Testcontainers.
    @DynamicPropertySource
    static void configurarBaseDePruebas(DynamicPropertyRegistry registry) {
        if (Boolean.getBoolean("ticketflow.tests.mysql")) {
            registry.add("spring.datasource.url",
                    () -> "jdbc:tc:mysql:8.0.46:///test?TC_DAEMON=true");
            registry.add("spring.datasource.driver-class-name",
                    () -> "org.testcontainers.jdbc.ContainerDatabaseDriver");
            registry.add("spring.datasource.username", () -> "test");
            registry.add("spring.datasource.password", () -> "test");
        }
    }

    @BeforeEach
    void limpiarBaseDePruebas() {
        // Defensa adicional: nunca limpiar de forma accidental la BD de desarrollo.
        jdbc.execute((ConnectionCallback<Void>) conexion -> {
            String motor = conexion.getMetaData().getDatabaseProductName();
            if (Boolean.getBoolean("ticketflow.tests.mysql")) {
                if (!"MySQL".equals(motor) || !"test".equals(conexion.getCatalog())) {
                    throw new IllegalStateException("Se esperaba MySQL de pruebas (test).");
                }
            } else if (!"H2".equals(motor) ||
                    !conexion.getMetaData().getURL().startsWith("jdbc:h2:mem:ticketflow-")) {
                throw new IllegalStateException("Se esperaba la base H2 en memoria de pruebas.");
            }
            return null;
        });
        asignacionesValidadores.deleteAllInBatch();
        solicitudesOrganizador.deleteAllInBatch();
        jdbc.update("DELETE FROM publicaciones_reventa");
        movimientosEntrada.deleteAllInBatch();
        entradas.deleteAllInBatch();
        compras.deleteAllInBatch();
        reservas.deleteAllInBatch();
        tiposEntrada.deleteAllInBatch();
        eventos.deleteAllInBatch();
        // Los validadores vinculados se eliminan antes que sus organizadores.
        jdbc.update("DELETE FROM usuarios WHERE organizador_responsable_id IS NOT NULL");
        usuarios.deleteAllInBatch();
    }

    Usuario guardarUsuario(String email, Usuario.Rol rol) {
        return usuarios.save(new Usuario("Usuario", "De pruebas", email,
                passwordEncoder.encode(PASSWORD), rol, null));
    }

    Evento guardarEvento(Usuario organizador, String titulo, String ubicacion,
            Evento.EstadoEvento estado, LocalDateTime inicio, LocalDateTime fin, Integer aforo) {
        Evento evento = new Evento(titulo, "Descripción", inicio, fin, ubicacion, "Dirección",
                null, aforo, organizador);
        evento.setEstado(estado);
        return eventos.save(evento);
    }

    String iniciarSesion(String email, String password) throws Exception {
        byte[] respuesta = mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        return "Bearer " + json.readTree(respuesta).get("accessToken").stringValue();
    }
}
