package com.tfg.ticketflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.repository.EventoRepository;
import com.tfg.ticketflow.repository.UsuarioRepository;

class DataInitializerTests {

        @Test
        void respetaLosUsuariosYEventosExistentesEnLaInicializacionLocal() {
                UsuarioRepository usuarios = mock(UsuarioRepository.class);
                EventoRepository eventos = mock(EventoRepository.class);
                PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

                Usuario organizador = new Usuario("Organizador", "Pruebas", "organizador@ticketflow.com",
                        "hash-actual", Usuario.Rol.ORGANIZADOR, null);
                Usuario validador = new Usuario("Validador", "Pruebas", "validador@ticketflow.com",
                        "hash-actual", Usuario.Rol.VALIDADOR, null);
                validador.setOrganizadorResponsable(organizador);

                when(usuarios.existsByEmail(anyString())).thenReturn(true);
                when(usuarios.findByEmail("organizador@ticketflow.com"))
                        .thenReturn(Optional.of(organizador));
                when(usuarios.findByEmail("validador@ticketflow.com"))
                        .thenReturn(Optional.of(validador));
                when(eventos.existsByTituloAndOrganizador(anyString(), eq(organizador)))
                        .thenReturn(true);

                new DataInitializer(usuarios, eventos, passwordEncoder).run();

                verify(usuarios, times(4)).existsByEmail(anyString());
                verify(eventos, times(5)).existsByTituloAndOrganizador(anyString(), eq(organizador));
                verify(usuarios, never()).save(any());
                verify(eventos, never()).save(any());
                verifyNoInteractions(passwordEncoder);
        }

        @Test
        void reparaUnicamenteLaVinculacionDelValidadorDePruebaExistente() {
                UsuarioRepository usuarios = mock(UsuarioRepository.class);
                EventoRepository eventos = mock(EventoRepository.class);
                PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

                Usuario organizador = new Usuario("Organizador", "Pruebas", "organizador@ticketflow.com",
                        "hash-organizador", Usuario.Rol.ORGANIZADOR, null);
                Usuario validador = new Usuario("Validador", "Pruebas", "validador@ticketflow.com",
                        "hash-validador", Usuario.Rol.VALIDADOR, null);
                validador.setActivo(false);

                when(usuarios.existsByEmail(anyString())).thenReturn(true);
                when(usuarios.findByEmail("organizador@ticketflow.com"))
                        .thenReturn(Optional.of(organizador));
                when(usuarios.findByEmail("validador@ticketflow.com"))
                        .thenReturn(Optional.of(validador));
                when(eventos.existsByTituloAndOrganizador(anyString(), eq(organizador)))
                        .thenReturn(true);

                new DataInitializer(usuarios, eventos, passwordEncoder).run();

                assertThat(validador.getOrganizadorResponsable()).isSameAs(organizador);
                assertThat(validador.getActivo()).isFalse();
                assertThat(validador.getPasswordHash()).isEqualTo("hash-validador");
                verify(usuarios).save(validador);
                verifyNoInteractions(passwordEncoder);
                verify(eventos, never()).save(any());
        }
}
