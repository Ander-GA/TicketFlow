package com.tfg.ticketflow.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.tfg.ticketflow.entity.Usuario;

class ValidadoresActivacionApiTests extends ApiTestSupport {

    private static final String RUTA_ORGANIZADOR = "/api/v1/organizador/validadores";
    private static final String RUTA_ACTIVAR = "/api/v1/validadores/activar";
    private static final String EMAIL_ORGANIZADOR = "organizador-activacion@example.test";
    private static final String EMAIL_VALIDADOR = "validador-activacion@example.test";
    private static final Instant AHORA = Instant.parse("2027-03-01T10:00:00Z");

    @MockitoBean(name = "reservasClock") Clock reloj;

    @BeforeEach
    void fijarReloj() {
        when(reloj.instant()).thenReturn(AHORA);
    }

    @Test
    void activacionPorCodigoEsDeUnSoloUsoYPermiteIniciarSesion() throws Exception {
        guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
        String tokenOrganizador = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);
        var respuesta = crear(tokenOrganizador);

        String codigo = respuesta.get("codigoActivacion").stringValue();
        assertThat(codigo).hasSize(43);
        assertThat(respuesta.get("activo").booleanValue()).isFalse();
        assertThat(respuesta.get("fechaExpiracionCodigo").stringValue())
                .isEqualTo(AHORA.plusSeconds(86400).toString());

        Usuario validador = usuarios.findByEmail(EMAIL_VALIDADOR).orElseThrow();
        assertThat(validador.getCodigoActivacionHash()).hasSize(64).isNotEqualTo(codigo);
        assertThat(validador.getEmailVerificado()).isFalse();

        // La contraseña elegida no permite acceder antes de activar la cuenta.
        mvc.perform(post(LOGIN).contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of(
                                "email", EMAIL_VALIDADOR, "password", PASSWORD))))
                .andExpect(status().isUnauthorized());

        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion(codigo, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.emailVerificado").value(false))
                .andExpect(jsonPath("$.codigoActivacion").doesNotExist());

        Usuario activado = usuarios.findByEmail(EMAIL_VALIDADOR).orElseThrow();
        assertThat(activado.getCodigoActivacionHash()).isNull();
        assertThat(activado.getCodigoActivacionExpiracion()).isNull();
        assertThat(passwordEncoder.matches(PASSWORD, activado.getPasswordHash())).isTrue();

        String tokenEmpleado = iniciarSesion(EMAIL_VALIDADOR, PASSWORD);
        mvc.perform(get("/api/v1/usuarios/perfil").header(AUTHORIZATION, tokenEmpleado))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("VALIDADOR"));

        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion(codigo, "OtraPassword123!")))
                .andExpect(status().isConflict());
    }

    @Test
    void codigoCaducadoDebeRegenerarseYElAntiguoYaNoSirve() throws Exception {
        guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
        String tokenOrganizador = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);
        var creacion = crear(tokenOrganizador);
        String primero = creacion.get("codigoActivacion").stringValue();
        Long id = creacion.get("id").longValue();

        when(reloj.instant()).thenReturn(AHORA.plusSeconds(86400));
        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion(primero, PASSWORD)))
                .andExpect(status().isConflict());

        byte[] respuesta = mvc.perform(post(RUTA_ORGANIZADOR + "/{id}/regenerar-codigo", id)
                        .header(AUTHORIZATION, tokenOrganizador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andReturn().getResponse().getContentAsByteArray();
        String segundo = json.readTree(respuesta).get("codigoActivacion").stringValue();
        assertThat(segundo).isNotEqualTo(primero);

        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion(primero, PASSWORD)))
                .andExpect(status().isConflict());

        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion(segundo, PASSWORD)))
                .andExpect(status().isOk());

        mvc.perform(post(RUTA_ORGANIZADOR + "/{id}/regenerar-codigo", id)
                        .header(AUTHORIZATION, tokenOrganizador))
                .andExpect(status().isConflict());
    }

    @Test
    void desactivarUnPendienteAnulaSuCodigo() throws Exception {
        guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
        String tokenOrganizador = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);
        var creacion = crear(tokenOrganizador);
        Long id = creacion.get("id").longValue();
        String codigo = creacion.get("codigoActivacion").stringValue();

        mvc.perform(patch(RUTA_ORGANIZADOR + "/{id}/desactivar", id)
                        .header(AUTHORIZATION, tokenOrganizador))
                .andExpect(status().isOk());

        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion(codigo, PASSWORD)))
                .andExpect(status().isConflict());
        mvc.perform(post(RUTA_ORGANIZADOR + "/{id}/regenerar-codigo", id)
                        .header(AUTHORIZATION, tokenOrganizador))
                .andExpect(status().isConflict());
    }

    @Test
    void soloElOrganizadorResponsablePuedeRegenerarCodigo() throws Exception {
        guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
        guardarUsuario("otro-organizador-activacion@example.test", Usuario.Rol.ORGANIZADOR);
        String primero = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);
        String segundo = iniciarSesion("otro-organizador-activacion@example.test", PASSWORD);
        Long id = crear(primero).get("id").longValue();

        mvc.perform(post(RUTA_ORGANIZADOR + "/{id}/regenerar-codigo", id))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA_ORGANIZADOR + "/{id}/regenerar-codigo", id)
                        .header(AUTHORIZATION, segundo))
                .andExpect(status().isNotFound());
    }

    @Test
    void validaDatosYRechazaCodigosInventados() throws Exception {
        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.codigo").exists())
                .andExpect(jsonPath("$.errores.passwordNueva").exists());

        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion("demasiado-corto", PASSWORD)))
                .andExpect(status().isBadRequest());

        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion("A".repeat(43), PASSWORD)))
                .andExpect(status().isConflict());

        mvc.perform(post(RUTA_ACTIVAR).contentType(APPLICATION_JSON)
                        .content(datosActivacion("A".repeat(43), "corta")))
                .andExpect(status().isBadRequest());
    }

    private tools.jackson.databind.JsonNode crear(String tokenOrganizador) throws Exception {
        byte[] respuesta = mvc.perform(post(RUTA_ORGANIZADOR)
                        .header(AUTHORIZATION, tokenOrganizador)
                        .contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of(
                                "nombre", "Empleado", "apellidos", "Pruebas",
                                "email", EMAIL_VALIDADOR))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigoActivacion").exists())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(respuesta);
    }

    private byte[] datosActivacion(String codigo, String passwordNueva) {
        return json.writeValueAsBytes(Map.of(
                "codigo", codigo, "passwordNueva", passwordNueva));
    }
}
