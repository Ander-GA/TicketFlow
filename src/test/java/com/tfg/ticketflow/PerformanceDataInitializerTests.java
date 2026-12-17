package com.tfg.ticketflow;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.tfg.ticketflow.entity.*;
import com.tfg.ticketflow.repository.*;

class PerformanceDataInitializerTests {
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final EventoRepository eventos = mock(EventoRepository.class);
    private final TipoEntradaRepository tipos = mock(TipoEntradaRepository.class);
    private final AsignacionValidadorRepository asignaciones = mock(AsignacionValidadorRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final PerformanceDataInitializer initializer = new PerformanceDataInitializer(
        usuarios,eventos,tipos,asignaciones,encoder,jdbc,25,"synthetic-perf-password");
    @Test void noEscribeEnOtraBase() {
        when(jdbc.queryForObject("SELECT DATABASE()",String.class)).thenReturn("ticketflow_db");
        when(jdbc.queryForObject("SELECT CURRENT_USER()",String.class)).thenReturn("perf@%");
        assertThatThrownBy(initializer::run).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(usuarios,eventos,tipos,asignaciones,encoder);
    }
    @Test void generaFixturesSinDuplicarlos() {
        when(jdbc.queryForObject("SELECT DATABASE()",String.class)).thenReturn("ticketflow_perf");
        when(jdbc.queryForObject("SELECT CURRENT_USER()",String.class)).thenReturn("perf@%");
        when(usuarios.findByEmail("perf.organizador@ticketflow.test")).thenReturn(Optional.empty());
        when(encoder.encode("synthetic-perf-password")).thenReturn("fake-hash");
        when(usuarios.save(any(Usuario.class))).thenAnswer(i->i.getArgument(0));
        when(eventos.save(any(Evento.class))).thenAnswer(i->i.getArgument(0));
        initializer.run();
        verify(usuarios,times(507)).save(any(Usuario.class));
        verify(eventos,times(9)).save(any(Evento.class));
        verify(tipos,times(9)).save(any(TipoEntrada.class));
        verify(asignaciones,times(4)).save(any(AsignacionValidador.class));
        verify(encoder,times(1)).encode("synthetic-perf-password");
        when(usuarios.findByEmail("perf.organizador@ticketflow.test")).thenReturn(Optional.of(new Usuario()));
        initializer.run();
        verify(usuarios,times(507)).save(any(Usuario.class));
    }
}
