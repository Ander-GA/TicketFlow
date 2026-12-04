package com.tfg.ticketflow.api;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.tfg.ticketflow.entity.Usuario;

class TelefonoValidacionApiTests extends ApiTestSupport {

    @Test
    void rechazaLetrasEnElTelefonoDelRegistro() throws Exception {
        mvc.perform(post("/api/v1/usuarios/registro")
                .contentType(APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of(
                        "nombre", "Ana", "apellidos", "Pruebas",
                        "email", "telefono-invalido@example.test",
                        "password", PASSWORD, "telefono", "string"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.telefono").exists());
    }

    @Test
    void aceptaTelefonoInternacionalYLoNormalizaAlGuardar() throws Exception {
        mvc.perform(post("/api/v1/usuarios/registro")
                .contentType(APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of(
                        "nombre", "Ana", "apellidos", "Pruebas",
                        "email", "telefono-valido@example.test",
                        "password", PASSWORD, "telefono", "+34 600 123 456"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.telefono").value("+34600123456"));
    }

    @Test
    void rechazaLetrasAlActualizarElPerfil() throws Exception {
        guardarUsuario("telefono-perfil@example.test", Usuario.Rol.COMPRADOR);
        String token = iniciarSesion("telefono-perfil@example.test", PASSWORD);
        mvc.perform(put("/api/v1/usuarios/perfil")
                .header(AUTHORIZATION, token)
                .contentType(APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of(
                        "nombre", "Ana", "apellidos", "Pruebas",
                        "telefono", "abc123456"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.telefono").exists());
    }
}
