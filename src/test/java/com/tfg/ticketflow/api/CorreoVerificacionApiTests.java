package com.tfg.ticketflow.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Verificación real con remitente SMTP simulado: sin redes ni contraseñas en los tests. */
@TestPropertySource(properties = "ticketflow.email.modo=smtp")
class CorreoVerificacionApiTests extends ApiTestSupport {

    @MockitoBean JavaMailSender mailSender;

    @Test
    void tokenDeUnSoloUsoVerificaElCorreoYNoPermiteReutilizacion() throws Exception {
        String email = "verificacion-test@example.test";
        mvc.perform(post("/api/v1/usuarios/registro").contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of(
                                "nombre", "Ana", "apellidos", "Pruebas",
                                "email", email, "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.emailVerificado").value(false));

        ArgumentCaptor<SimpleMailMessage> mensaje = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mensaje.capture());
        assertThat(mensaje.getValue().getTo()).containsExactly(email);
        Matcher matcher = Pattern.compile("verificarEmail=([A-Za-z0-9_-]{43})")
                .matcher(mensaje.getValue().getText());
        assertThat(matcher.find()).isTrue();
        String token = matcher.group(1);

        mvc.perform(post("/api/v1/usuarios/verificacion-email/confirmar")
                        .contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("codigo", token))))
                .andExpect(status().isNoContent());
        assertThat(usuarios.findByEmail(email).orElseThrow().getEmailVerificado()).isTrue();
        assertThat(usuarios.findByEmail(email).orElseThrow().getCodigoVerificacionEmailHash()).isNull();

        mvc.perform(post("/api/v1/usuarios/verificacion-email/confirmar")
                        .contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("codigo", token))))
                .andExpect(status().isConflict());
    }

    @Test
    void solicitarParaEmailDesconocidoNoRevelaSiExisteCuenta() throws Exception {
        mvc.perform(post("/api/v1/usuarios/verificacion-email/solicitar")
                        .contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("email", "desconocido@example.test"))))
                .andExpect(status().isAccepted());
    }
}
