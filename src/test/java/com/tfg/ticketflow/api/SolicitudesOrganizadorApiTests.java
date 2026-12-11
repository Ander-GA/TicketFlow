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
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.tfg.ticketflow.exception.ConflictoNegocioException;
import com.tfg.ticketflow.service.SolicitudOrganizadorService;

import com.tfg.ticketflow.entity.SolicitudOrganizador.EstadoSolicitud;
import com.tfg.ticketflow.entity.Usuario;

class SolicitudesOrganizadorApiTests extends ApiTestSupport {

        private static final String SOLICITUDES = "/api/v1/usuarios/solicitudes-organizador";
        private static final String ADMIN = "/api/v1/admin/solicitudes-organizador";
        private static final String EMAIL_COMPRADOR = "comprador-solicitud@example.test";
        private static final String EMAIL_ADMIN = "admin-solicitud@example.test";
        private static final String MOTIVO = "Quiero organizar encuentros de tecnología.";

        @Autowired SolicitudOrganizadorService servicio;

        private Usuario compradorVerificado() {
                Usuario usuario = guardarUsuario(EMAIL_COMPRADOR, Usuario.Rol.COMPRADOR);
                usuario.setEmailVerificado(true);
                return usuarios.save(usuario);
        }

        @Test
        void compradorSinVerificarNoPuedeSolicitar() throws Exception {
                guardarUsuario(EMAIL_COMPRADOR, Usuario.Rol.COMPRADOR);
                String token = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);
                mvc.perform(post(SOLICITUDES).header(AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content(datosMotivo(MOTIVO)))
                        .andExpect(status().isConflict());
                assertThat(solicitudesOrganizador.count()).isZero();
        }

        @Test
        void compradorSolicitaYConsultaYNoPuedeDuplicarPendiente() throws Exception {
                Usuario comprador = compradorVerificado();
                String token = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);

                mvc.perform(post(SOLICITUDES)
                                .header(AUTHORIZATION, token)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo(MOTIVO)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                        .andExpect(jsonPath("$.solicitanteId").value(comprador.getId().intValue()))
                        .andExpect(jsonPath("$.motivo").value(MOTIVO))
                        .andExpect(jsonPath("$.administradorId").doesNotExist());

                mvc.perform(get(SOLICITUDES).header(AUTHORIZATION, token))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(1));

