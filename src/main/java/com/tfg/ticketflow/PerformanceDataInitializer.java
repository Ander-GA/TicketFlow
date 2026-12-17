package com.tfg.ticketflow;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import com.tfg.ticketflow.entity.*;
import com.tfg.ticketflow.repository.*;

/** Fixtures sinteticos EXCLUSIVOS del entorno experimental. Nunca modifica datos existentes. */
@Component
@Profile("performance & !local & !docker-demo")
public class PerformanceDataInitializer implements CommandLineRunner {
    private final UsuarioRepository usuarios;
    private final EventoRepository eventos;
    private final TipoEntradaRepository tipos;
    private final AsignacionValidadorRepository asignaciones;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final int stock;
    private final String password;

    public PerformanceDataInitializer(UsuarioRepository usuarios, EventoRepository eventos,
            TipoEntradaRepository tipos, AsignacionValidadorRepository asignaciones,
            PasswordEncoder encoder, JdbcTemplate jdbc,
            @Value("${ticketflow.performance.stock:25}") int stock,
            @Value("${ticketflow.performance.password}") String password) {
        this.usuarios = usuarios; this.eventos = eventos; this.tipos = tipos;
        this.asignaciones = asignaciones; this.encoder = encoder; this.jdbc = jdbc;
        this.stock = stock; this.password = password;
    }

    @Override @Transactional
    public void run(String... args) {
        String catalogo = jdbc.queryForObject("SELECT DATABASE()", String.class);
        String usuarioDb = jdbc.queryForObject("SELECT CURRENT_USER()", String.class);
        if (!"ticketflow_perf".equals(catalogo) || usuarioDb == null || !usuarioDb.startsWith("perf@")) {
            throw new IllegalStateException("Los fixtures de rendimiento requieren exclusivamente ticketflow_perf y el usuario perf.");
        }
        if (stock < 1 || stock >= 500) throw new IllegalArgumentException("PERF_STOCK debe estar entre 1 y 499.");
        if (usuarios.findByEmail("perf.organizador@ticketflow.test").isPresent()) return;
        if (usuarios.count() != 0 || eventos.count() != 0) {
            throw new IllegalStateException("El entorno experimental no esta vacio. No se modificaran sus datos.");
        }
        // Una sola codificacion BCrypt de una credencial ficticia compartida: evita medir el alta de usuarios.
        String hash = encoder.encode(password);
        Usuario organizador = usuario("organizador", Usuario.Rol.ORGANIZADOR, hash);
        usuario("vendedor", Usuario.Rol.COMPRADOR, hash);
        usuario("idempotencia", Usuario.Rol.COMPRADOR, hash);
        for (int i = 1; i <= 500; i++) usuario(String.format(java.util.Locale.ROOT, "comprador%03d", i), Usuario.Rol.COMPRADOR, hash);
        crear("PERF-AFORO", stock, organizador);
        for (int i = 1; i <= 4; i++) crear("PERF-DISTRIBUIDO-" + i, 500, organizador);
        crear("PERF-IDEMPOTENCIA", 1, organizador);
        crear("PERF-REVENTA", 1, organizador);
        Evento validacion = crear("PERF-VALIDACION", 1, organizador);
        crear("PERF-TRANSFERENCIA", 1, organizador);
        for (int i = 1; i <= 4; i++) {
            Usuario validador = usuario("validador" + i, Usuario.Rol.VALIDADOR, hash);
            validador.setOrganizadorResponsable(organizador);
            validador.setEstadoValidador(Usuario.EstadoValidador.ACTIVO);
            asignaciones.save(new AsignacionValidador(validacion, validador));
        }
    }

    private Usuario usuario(String alias, Usuario.Rol rol, String hash) {
        Usuario u = new Usuario(alias, "Rendimiento", "perf." + alias + "@ticketflow.test", hash, rol, null);
        u.setEmailVerificado(true);
        return usuarios.save(u);
    }

    private Evento crear(String titulo, int plazas, Usuario organizador) {
        LocalDateTime inicio = LocalDateTime.now().withSecond(0).withNano(0).plusDays(30);
        Evento ev = new Evento(titulo, "Fixture sintetico", inicio, inicio.plusHours(2),
                "Laboratorio", "Sin direccion real", null, plazas, organizador);
        ev.setEstado(Evento.EstadoEvento.PUBLICADO);
        ev.setPoliticaPrecioReventa(Evento.PoliticaPrecioReventa.PRECIO_ORIGINAL);
        ev = eventos.save(ev);
        tipos.save(new TipoEntrada("General", "Fixture", new BigDecimal("10.00"), plazas, ev));
        return ev;
    }
}
