package com.tfg.ticketflow.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.tfg.ticketflow.entity.Usuario;

class ValidadoresApiTests extends ApiTestSupport {

        private static final String RUTA = "/api/v1/organizador/validadores";
        private static final String EMAIL_ORGANIZADOR = "organizador-val@example.test";
        private static final String EMAIL_OTRO = "otro-organizador@example.test";
        private static final String EMAIL_EMPLEADO = "empleado@example.test";

        @Test
        void creaUnValidadorInactivoVinculadoAlOrganizador() throws Exception {
                Usuario organizador = guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
                String token = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);

                mvc.perform(post(RUTA).header(AUTHORIZATION, token)
                                .contentType(APPLICATION_JSON)
                                .content(datosValidador("EMPLEADO@EXAMPLE.TEST")))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.nombre").value("Empleado"))
                        .andExpect(jsonPath("$.apellidos").value("Pruebas"))
                        .andExpect(jsonPath("$.email").value(EMAIL_EMPLEADO))
                        .andExpect(jsonPath("$.activo").value(false))
                        .andExpect(jsonPath("$.emailVerificado").value(false))
                        .andExpect(jsonPath("$.organizadorId").value(organizador.getId().intValue()))
                        .andExpect(jsonPath("$.passwordHash").doesNotExist());

                Usuario empleado = usuarios.findByEmail(EMAIL_EMPLEADO).orElseThrow();
                assertThat(empleado.getRol()).isEqualTo(Usuario.Rol.VALIDADOR);
                assertThat(empleado.getOrganizadorResponsable().getId()).isEqualTo(organizador.getId());
                assertThat(empleado.getActivo()).isFalse();
                assertThat(empleado.getEmailVerificado()).isFalse();
                assertThat(empleado.getPasswordHash()).isNotBlank();
                assertThat(passwordEncoder.matches(PASSWORD, empleado.getPasswordHash())).isFalse();

