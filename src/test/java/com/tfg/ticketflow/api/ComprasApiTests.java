package com.tfg.ticketflow.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.tfg.ticketflow.entity.Evento;
import com.tfg.ticketflow.entity.Entrada.EstadoEntrada;
import com.tfg.ticketflow.entity.MovimientoEntrada.TipoMovimiento;
import com.tfg.ticketflow.entity.Reserva.EstadoReserva;
import com.tfg.ticketflow.entity.TipoEntrada;
import com.tfg.ticketflow.entity.Usuario;

class ComprasApiTests extends ApiTestSupport {

    private static final String COMPRAS = "/api/v1/compras";
    private static final String COMPRADOR = "comprador-compra@example.test";
    private static final String ORGANIZADOR = "organizador-compra@example.test";
    private static final Instant AHORA = Instant.parse("2027-03-01T10:00:00Z");

    @MockitoBean(name = "reservasClock") Clock reloj;

    @BeforeEach
    void prepararReloj() {
        when(reloj.instant()).thenReturn(AHORA);
        when(reloj.getZone()).thenReturn(ZoneId.of("Europe/Madrid"));
    }

    @Test
    void comprarTresPermiteReservarYComprarOtrasTresDelMismoTipo() throws Exception {
        var datos = prepararEvento(7);
        String token = iniciarSesion(COMPRADOR, PASSWORD);

        Long primeraReserva = crearReserva(token, datos.eventoId(), datos.tipoId(), 3,
                "clave-compras-primera-123456");
        var primeraCompra = confirmar(token, primeraReserva);
        assertThat(primeraCompra.get("importeTotal").decimalValue())
                .isEqualByComparingTo("45.00");
        assertThat(primeraCompra.get("entradas").size()).isEqualTo(3);
        assertThat(reservas.findById(primeraReserva).orElseThrow().getEstado())
                .isEqualTo(EstadoReserva.CONFIRMADA);

        // CONFIRMADA no impide crear otra ACTIVA del mismo usuario y tipo.
        Long segundaReserva = crearReserva(token, datos.eventoId(), datos.tipoId(), 3,
                "clave-compras-segunda-123456");
        var segundaCompra = confirmar(token, segundaReserva);
        assertThat(segundaCompra.get("entradas").size()).isEqualTo(3);

        mvc.perform(get("/api/v1/eventos/{eventoId}/tipos-entrada/{tipoId}/disponibilidad",
                        datos.eventoId(), datos.tipoId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plazasDisponibles").value(1));

        assertThat(compras.count()).isEqualTo(2);
        assertThat(entradas.count()).isEqualTo(6);
        assertThat(movimientosEntrada.count()).isEqualTo(6);
        assertThat(movimientosEntrada.findAll())
                .allSatisfy(m -> {
                    assertThat(m.getTipo()).isEqualTo(TipoMovimiento.EMISION);
                    assertThat(m.getPrecioOperacion()).isEqualByComparingTo("15.00");
                    assertThat(m.getValidador()).isNull();
                });

        mvc.perform(get(COMPRAS + "/mis-compras").header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].entradas[0].codigo").value(nullValue()));
        mvc.perform(get("/api/v1/entradas/mis-entradas").header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].codigo").isString());
    }

    @Test
    void dobleConfirmacionDevuelveLaMismaCompraSinDuplicarEntradas() throws Exception {
        var datos = prepararEvento(6);
        String token = iniciarSesion(COMPRADOR, PASSWORD);
        Long reservaId = crearReserva(token, datos.eventoId(), datos.tipoId(), 2,
                "clave-compra-idempotente-123456");

        var primero = confirmar(token, reservaId);
        // Reintento después de caducar el plazo original: devuelve la compra anterior.
        when(reloj.instant()).thenReturn(AHORA.plusSeconds(601));
        var segundo = confirmar(token, reservaId);
        assertThat(segundo.get("id").longValue()).isEqualTo(primero.get("id").longValue());
        assertThat(segundo.get("entradas").get(0).get("codigo").stringValue())
                .isEqualTo(primero.get("entradas").get(0).get("codigo").stringValue());
        assertThat(compras.count()).isEqualTo(1);
        assertThat(entradas.count()).isEqualTo(2);
        assertThat(movimientosEntrada.count()).isEqualTo(2);
    }

    @Test
    void reservaCaducadaExactamenteEnElLimiteNoPuedeComprarse() throws Exception {
        var datos = prepararEvento(6);
        String token = iniciarSesion(COMPRADOR, PASSWORD);
        Long reservaId = crearReserva(token, datos.eventoId(), datos.tipoId(), 2,
                "clave-compra-caducada-123456");

        when(reloj.instant()).thenReturn(AHORA.plusSeconds(600));
        mvc.perform(post(COMPRAS).header(AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content(json.writeValueAsBytes(
                                Map.of("reservaId", reservaId))))
                .andExpect(status().isConflict());

        assertThat(compras.count()).isZero();
        assertThat(entradas.count()).isZero();
        assertThat(movimientosEntrada.count()).isZero();
    }

    @Test
    void noPuedeComprarLaReservaDeOtroUsuario() throws Exception {
        var datos = prepararEvento(6);
        guardarUsuario("otro-comprador@example.test", Usuario.Rol.COMPRADOR);
        String token = iniciarSesion(COMPRADOR, PASSWORD);
        String tokenAjeno = iniciarSesion("otro-comprador@example.test", PASSWORD);
        Long reservaId = crearReserva(token, datos.eventoId(), datos.tipoId(), 2,
                "clave-compra-ajena-123456");

        mvc.perform(post(COMPRAS).header(AUTHORIZATION, tokenAjeno)
                        .contentType(APPLICATION_JSON).content(json.writeValueAsBytes(
                                Map.of("reservaId", reservaId))))
                .andExpect(status().isNotFound());
        assertThat(compras.count()).isZero();
    }

    @Test
    void dosConfirmacionesSimultaneasNoEmitenEntradasDuplicadas() throws Exception {
        var datos = prepararEvento(6);
        String token = iniciarSesion(COMPRADOR, PASSWORD);
        Long reservaId = crearReserva(token, datos.eventoId(), datos.tipoId(), 2,
                "clave-compra-concurrente-123456");

        var ejecutor = Executors.newFixedThreadPool(2);
        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            var tarea = (java.util.concurrent.Callable<Integer>) () -> {
                listos.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("No comenzaron ambos hilos.");
                }
                return mvc.perform(post(COMPRAS).header(AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON).content(json.writeValueAsBytes(
                                Map.of("reservaId", reservaId))))
                        .andReturn().getResponse().getStatus();
            };
            var primero = ejecutor.submit(tarea);
            var segundo = ejecutor.submit(tarea);
            assertThat(listos.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            assertThat(primero.get(15, TimeUnit.SECONDS)).isEqualTo(201);
            assertThat(segundo.get(15, TimeUnit.SECONDS)).isEqualTo(201);
            assertThat(compras.count()).isEqualTo(1);
            assertThat(entradas.count()).isEqualTo(2);
            assertThat(movimientosEntrada.count()).isEqualTo(2);
        } finally {
            inicio.countDown();
            ejecutor.shutdownNow();
        }
    }

    @Test
    void cancelarEventoAnulaEntradasYRegistraMovimientos() throws Exception {
        var datos = prepararEvento(4);
        String token = iniciarSesion(COMPRADOR, PASSWORD);
        Long reservaId = crearReserva(token, datos.eventoId(), datos.tipoId(), 2,
                "clave-cancelacion-entradas-123456");
        confirmar(token, reservaId);
        String organizador = iniciarSesion(ORGANIZADOR, PASSWORD);
        mvc.perform(patch(EVENTOS + "/{id}/cancelar", datos.eventoId())
                        .header(AUTHORIZATION, organizador))
                .andExpect(status().isOk());
        assertThat(entradas.findAll())
                .allSatisfy(e -> assertThat(e.getEstado()).isEqualTo(EstadoEntrada.ANULADA));
        assertThat(movimientosEntrada.findAll().stream()
                .filter(m -> m.getTipo() == TipoMovimiento.ANULACION).count()).isEqualTo(2);
    }

    private DatosEvento prepararEvento(int cupo) {
        Usuario organizador = guardarUsuario(ORGANIZADOR, Usuario.Rol.ORGANIZADOR);
        guardarUsuario(COMPRADOR, Usuario.Rol.COMPRADOR);
        Evento evento = guardarEvento(organizador, "Concierto para compras", "Bilbao",
                Evento.EstadoEvento.PUBLICADO,
                LocalDateTime.of(2027, 3, 14, 20, 0), null, 100);
        TipoEntrada tipo = tiposEntrada.save(new TipoEntrada("General", "Zona general",
                new BigDecimal("15.00"), cupo, evento));
        return new DatosEvento(evento.getId(), tipo.getId());
    }

    private Long crearReserva(String token, Long eventoId, Long tipoId,
            int cantidad, String clave) throws Exception {
        byte[] respuesta = mvc.perform(post("/api/v1/reservas")
                        .header(AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of(
                                "eventoId", eventoId, "tipoEntradaId", tipoId,
                                "cantidad", cantidad, "claveIdempotencia", clave))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(respuesta).get("id").longValue();
    }

    private tools.jackson.databind.JsonNode confirmar(String token, Long reservaId) throws Exception {
        byte[] respuesta = mvc.perform(post(COMPRAS).header(AUTHORIZATION, token)
                        .contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("reservaId", reservaId))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(respuesta);
    }

    private record DatosEvento(Long eventoId, Long tipoId) {
    }
}
