package com.tfg.ticketflow.service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tfg.ticketflow.dto.usuario.ValidadorRespuestaDTO;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.exception.ConflictoNegocioException;
import com.tfg.ticketflow.exception.RecursoNoEncontradoException;
import com.tfg.ticketflow.repository.UsuarioRepository;

@Service
public class ValidadorService {

    private static final SecureRandom ALEATORIO_SEGURO = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    public ValidadorService(UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Crear una cuenta de empleado vinculada al organizador autenticado.
    // La cuenta queda INACTIVA hasta disponer de una invitación verificable.
    @Transactional
    public ValidadorRespuestaDTO crearValidador(String emailOrganizador,
            String nombre, String apellidos, String email, String telefono) {

        String nombreNormalizado = normalizarObligatorio(nombre, 100, "nombre");
        String apellidosNormalizados = normalizarObligatorio(apellidos, 150, "apellidos");
        String emailNormalizado = normalizarEmail(email);
        String telefonoNormalizado = normalizarOpcional(telefono, 20, "teléfono");

        // Bloqueamos al organizador para comprobar sus permisos actuales.
        Usuario organizador = obtenerOrganizadorBloqueado(emailOrganizador);

        if (usuarioRepository.existsByEmail(emailNormalizado)) {
            throw new ConflictoNegocioException("Ya existe una cuenta con ese email.");
        }

        // Contraseña aleatoria NO entregada a nadie. El empleado no puede iniciar
        // sesión hasta completar un futuro proceso seguro de invitación.
        byte[] bytes = new byte[32];
        ALEATORIO_SEGURO.nextBytes(bytes);
        String secretoInutilizable = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(bytes);
        String passwordHash = passwordEncoder.encode(secretoInutilizable);

        Usuario validador = new Usuario(nombreNormalizado, apellidosNormalizados,
                emailNormalizado, passwordHash, Usuario.Rol.VALIDADOR,
                telefonoNormalizado);
        validador.setOrganizadorResponsable(organizador);
        validador.setEmailVerificado(false);
        validador.setActivo(false);

        try {
            // La restricción UNIQUE de email impide duplicados incluso
            // si otro organizador crea una cuenta concurrentemente.
            return new ValidadorRespuestaDTO(usuarioRepository.saveAndFlush(validador));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictoNegocioException(
                    "No se ha podido crear el validador. Comprueba que el email no esté registrado.");
        }
    }

    @Transactional(readOnly = true)
    public List<ValidadorRespuestaDTO> obtenerMisValidadores(String emailOrganizador) {
        Usuario organizador = obtenerOrganizador(emailOrganizador);

        return usuarioRepository.findByRolAndOrganizadorResponsableIdOrderByIdAsc(
                Usuario.Rol.VALIDADOR, organizador.getId())
                .stream().map(ValidadorRespuestaDTO::new).toList();
    }

    // La operación es idempotente: desactivar dos veces deja la cuenta inactiva.
    @Transactional
    public ValidadorRespuestaDTO desactivarValidador(Long validadorId,
            String emailOrganizador) {

        if (validadorId == null || validadorId <= 0) {
            throw new IllegalArgumentException("El identificador del validador no es válido.");
        }

        Usuario organizador = obtenerOrganizadorBloqueado(emailOrganizador);
        Usuario validador = usuarioRepository.bloquearValidadorDelOrganizador(
                validadorId, organizador.getId(), Usuario.Rol.VALIDADOR)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No se ha encontrado un validador de tu organización con ese identificador."));

        validador.setActivo(false);
        return new ValidadorRespuestaDTO(validador);
    }

    private Usuario obtenerOrganizador(String email) {
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new AccessDeniedException("No tienes permisos de organizador."));
        comprobarOrganizador(usuario);
        return usuario;
    }

    private Usuario obtenerOrganizadorBloqueado(String email) {
        Usuario usuario = usuarioRepository.findBloqueadoByEmail(email)
                .orElseThrow(() -> new AccessDeniedException("No tienes permisos de organizador."));
        comprobarOrganizador(usuario);
        return usuario;
    }

    private void comprobarOrganizador(Usuario usuario) {
        if (!Boolean.TRUE.equals(usuario.getActivo())
                || usuario.getRol() != Usuario.Rol.ORGANIZADOR) {
            throw new AccessDeniedException("No tienes permisos de organizador.");
        }
    }

    private String normalizarEmail(String email) {
        return normalizarObligatorio(email, 150, "email")
                .toLowerCase(Locale.ROOT);
    }

    private String normalizarObligatorio(String texto, int limite, String campo) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException("El campo " + campo + " es obligatorio.");
        }
        String normalizado = texto.trim();
        if (normalizado.length() > limite) {
            throw new IllegalArgumentException(
                    "El campo " + campo + " no puede superar los " + limite + " caracteres.");
        }
        return normalizado;
    }

    private String normalizarOpcional(String texto, int limite, String campo) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String normalizado = texto.trim();
        if (normalizado.length() > limite) {
            throw new IllegalArgumentException(
                    "El campo " + campo + " no puede superar los " + limite + " caracteres.");
        }
        return normalizado;
    }
}