                mvc.perform(post(SOLICITUDES)
                                .header(AUTHORIZATION, token)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo("Otra solicitud")))
                        .andExpect(status().isConflict());

                assertThat(solicitudesOrganizador.count()).isEqualTo(1);
                assertThat(usuarios.findById(comprador.getId()).orElseThrow().getRol())
                        .isEqualTo(Usuario.Rol.COMPRADOR);
        }

        @Test
        void soloCompradorPuedeSolicitarYSoloAdminPuedeResolver() throws Exception {
                mvc.perform(post(SOLICITUDES)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo(MOTIVO)))
                        .andExpect(status().isUnauthorized());

                guardarUsuario(EMAIL_ADMIN, Usuario.Rol.ADMIN);
                String tokenAdmin = iniciarSesion(EMAIL_ADMIN, PASSWORD);
                mvc.perform(post(SOLICITUDES)
                                .header(AUTHORIZATION, tokenAdmin)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo(MOTIVO)))
                        .andExpect(status().isForbidden());

                guardarUsuario("organizador-solicitud@example.test", Usuario.Rol.ORGANIZADOR);
                String tokenOrganizador = iniciarSesion("organizador-solicitud@example.test", PASSWORD);
                mvc.perform(post(SOLICITUDES)
                                .header(AUTHORIZATION, tokenOrganizador)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo(MOTIVO)))
                        .andExpect(status().isForbidden());

                compradorVerificado();
                String tokenComprador = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);
                mvc.perform(get(ADMIN).header(AUTHORIZATION, tokenComprador))
                        .andExpect(status().isForbidden());
                mvc.perform(patch(ADMIN + "/1/aprobar").header(AUTHORIZATION, tokenComprador))
                        .andExpect(status().isForbidden());
        }

        @Test
        void adminApruebaYElCompradorObtieneRolSoloTrasNuevoLogin() throws Exception {
                Usuario comprador = compradorVerificado();
                guardarUsuario(EMAIL_ADMIN, Usuario.Rol.ADMIN);

                String tokenComprador = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);
                String tokenAdmin = iniciarSesion(EMAIL_ADMIN, PASSWORD);
                Long id = crearSolicitud(tokenComprador);

                mvc.perform(get(ADMIN).header(AUTHORIZATION, tokenAdmin))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(1))
                        .andExpect(jsonPath("$[0].id").value(id.intValue()));

                mvc.perform(patch(ADMIN + "/{id}/aprobar", id)
                                .header(AUTHORIZATION, tokenAdmin))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.estado").value("APROBADA"))
                        .andExpect(jsonPath("$.fechaResolucion").exists());

                assertThat(usuarios.findById(comprador.getId()).orElseThrow().getRol())
                        .isEqualTo(Usuario.Rol.ORGANIZADOR);
                assertThat(solicitudesOrganizador.findById(id).orElseThrow().getEstado())
                        .isEqualTo(EstadoSolicitud.APROBADA);

                // El JWT previo contiene COMPRADOR y queda invalidado por nuestro convertidor.
                mvc.perform(get(SOLICITUDES).header(AUTHORIZATION, tokenComprador))
                        .andExpect(status().isUnauthorized());

                String nuevoToken = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);
                mvc.perform(get(EVENTOS + "/mis-eventos")
                                .header(AUTHORIZATION, nuevoToken))
                        .andExpect(status().isOk());
                mvc.perform(get(SOLICITUDES).header(AUTHORIZATION, nuevoToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$[0].estado").value("APROBADA"));
                mvc.perform(get(ADMIN).header(AUTHORIZATION, tokenAdmin))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(0));
                mvc.perform(get(ADMIN).param("todas", "true").header(AUTHORIZATION, tokenAdmin))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$[0].estado").value("APROBADA"));
        }

        @Test
        void adminRechazaConMotivoYPermiteVolverASolicitar() throws Exception {
                compradorVerificado();
                guardarUsuario(EMAIL_ADMIN, Usuario.Rol.ADMIN);
                String tokenComprador = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);
                String tokenAdmin = iniciarSesion(EMAIL_ADMIN, PASSWORD);
                Long id = crearSolicitud(tokenComprador);

                mvc.perform(patch(ADMIN + "/{id}/rechazar", id)
                                .header(AUTHORIZATION, tokenAdmin)
                                .contentType(APPLICATION_JSON)
                                .content("{}"))
                        .andExpect(status().isBadRequest());

                mvc.perform(patch(ADMIN + "/{id}/rechazar", id)
                                .header(AUTHORIZATION, tokenAdmin)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo("Información insuficiente.")))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                        .andExpect(jsonPath("$.observacionResolucion")
                                .value("Información insuficiente."));

                mvc.perform(post(SOLICITUDES)
                                .header(AUTHORIZATION, tokenComprador)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo("Solicitud con más información")))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.estado").value("PENDIENTE"));

                assertThat(solicitudesOrganizador.count()).isEqualTo(2);
                mvc.perform(get(SOLICITUDES).header(AUTHORIZATION, tokenComprador))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(2));
                mvc.perform(get(ADMIN).header(AUTHORIZATION, tokenAdmin))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(1));
        }

        @Test
        void unaSolicitudResueltaNoPuedeResolverseOtraVez() throws Exception {
                compradorVerificado();
                guardarUsuario(EMAIL_ADMIN, Usuario.Rol.ADMIN);
                String tokenComprador = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);
                String tokenAdmin = iniciarSesion(EMAIL_ADMIN, PASSWORD);
                Long id = crearSolicitud(tokenComprador);

                mvc.perform(patch(ADMIN + "/{id}/rechazar", id)
                                .header(AUTHORIZATION, tokenAdmin)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo("No procede.")))
                        .andExpect(status().isOk());

                mvc.perform(patch(ADMIN + "/{id}/aprobar", id)
                                .header(AUTHORIZATION, tokenAdmin))
                        .andExpect(status().isConflict());

                mvc.perform(patch(ADMIN + "/{id}/rechazar", id)
                                .header(AUTHORIZATION, tokenAdmin)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo("Segundo rechazo.")))
                        .andExpect(status().isConflict());
        }

        @Test
        void noPermiteSolicitudesSinMotivoNiAdministradoresAjeno() throws Exception {
                compradorVerificado();
                String token = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);

                mvc.perform(post(SOLICITUDES)
                                .header(AUTHORIZATION, token)
                                .contentType(APPLICATION_JSON)
                                .content("{}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errores.motivo").exists());

                mvc.perform(post(SOLICITUDES)
                                .header(AUTHORIZATION, token)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo("   ")))
                        .andExpect(status().isBadRequest());

                mvc.perform(get(ADMIN)).andExpect(status().isUnauthorized());
        }

        @Test
        void dosSolicitudesSimultaneasSoloCreanUnaPendiente() throws Exception {
                compradorVerificado();

                ExecutorService ejecutor = Executors.newFixedThreadPool(2);
                CountDownLatch listos = new CountDownLatch(2);
                CountDownLatch comenzar = new CountDownLatch(1);
                try {
                Callable<String> tarea = () -> {
                        listos.countDown();
                        if (!comenzar.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("No comenzaron ambos hilos.");
                        }
                        try {
                        servicio.solicitar(EMAIL_COMPRADOR, MOTIVO);
                        return "CREADA";
                        } catch (ConflictoNegocioException ex) {
                        return "DUPLICADA";
                        }
                };

                Future<String> primero = ejecutor.submit(tarea);
                Future<String> segundo = ejecutor.submit(tarea);
                assertThat(listos.await(5, TimeUnit.SECONDS)).isTrue();
                comenzar.countDown();

                List<String> resultados = List.of(
                        primero.get(15, TimeUnit.SECONDS),
                        segundo.get(15, TimeUnit.SECONDS));
                assertThat(resultados).containsExactlyInAnyOrder("CREADA", "DUPLICADA");
                assertThat(solicitudesOrganizador.count()).isEqualTo(1);
                } finally {
                comenzar.countDown();
                ejecutor.shutdownNow();
                }
        }

        @Test
        void dosAdministradoresNoPuedenResolverLaMismaSolicitud() throws Exception {
                compradorVerificado();
                guardarUsuario(EMAIL_ADMIN, Usuario.Rol.ADMIN);
                guardarUsuario("otro-admin@example.test", Usuario.Rol.ADMIN);
                String tokenComprador = iniciarSesion(EMAIL_COMPRADOR, PASSWORD);
                Long id = crearSolicitud(tokenComprador);

                ExecutorService ejecutor = Executors.newFixedThreadPool(2);
                CountDownLatch listos = new CountDownLatch(2);
                CountDownLatch comenzar = new CountDownLatch(1);
                try {
                Callable<String> aprobar = () -> {
                        listos.countDown();
                        if (!comenzar.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("No comenzaron ambos hilos.");
                        }
                        try {
                        servicio.aprobar(id, EMAIL_ADMIN);
                        return "RESUELTA";
                        } catch (ConflictoNegocioException ex) {
                        return "YA_RESUELTA";
                        }
                };
                Callable<String> rechazar = () -> {
                        listos.countDown();
                        if (!comenzar.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("No comenzaron ambos hilos.");
                        }
                        try {
                        servicio.rechazar(id, "otro-admin@example.test", "No procede.");
                        return "RESUELTA";
                        } catch (ConflictoNegocioException ex) {
                        return "YA_RESUELTA";
                        }
                };

                Future<String> primero = ejecutor.submit(aprobar);
                Future<String> segundo = ejecutor.submit(rechazar);
                assertThat(listos.await(5, TimeUnit.SECONDS)).isTrue();
                comenzar.countDown();

                List<String> resultados = List.of(
                        primero.get(15, TimeUnit.SECONDS),
                        segundo.get(15, TimeUnit.SECONDS));
                assertThat(resultados).containsExactlyInAnyOrder("RESUELTA", "YA_RESUELTA");
                assertThat(solicitudesOrganizador.findById(id).orElseThrow().getEstado())
                        .isIn(EstadoSolicitud.APROBADA, EstadoSolicitud.RECHAZADA);
                } finally {
                comenzar.countDown();
                ejecutor.shutdownNow();
                }
        }

        private Long crearSolicitud(String tokenComprador) throws Exception {
                byte[] respuesta = mvc.perform(post(SOLICITUDES)
                                .header(AUTHORIZATION, tokenComprador)
                                .contentType(APPLICATION_JSON)
                                .content(datosMotivo(MOTIVO)))
                        .andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsByteArray();
                return json.readTree(respuesta).get("id").longValue();
        }

        private byte[] datosMotivo(String motivo) {
                return json.writeValueAsBytes(Map.of("motivo", motivo));
        }
}
