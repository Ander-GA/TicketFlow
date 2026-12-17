package com.tfg.ticketflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.tfg.ticketflow.entity.Evento;
import com.tfg.ticketflow.entity.SolicitudOrganizador;
import com.tfg.ticketflow.entity.TipoEntrada;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.repository.EventoRepository;
import com.tfg.ticketflow.repository.SolicitudOrganizadorRepository;
import com.tfg.ticketflow.repository.TipoEntradaRepository;
import com.tfg.ticketflow.repository.UsuarioRepository;

class DataInitializerTests {

    @Test
    void rechazaContrasenaDemoVaciaAntesDePersistir() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        EventoRepository eventos = mock(EventoRepository.class);
        TipoEntradaRepository tipos = mock(TipoEntradaRepository.class);
        SolicitudOrganizadorRepository solicitudes = mock(SolicitudOrganizadorRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        DataInitializer inicializador = new DataInitializer(usuarios, eventos, tipos, solicitudes, encoder);
        ReflectionTestUtils.setField(inicializador, "passwordDemo", "");

        assertThatThrownBy(inicializador::run).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(usuarios, eventos, tipos, solicitudes, encoder);
    }

    @Test
    void creaEscenariosDePruebaYNoDuplicaRegistrosEnUnSegundoArranque() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        EventoRepository eventos = mock(EventoRepository.class);
        TipoEntradaRepository tipos = mock(TipoEntradaRepository.class);
        SolicitudOrganizadorRepository solicitudes = mock(SolicitudOrganizadorRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        Map<String, Usuario> usuariosGuardados = new HashMap<>();
        Map<String, Evento> eventosGuardados = new HashMap<>();
        Map<Long, List<TipoEntrada>> tiposGuardados = new HashMap<>();
        Map<Long, List<SolicitudOrganizador>> solicitudesGuardadas = new HashMap<>();
        AtomicLong proximoUsuarioId = new AtomicLong(1);
        AtomicLong proximoEventoId = new AtomicLong(1);

        when(encoder.encode(anyString())).thenReturn("hash-demo");
        when(usuarios.findByEmail(anyString())).thenAnswer(inv ->
                Optional.ofNullable(usuariosGuardados.get(inv.getArgument(0))));
        when(usuarios.save(any(Usuario.class))).thenAnswer(inv -> {
            Usuario usuario = inv.getArgument(0);
            if (usuario.getId() == null) {
                usuario.setId(proximoUsuarioId.getAndIncrement());
            }
            usuariosGuardados.put(usuario.getEmail(), usuario);
            return usuario;
        });
        when(eventos.findByTituloAndOrganizador(anyString(), any(Usuario.class)))
                .thenAnswer(inv -> Optional.ofNullable(eventosGuardados.get(inv.getArgument(0))));
        when(eventos.save(any(Evento.class))).thenAnswer(inv -> {
            Evento evento = inv.getArgument(0);
            if (evento.getId() == null) {
                evento.setId(proximoEventoId.getAndIncrement());
            }
            eventosGuardados.put(evento.getTitulo(), evento);
            return evento;
        });
        when(tipos.sumarCantidadTotal(anyLong())).thenAnswer(inv ->
                tiposGuardados.getOrDefault(inv.getArgument(0), List.of()).stream()
                        .mapToLong(t -> t.getCantidadTotal()).sum());
        when(tipos.save(any(TipoEntrada.class))).thenAnswer(inv -> {
            TipoEntrada tipo = inv.getArgument(0);
            tiposGuardados.computeIfAbsent(tipo.getEvento().getId(), k -> new ArrayList<>()).add(tipo);
            return tipo;
        });
        when(solicitudes.findBySolicitanteIdOrderByFechaSolicitudDescIdDesc(anyLong()))
                .thenAnswer(inv -> List.copyOf(solicitudesGuardadas.getOrDefault(inv.getArgument(0), List.of())));
        when(solicitudes.save(any(SolicitudOrganizador.class))).thenAnswer(inv -> {
            SolicitudOrganizador solicitud = inv.getArgument(0);
            solicitudesGuardadas.computeIfAbsent(
                    solicitud.getSolicitante().getId(), k -> new ArrayList<>()).add(solicitud);
            return solicitud;
        });

        DataInitializer inicializador = new DataInitializer(usuarios, eventos, tipos, solicitudes, encoder);
        ReflectionTestUtils.setField(inicializador, "passwordDemo", "Demo-privada-1234");
        inicializador.run();
        verify(encoder, times(8)).encode("Demo-privada-1234");

        assertThat(usuariosGuardados).hasSize(8);
        assertThat(eventosGuardados).hasSize(6);
        assertThat(tiposGuardados.values().stream().mapToInt(List::size).sum()).isEqualTo(10);
        assertThat(solicitudesGuardadas.values().stream().mapToInt(List::size).sum()).isEqualTo(3);

        assertThat(usuariosGuardados.get("demo.sinverificar@ticketflow.test").getEmailVerificado())
                .isFalse();
        assertThat(usuariosGuardados.get("validador@ticketflow.com").getOrganizadorResponsable())
                .isSameAs(usuariosGuardados.get("organizador@ticketflow.com"));

        inicializador.run();

        assertThat(usuariosGuardados).hasSize(8);
        assertThat(eventosGuardados).hasSize(6);
        assertThat(tiposGuardados.values().stream().mapToInt(List::size).sum()).isEqualTo(10);
        assertThat(solicitudesGuardadas.values().stream().mapToInt(List::size).sum()).isEqualTo(3);

        Long conciertoId = eventosGuardados.get("DEMO | Concierto con entradas disponibles").getId();
        tiposGuardados.get(conciertoId).clear();
        inicializador.run();
        assertThat(tiposGuardados.get(conciertoId)).isEmpty();
    }
}
