package com.tfg.ticketflow.api;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Map;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.entity.Evento;
import org.junit.jupiter.api.Test;

class Fase4ValidadoresApiTests extends ApiTestSupport {
    private static final String EQUIPO = "/api/v1/organizador/validadores";
    private static final String MIS_EVENTOS = "/api/v1/validador/eventos";
    private static final String PERFIL = "/api/v1/usuarios/perfil";
    private static final String ORGANIZADOR = "fase4-org@example.test";
    private static final String VALIDADOR = "fase4-val@example.test";

    private Usuario empleado(Usuario organizador, String email) {
        Usuario usuario = new Usuario("Validador", "Pruebas", email,
                passwordEncoder.encode(PASSWORD), Usuario.Rol.VALIDADOR, null);
        usuario.setOrganizadorResponsable(organizador);
        usuario.setEstadoValidador(Usuario.EstadoValidador.ACTIVO);
        return usuarios.save(usuario);
    }

    @Test
    void suspenderYReactivarRevocaElJwtAnteriorDefinitivamente() throws Exception {
        Usuario organizador = guardarUsuario(ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
        Usuario usuario = empleado(organizador, VALIDADOR);
        String admin = iniciarSesion(ORGANIZADOR, PASSWORD);
        String antiguo = iniciarSesion(VALIDADOR, PASSWORD);
        mvc.perform(patch(EQUIPO + "/{id}/suspender", usuario.getId()).header(AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("SUSPENDIDO"));
        mvc.perform(get(PERFIL).header(AUTHORIZATION, antiguo)).andExpect(status().isUnauthorized());
        mvc.perform(patch(EQUIPO + "/{id}/reactivar", usuario.getId()).header(AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACTIVO"));
        mvc.perform(get(PERFIL).header(AUTHORIZATION, antiguo)).andExpect(status().isUnauthorized());
        String nuevo = iniciarSesion(VALIDADOR, PASSWORD);
        mvc.perform(get(PERFIL).header(AUTHORIZATION, nuevo)).andExpect(status().isOk());
        assertThat(usuarios.findById(usuario.getId()).orElseThrow().getVersionSesion()).isEqualTo(1L);
    }

    @Test
    void archivarConservaCuentaYRecuperarRequiereCodigoNuevo() throws Exception {
        Usuario organizador = guardarUsuario(ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
        Usuario usuario = empleado(organizador, VALIDADOR);
        String admin = iniciarSesion(ORGANIZADOR, PASSWORD);
        String antiguo = iniciarSesion(VALIDADOR, PASSWORD);
        mvc.perform(patch(EQUIPO + "/{id}/archivar", usuario.getId()).header(AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ARCHIVADO"));
        mvc.perform(patch(EQUIPO + "/{id}/reactivar", usuario.getId()).header(AUTHORIZATION, admin))
                .andExpect(status().isConflict());
        byte[] respuesta = mvc.perform(post(EQUIPO + "/{id}/recuperar", usuario.getId()).header(AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andReturn().getResponse().getContentAsByteArray();
        String codigo = json.readTree(respuesta).get("codigoActivacion").stringValue();
        mvc.perform(post(LOGIN).contentType(APPLICATION_JSON).content(json.writeValueAsBytes(Map.of(
                "email", VALIDADOR, "password", PASSWORD)))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/validadores/activar").contentType(APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("codigo", codigo, "passwordNueva", PASSWORD))))
                .andExpect(status().isOk());
        mvc.perform(get(PERFIL).header(AUTHORIZATION, antiguo)).andExpect(status().isUnauthorized());
        mvc.perform(get(PERFIL).header(AUTHORIZATION, iniciarSesion(VALIDADOR, PASSWORD))).andExpect(status().isOk());
        assertThat(usuarios.findById(usuario.getId())).isPresent();
    }

    @Test
    void asignacionesSonIdempotentesPrivadasYRestringidasAlEvento() throws Exception {
        Usuario organizador = guardarUsuario(ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
        Usuario otro = guardarUsuario("otro-fase4@example.test", Usuario.Rol.ORGANIZADOR);
        Usuario usuario = empleado(organizador, VALIDADOR);
        Usuario ajeno = empleado(otro, "otro-val@example.test");
        LocalDateTime inicio = LocalDateTime.now().plusDays(4);
        Evento evento = guardarEvento(organizador, "Asignado", "Bilbao", Evento.EstadoEvento.PUBLICADO, inicio, null, 10);
        Evento oculto = guardarEvento(organizador, "No asignado", "Bilbao", Evento.EstadoEvento.PUBLICADO, inicio, null, 10);
        Evento borrador = guardarEvento(organizador, "Borrador", "Bilbao", Evento.EstadoEvento.BORRADOR, inicio, null, 10);
        String admin = iniciarSesion(ORGANIZADOR, PASSWORD);
        String otroToken = iniciarSesion(otro.getEmail(), PASSWORD);
        String token = iniciarSesion(VALIDADOR, PASSWORD);
        String ruta = EVENTOS + "/" + evento.getId() + "/validadores";
        mvc.perform(put(ruta + "/" + ajeno.getId()).header(AUTHORIZATION, admin)).andExpect(status().isNotFound());
        mvc.perform(put(ruta + "/" + usuario.getId()).header(AUTHORIZATION, otroToken)).andExpect(status().isNotFound());
        mvc.perform(put(ruta + "/" + usuario.getId()).header(AUTHORIZATION, token)).andExpect(status().isForbidden());
        for (int i = 0; i < 2; i++) {
            mvc.perform(put(ruta + "/" + usuario.getId()).header(AUTHORIZATION, admin)).andExpect(status().isNoContent());
        }
        mvc.perform(put(EVENTOS + "/" + borrador.getId() + "/validadores/" + usuario.getId())
                .header(AUTHORIZATION, admin)).andExpect(status().isNoContent());
        mvc.perform(get(ruta).header(AUTHORIZATION, admin)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(MIS_EVENTOS).header(AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(evento.getId().intValue()));
        mvc.perform(get(MIS_EVENTOS).header(AUTHORIZATION, admin)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/reservas").header(AUTHORIZATION, token).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/compras").header(AUTHORIZATION, token).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(ruta + "/" + usuario.getId()).header(AUTHORIZATION, admin)).andExpect(status().isNoContent());
        mvc.perform(get(MIS_EVENTOS).header(AUTHORIZATION, token)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }
}
