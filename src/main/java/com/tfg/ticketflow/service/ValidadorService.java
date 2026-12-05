package com.tfg.ticketflow.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tfg.ticketflow.dto.usuario.ValidadorCreacionRespuestaDTO;
import com.tfg.ticketflow.dto.usuario.ValidadorRespuestaDTO;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.entity.Usuario.EstadoValidador;
import com.tfg.ticketflow.exception.ConflictoNegocioException;
import com.tfg.ticketflow.exception.RecursoNoEncontradoException;
import com.tfg.ticketflow.repository.UsuarioRepository;

@Service
public class ValidadorService {

    private static final SecureRandom ALEATORIO_SEGURO = new SecureRandom();
    private static final Duration DURACION_CODIGO = Duration.ofHours(24);

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public ValidadorService(UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder, Clock reservasClock) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = reservasClock;
    }

    // Alta: solo la organización autenticada decide el rol y la vinculación.
    @Transactional
    public ValidadorCreacionRespuestaDTO crearValidador(String emailOrganizador,
            String nombre, String apellidos, String email, String telefono) {

        String nombreNormalizado = normalizarObligatorio(nombre, 100, "nombre");
        String apellidosNormalizados = normalizarObligatorio(apellidos, 150, "apellidos");
        String emailNormalizado = normalizarEmail(email);
        String telefonoNormalizado = TelefonoUtil.normalizar(telefono);

        Usuario organizador = obtenerOrganizadorBloqueado(emailOrganizador);
        if (usuarioRepository.existsByEmail(emailNormalizado)) {
            throw new ConflictoNegocioException("Ya existe una cuenta con ese email.");
        }

        // Nadie conoce esta contraseña aleatoria. El empleado escogerá otra al activar.
        String passwordProvisional = generarCodigoSeguro();
        Usuario validador = new Usuario(nombreNormalizado, apellidosNormalizados,
                emailNormalizado, passwordEncoder.encode(passwordProvisional),
                Usuario.Rol.VALIDADOR, telefonoNormalizado);
        validador.setOrganizadorResponsable(organizador);
        validador.setEmailVerificado(false); // El código NO demuestra la titularidad del email.
        validador.setEstadoValidador(EstadoValidador.PENDIENTE);

        String codigoActivacion = generarYGuardarCodigo(validador);
        try {
            Usuario guardado = usuarioRepository.saveAndFlush(validador);
            return new ValidadorCreacionRespuestaDTO(guardado, codigoActivacion);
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

    // Si se pierde o caduca el código, el organizador puede sustituirlo.
    // Un código antiguo queda invalidado inmediatamente.
    @Transactional
    public ValidadorCreacionRespuestaDTO regenerarCodigo(Long validadorId,
            String emailOrganizador) {

        Usuario organizador = obtenerOrganizadorBloqueado(emailOrganizador);
        Usuario validador = bloquearValidadorPropio(validadorId, organizador.getId());

        if (validador.getEstadoValidador() != EstadoValidador.PENDIENTE
                || validador.getCodigoActivacionHash() == null) {
            throw new ConflictoNegocioException(
                    "Esta cuenta no está pendiente de activación.");
        }

        String nuevoCodigo = generarYGuardarCodigo(validador);
        return new ValidadorCreacionRespuestaDTO(validador, nuevoCodigo);
    }

    // Activación pública: el código aleatorio es la credencial de un único uso.
    @Transactional
    public ValidadorRespuestaDTO activarValidador(String codigo, String passwordNueva) {
        if (codigo == null || !codigo.matches("[A-Za-z0-9_-]{43}")) {
            throw codigoInvalido();
        }
        if (passwordNueva == null || passwordNueva.length() < 8
                || passwordNueva.length() > 72 || passwordNueva.isBlank()) {
            throw new IllegalArgumentException("La contraseña debe tener entre 8 y 72 caracteres.");
        }

        String hash = calcularHash(codigo);
        Usuario validador = usuarioRepository.findByCodigoActivacionHash(hash)
                .orElseThrow(this::codigoInvalido);

        if (validador.getRol() != Usuario.Rol.VALIDADOR
                || validador.getOrganizadorResponsable() == null
                || validador.getEstadoValidador() != EstadoValidador.PENDIENTE
                || validador.getCodigoActivacionExpiracion() == null
                || !clock.instant().isBefore(validador.getCodigoActivacionExpiracion())) {
            throw codigoInvalido();
        }

        Usuario organizador = validador.getOrganizadorResponsable();
        if (!Boolean.TRUE.equals(organizador.getActivo())
                || organizador.getRol() != Usuario.Rol.ORGANIZADOR) {
            throw codigoInvalido();
        }

        validador.setPasswordHash(passwordEncoder.encode(passwordNueva));
        validador.setEstadoValidador(EstadoValidador.ACTIVO);
        // Consumir el código en la misma transacción que activa la cuenta.
        validador.setCodigoActivacionHash(null);
        validador.setCodigoActivacionExpiracion(null);
        return new ValidadorRespuestaDTO(validador);
    }

    // Desactivar invalida también un código pendiente; nunca reactiva por accidente.
    @Transactional
    public ValidadorRespuestaDTO desactivarValidador(Long validadorId,
            String emailOrganizador) {

        Usuario organizador = obtenerOrganizadorBloqueado(emailOrganizador);
        Usuario validador = bloquearValidadorPropio(validadorId, organizador.getId());
        if (validador.getEstadoValidador() != EstadoValidador.ARCHIVADO) {
            validador.invalidarSesiones();
        }
        validador.setEstadoValidador(EstadoValidador.ARCHIVADO);
        validador.setCodigoActivacionHash(null);
        validador.setCodigoActivacionExpiracion(null);
        return new ValidadorRespuestaDTO(validador);
    }

    @Transactional
    public ValidadorRespuestaDTO suspenderValidador(Long id, String email) {
        Usuario organizador = obtenerOrganizadorBloqueado(email);
        Usuario validador = bloquearValidadorPropio(id, organizador.getId());
        if (validador.getEstadoValidador() == EstadoValidador.SUSPENDIDO) {
            return new ValidadorRespuestaDTO(validador);
        }
        if (validador.getEstadoValidador() != EstadoValidador.ACTIVO) {
            throw new ConflictoNegocioException("Solo se puede suspender una cuenta activa.");
        }
        validador.invalidarSesiones();
        validador.setEstadoValidador(EstadoValidador.SUSPENDIDO);
        return new ValidadorRespuestaDTO(validador);
    }

    @Transactional
    public ValidadorRespuestaDTO reactivarValidador(Long id, String email) {
        Usuario organizador = obtenerOrganizadorBloqueado(email);
        Usuario validador = bloquearValidadorPropio(id, organizador.getId());
        if (validador.getEstadoValidador() == EstadoValidador.ACTIVO) {
            return new ValidadorRespuestaDTO(validador);
        }
        if (validador.getEstadoValidador() != EstadoValidador.SUSPENDIDO) {
            throw new ConflictoNegocioException("Solo se puede reactivar una cuenta suspendida.");
        }
        validador.setEstadoValidador(EstadoValidador.ACTIVO);
        return new ValidadorRespuestaDTO(validador);
    }

    // Recuperar una cuenta archivada exige una nueva credencial de un solo uso.
    @Transactional
    public ValidadorCreacionRespuestaDTO recuperarValidador(Long id, String email) {
        Usuario organizador = obtenerOrganizadorBloqueado(email);
        Usuario validador = bloquearValidadorPropio(id, organizador.getId());
        if (validador.getEstadoValidador() != EstadoValidador.ARCHIVADO) {
            throw new ConflictoNegocioException("Solo se puede recuperar una cuenta archivada.");
        }
        validador.invalidarSesiones(); // También cubre cuentas archivadas antes de incorporar la versión.
        validador.setEstadoValidador(EstadoValidador.PENDIENTE);
        return new ValidadorCreacionRespuestaDTO(validador, generarYGuardarCodigo(validador));
    }

    private Usuario bloquearValidadorPropio(Long validadorId, Long organizadorId) {
        if (validadorId == null || validadorId <= 0) {
            throw new IllegalArgumentException("El identificador del validador no es válido.");
        }
        return usuarioRepository.bloquearValidadorDelOrganizador(
                        validadorId, organizadorId, Usuario.Rol.VALIDADOR)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No se ha encontrado un validador de tu organización con ese identificador."));
    }

    private String generarYGuardarCodigo(Usuario validador) {
        String codigo = generarCodigoSeguro();
        validador.setCodigoActivacionHash(calcularHash(codigo));
        validador.setCodigoActivacionExpiracion(clock.instant().plus(DURACION_CODIGO));
        return codigo;
    }

    private String generarCodigoSeguro() {
        byte[] bytes = new byte[32];
        ALEATORIO_SEGURO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String calcularHash(String codigo) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(codigo.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("No está disponible SHA-256.", ex);
        }
    }

    private ConflictoNegocioException codigoInvalido() {
        return new ConflictoNegocioException("Código de activación inválido, caducado o utilizado.");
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
}