                // Incluso con una contraseña válida, la cuenta inactiva debe ser rechazada.
                empleado.setPasswordHash(passwordEncoder.encode(PASSWORD));
                usuarios.saveAndFlush(empleado);
                mvc.perform(post(LOGIN).contentType(APPLICATION_JSON)
                                .content(json.writeValueAsBytes(Map.of(
                                        "email", EMAIL_EMPLEADO, "password", PASSWORD))))
                        .andExpect(status().isUnauthorized());
        }

        @Test
        void listaSoloLosEmpleadosPropios() throws Exception {
                guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
                guardarUsuario(EMAIL_OTRO, Usuario.Rol.ORGANIZADOR);
                guardarUsuario("validador-sin-organizador@example.test", Usuario.Rol.VALIDADOR);
                String primero = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);
                String segundo = iniciarSesion(EMAIL_OTRO, PASSWORD);

                crear(primero, "primero@example.test").andExpect(status().isCreated());
                crear(primero, "segundo@example.test").andExpect(status().isCreated());
                crear(segundo, "tercero@example.test").andExpect(status().isCreated());

                mvc.perform(get(RUTA).header(AUTHORIZATION, primero))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(2))
                        .andExpect(jsonPath("$[0].email").value("primero@example.test"))
                        .andExpect(jsonPath("$[1].email").value("segundo@example.test"));

                mvc.perform(get(RUTA).header(AUTHORIZATION, segundo))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(1))
                        .andExpect(jsonPath("$[0].email").value("tercero@example.test"));
        }

        @Test
        void noPermiteGestionarEmpleadosDeOtroOrganizador() throws Exception {
                Usuario organizador = guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
                guardarUsuario(EMAIL_OTRO, Usuario.Rol.ORGANIZADOR);
                String primero = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);
                String segundo = iniciarSesion(EMAIL_OTRO, PASSWORD);

                Long id = leerId(crear(primero, EMAIL_EMPLEADO).andExpect(status().isCreated()));
                Usuario empleado = usuarios.findById(id).orElseThrow();
                empleado.setActivo(true);
                usuarios.saveAndFlush(empleado);

                mvc.perform(patch(RUTA + "/{id}/desactivar", id)
                                .header(AUTHORIZATION, segundo))
                        .andExpect(status().isNotFound());

                mvc.perform(patch(RUTA + "/{id}/desactivar", 99999L)
                                .header(AUTHORIZATION, primero))
                        .andExpect(status().isNotFound());

                Usuario empleadoTrasRechazo = usuarios.findById(id).orElseThrow();
                assertThat(empleadoTrasRechazo.getOrganizadorResponsable().getId()).isEqualTo(organizador.getId());
                assertThat(empleadoTrasRechazo.getActivo()).isTrue();
        }

        @Test
        void soloOrganizadorPuedeGestionarValidadores() throws Exception {
                mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
                mvc.perform(post(RUTA).contentType(APPLICATION_JSON)
                                .content(datosValidador(EMAIL_EMPLEADO)))
                        .andExpect(status().isUnauthorized());

                for (Usuario.Rol rol : new Usuario.Rol[]{
                        Usuario.Rol.COMPRADOR, Usuario.Rol.ADMIN, Usuario.Rol.VALIDADOR}) {
                String email = rol.name().toLowerCase() + "@example.test";
                guardarUsuario(email, rol);
                String token = iniciarSesion(email, PASSWORD);

                mvc.perform(get(RUTA).header(AUTHORIZATION, token))
                        .andExpect(status().isForbidden());
                crear(token, EMAIL_EMPLEADO).andExpect(status().isForbidden());
                mvc.perform(patch(RUTA + "/1/desactivar")
                                .header(AUTHORIZATION, token))
                        .andExpect(status().isForbidden());
                }
                assertThat(usuarios.findByEmail(EMAIL_EMPLEADO)).isEmpty();
        }

        @Test
        void rechazaDatosInvalidosYEmailsYaRegistrados() throws Exception {
                guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
                String token = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);

                mvc.perform(post(RUTA).header(AUTHORIZATION, token)
                                .contentType(APPLICATION_JSON).content("{}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errores.nombre").exists())
                        .andExpect(jsonPath("$.errores.apellidos").exists())
                        .andExpect(jsonPath("$.errores.email").exists());

                crear(token, "no-es-email").andExpect(status().isBadRequest());
                crear(token, EMAIL_EMPLEADO).andExpect(status().isCreated());
                crear(token, "EMPLEADO@EXAMPLE.TEST").andExpect(status().isConflict());
                crear(token, EMAIL_ORGANIZADOR).andExpect(status().isConflict());
                assertThat(usuarios.count()).isEqualTo(2);
        }

        @Test
        void dosOrganizadoresNoPuedenRegistrarElMismoEmailConcurrentemente() throws Exception {
                Usuario organizador = guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
                Usuario otro = guardarUsuario(EMAIL_OTRO, Usuario.Rol.ORGANIZADOR);
                String primero = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);
                String segundo = iniciarSesion(EMAIL_OTRO, PASSWORD);
                CyclicBarrier inicio = new CyclicBarrier(2);

                var ejecutor = Executors.newFixedThreadPool(2);
                try {
                var altaPrimero = ejecutor.submit(() -> {
                        inicio.await(5, TimeUnit.SECONDS);
                        return crear(primero, EMAIL_EMPLEADO).andReturn().getResponse().getStatus();
                });
                var altaSegundo = ejecutor.submit(() -> {
                        inicio.await(5, TimeUnit.SECONDS);
                        return crear(segundo, "EMPLEADO@EXAMPLE.TEST").andReturn().getResponse().getStatus();
                });

                int estadoPrimero = altaPrimero.get(15, TimeUnit.SECONDS);
                int estadoSegundo = altaSegundo.get(15, TimeUnit.SECONDS);
                assertThat(new int[]{estadoPrimero, estadoSegundo}).containsExactlyInAnyOrder(201, 409);
                Usuario empleado = usuarios.findByEmail(EMAIL_EMPLEADO).orElseThrow();
                assertThat(empleado.getOrganizadorResponsable().getId())
                        .isEqualTo(estadoPrimero == 201 ? organizador.getId() : otro.getId());
                assertThat(usuarios.count()).isEqualTo(3);
                } finally {
                ejecutor.shutdownNow();
                }
        }

        @Test
        void desactivacionEsIdempotenteYRevocaJwtPrevio() throws Exception {
                guardarUsuario(EMAIL_ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
                String tokenOrganizador = iniciarSesion(EMAIL_ORGANIZADOR, PASSWORD);
                Long id = leerId(crear(tokenOrganizador, EMAIL_EMPLEADO)
                        .andExpect(status().isCreated()));

                // Simular una futura invitación completada: aquí solo preparamos el fixture.
                // NO existe un endpoint público que permita hacer esto por ahora.
                Usuario empleado = usuarios.findById(id).orElseThrow();
                empleado.setPasswordHash(passwordEncoder.encode(PASSWORD));
                empleado.setEmailVerificado(true);
                empleado.setActivo(true);
                usuarios.saveAndFlush(empleado);

                String tokenEmpleado = iniciarSesion(EMAIL_EMPLEADO, PASSWORD);
                mvc.perform(get("/api/v1/usuarios/perfil")
                                .header(AUTHORIZATION, tokenEmpleado))
                        .andExpect(status().isOk());

                mvc.perform(patch(RUTA + "/{id}/desactivar", id)
                                .header(AUTHORIZATION, tokenOrganizador))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.activo").value(false));

                mvc.perform(patch(RUTA + "/{id}/desactivar", id)
                                .header(AUTHORIZATION, tokenOrganizador))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.activo").value(false));

                mvc.perform(get("/api/v1/usuarios/perfil")
                                .header(AUTHORIZATION, tokenEmpleado))
                        .andExpect(status().isUnauthorized());
                assertThat(usuarios.findById(id).orElseThrow().getActivo()).isFalse();
        }

        private ResultActions crear(String token, String email) throws Exception {
                return mvc.perform(post(RUTA).header(AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content(datosValidador(email)));
        }

        private byte[] datosValidador(String email) {
                return json.writeValueAsBytes(Map.of(
                        "nombre", "  Empleado  ",
                        "apellidos", "  Pruebas ",
                        "email", email,
                        "telefono", " 600123456 ",
                        // No debe ser posible otorgar permisos mediante parámetros.
                        "rol", "ADMIN",
                        "activo", true,
                        "password", PASSWORD,
                        "organizadorResponsable", 99999
                ));
        }

        private Long leerId(ResultActions respuesta) {
                return json.readTree(respuesta.andReturn()
                        .getResponse().getContentAsByteArray()).get("id").longValue();
        }
}
