package com.tfg.ticketflow.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.exception.ConflictoNegocioException;
import com.tfg.ticketflow.repository.UsuarioRepository;

/** Verificación de correo: token aleatorio de un solo uso, persistido solo como SHA-256. */
@Service
public class VerificacionEmailService {

    private static final Logger log = LoggerFactory.getLogger(VerificacionEmailService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration DURACION = Duration.ofMinutes(30);
    private static final Duration ESPERA_REENVIO = Duration.ofSeconds(60);

    private final UsuarioRepository usuarios;
    private final Clock clock;
    private final ObjectProvider<JavaMailSender> proveedorCorreo;
    private final String modo;
    private final String remitente;
    private final String frontendUrl;

    public VerificacionEmailService(UsuarioRepository usuarios, Clock reservasClock,
            ObjectProvider<JavaMailSender> proveedorCorreo,
            @Value("${ticketflow.email.modo:consola}") String modo,
            @Value("${ticketflow.email.remitente:no-reply@ticketflow.local}") String remitente,
            @Value("${ticketflow.email.frontend-url:http://localhost:8080}") String frontendUrl) {
        this.usuarios = usuarios;
        this.clock = reservasClock;
        this.proveedorCorreo = proveedorCorreo;
        this.modo = modo;
        this.remitente = remitente;
        this.frontendUrl = frontendUrl;
    }

    /** Llamar después de guardar un usuario. Para reenvíos la respuesta HTTP debe ser genérica. */
    @Transactional
    public void solicitar(String email) {
        if (email == null || email.isBlank()) return;
        String normalizado = email.trim().toLowerCase(Locale.ROOT);
        Usuario usuario = usuarios.findBloqueadoByEmail(normalizado).orElse(null);
        if (usuario == null || !Boolean.TRUE.equals(usuario.getActivo())
                || Boolean.TRUE.equals(usuario.getEmailVerificado())
                || usuario.getRol() == Usuario.Rol.VALIDADOR) {
            return;
        }
        Instant ahora = clock.instant();
        Instant ultimo = usuario.getFechaUltimoEnvioVerificacion();
        if (ultimo != null && ahora.isBefore(ultimo.plus(ESPERA_REENVIO))) return;

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String codigo = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        usuario.setCodigoVerificacionEmailHash(hash(codigo));
        usuario.setCodigoVerificacionEmailExpiracion(ahora.plus(DURACION));
        usuario.setFechaUltimoEnvioVerificacion(ahora);
        // El email se envía únicamente después de confirmar el token en la BD.
        String destinatario = usuario.getEmail();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { enviarSeguro(destinatario, codigo); }
            });
        } else {
            // Fallback para una invocación excepcional sin transacción.
            enviarSeguro(destinatario, codigo);
        }
    }

    @Transactional
    public void confirmar(String codigo) {
        if (codigo == null || !codigo.matches("[A-Za-z0-9_-]{43}")) throw codigoInvalido();
        Usuario usuario = usuarios.findByCodigoVerificacionEmailHash(hash(codigo))
                .orElseThrow(this::codigoInvalido);
        if (!Boolean.TRUE.equals(usuario.getActivo())
                || Boolean.TRUE.equals(usuario.getEmailVerificado())
                || usuario.getCodigoVerificacionEmailExpiracion() == null
                || !clock.instant().isBefore(usuario.getCodigoVerificacionEmailExpiracion())) {
            throw codigoInvalido();
        }
        usuario.setEmailVerificado(true);
        usuario.setCodigoVerificacionEmailHash(null);
        usuario.setCodigoVerificacionEmailExpiracion(null);
    }

    private void enviarSeguro(String destinatario, String codigo) {
        try {
            String link = frontendUrl.replaceAll("/+$", "")
                    + "/?verificarEmail=" + codigo;
            if ("consola".equalsIgnoreCase(modo)) {
                // SOLO desarrollo local: jamás activar este modo en producción.
                log.warn("[SOLO DESARROLLO] Verificación de email para {}: {}", destinatario, link);
                return;
            }
            if (!"smtp".equalsIgnoreCase(modo)) {
                log.error("Modo de correo desconocido: {}", modo);
                return;
            }
            JavaMailSender sender = proveedorCorreo.getIfAvailable();
            if (sender == null) {
                log.error("No hay JavaMailSender: configura spring.mail.host para usar SMTP.");
                return;
            }
            SimpleMailMessage correo = new SimpleMailMessage();
            correo.setTo(destinatario);
            correo.setFrom(remitente);
            correo.setSubject("TicketFlow - Verifica tu correo");
            correo.setText("Para verificar tu cuenta abre este enlace (válido 30 minutos):\n"
                    + link + "\nSi no solicitaste esta cuenta, ignora el mensaje.");
            sender.send(correo);
        } catch (RuntimeException error) {
            // Registro y código quedan disponibles: el usuario puede reintentar después del límite.
            log.error("No ha sido posible enviar el correo de verificación a {}", destinatario, error);
        }
    }

    private String hash(String valor) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no está disponible", e);
        }
    }

    private ConflictoNegocioException codigoInvalido() {
        return new ConflictoNegocioException("Código de verificación inválido, caducado o utilizado.");
    }
}
