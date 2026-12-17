package com.tfg.ticketflow.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
                .andExpect(jsonPath("$[0].codigo").value(nullValue()));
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
        assertThat(segundo.get("entradas").get(0).get("id").longValue())
                .isEqualTo(primero.get("entradas").get(0).get("id").longValue());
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

    @Test
    void qrSoloParaTitularVigenteAunqueNoTengaEmailVerificado() throws Exception {
        var datos = prepararEvento(6);
        String token = iniciarSesion(COMPRADOR, PASSWORD);
        Long reserva = crearReserva(token, datos.eventoId(), datos.tipoId(), 1, "clave-qr-123456789012345");
        long id = confirmar(token, reserva).get("entradas").get(0).get("id").longValue();
        String url = "/api/v1/entradas/" + id + "/qr";
        var first = mvc.perform(get(url).header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.fechaExpiracion").doesNotExist())
                .andReturn().getResponse().getContentAsByteArray();
        var image = json.readTree(first).get("imagen").stringValue();
        assertThat(image).startsWith("data:image/png;base64,");
        var second = mvc.perform(get(url).header(AUTHORIZATION, token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(json.readTree(second).get("imagen").stringValue()).isEqualTo(image);
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        Usuario nuevoTitular = guardarUsuario("ajeno-qr@example.test", Usuario.Rol.COMPRADOR);
        mvc.perform(get(url).header(AUTHORIZATION, iniciarSesion("ajeno-qr@example.test", PASSWORD)))
                .andExpect(status().isNotFound());
        var entrada = entradas.findById(id).orElseThrow();
        String codigoAnterior = entrada.getCodigo();
        entrada.setPropietario(entrada.getPropietario());
        assertThat(entrada.getCodigo()).isEqualTo(codigoAnterior);
        entrada.setPropietario(nuevoTitular);
        entradas.save(entrada);
        assertThat(entradas.findByCodigo(codigoAnterior)).isEmpty();
        mvc.perform(get(url).header(AUTHORIZATION, token)).andExpect(status().isNotFound());
        String tokenNuevo = iniciarSesion("ajeno-qr@example.test", PASSWORD);
        var nuevoQr = mvc.perform(get(url).header(AUTHORIZATION, tokenNuevo))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(json.readTree(nuevoQr).get("imagen").stringValue()).isNotEqualTo(image);
        entrada.setEstado(EstadoEntrada.UTILIZADA);
        entradas.save(entrada);
        mvc.perform(get(url).header(AUTHORIZATION, tokenNuevo)).andExpect(status().isConflict());
    }

    @Test
    void reventaAgrupadaFifoYReintentoNoDuplica() throws Exception {
        var datos=prepararEvento(10);
        Usuario vendedor=usuarios.findByEmail(COMPRADOR).orElseThrow();
        vendedor.setEmailVerificado(true);usuarios.save(vendedor);
        Usuario comprador=guardarUsuario("reventa-comprador@example.test",Usuario.Rol.COMPRADOR);
        assertThat(comprador.getEmailVerificado()).isFalse();
        String tv=iniciarSesion(COMPRADOR,PASSWORD),tc=iniciarSesion(comprador.getEmail(),PASSWORD);
        var compra=confirmar(tv,crearReserva(tv,datos.eventoId(),datos.tipoId(),3,"clave-reventa-pruebas-123456"));
        long primera=compra.get("entradas").get(0).get("id").longValue();
        long segunda=compra.get("entradas").get(1).get("id").longValue();
        long tercera=compra.get("entradas").get(2).get("id").longValue();
        for(long id : new long[]{tercera,primera,segunda}) mvc.perform(post("/api/v1/entradas/"+id+"/reventa").header(AUTHORIZATION,tv).contentType(APPLICATION_JSON).content("{\"precio\":10}")).andExpect(status().isOk());
        var evento=eventos.findById(datos.eventoId()).orElseThrow();
        tiposEntrada.save(new TipoEntrada("VIP","Sin reventa",new BigDecimal("30.00"),1,evento));
        mvc.perform(get("/api/v1/eventos/"+datos.eventoId()+"/reventas/tipos"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[1].nombre").value("VIP"));
        mvc.perform(get("/api/v1/entradas/mis-entradas").header(AUTHORIZATION,tv))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].precioOriginal").value(15))
                .andExpect(jsonPath("$[0].precioMaximoReventa").value(15));
        String mercado="/api/v1/eventos/"+datos.eventoId()+"/reventas";
        mvc.perform(get(mercado)).andExpect(status().isOk()).andExpect(jsonPath("$[0].cantidad").value(3));
        mvc.perform(get("/api/v1/entradas/"+tercera+"/qr").header(AUTHORIZATION,tv)).andExpect(status().isOk());
        var cuerpo=json.writeValueAsBytes(Map.of("tipoEntradaId",datos.tipoId(),"precio",10,"cantidad",2,"clave",java.util.UUID.randomUUID().toString()));
        for(int i=0;i<2;i++)mvc.perform(post(mercado+"/comprar").header(AUTHORIZATION,tc).contentType(APPLICATION_JSON).content(cuerpo)).andExpect(status().isOk()).andExpect(jsonPath("$[0]").value((int)tercera)).andExpect(jsonPath("$[1]").value((int)primera));
        assertThat(entradas.findByPropietarioIdOrderByIdDesc(comprador.getId())).hasSize(2);
        mvc.perform(post("/api/v1/entradas/"+tercera+"/reventa").header(AUTHORIZATION,tc).contentType(APPLICATION_JSON).content("{\"precio\":10}")).andExpect(status().isConflict());
        mvc.perform(get(mercado)).andExpect(jsonPath("$[0].cantidad").value(1));
    }

    @Test
    void transferenciaAUsuarioSinVerificarNotificaYRenuevaQr() throws Exception {
        var datos=prepararEvento(5);
        var origen=usuarios.findByEmail(COMPRADOR).orElseThrow();origen.setEmailVerificado(true);usuarios.save(origen);
        var destino=guardarUsuario("destino-transferencia@example.test",Usuario.Rol.COMPRADOR);
        String a=iniciarSesion(COMPRADOR,PASSWORD),b=iniciarSesion(destino.getEmail(),PASSWORD);
        long id=confirmar(a,crearReserva(a,datos.eventoId(),datos.tipoId(),1,"clave-transferencia-123456")).get("entradas").get(0).get("id").longValue();
        String anterior=entradas.findById(id).orElseThrow().getCodigo();
        mvc.perform(post("/api/v1/entradas/"+id+"/transferir").header(AUTHORIZATION,a).contentType(APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("email",destino.getEmail())))).andExpect(status().isOk());
        assertThat(entradas.findByCodigo(anterior)).isEmpty();
        mvc.perform(get("/api/v1/entradas/notificaciones").header(AUTHORIZATION,b)).andExpect(status().isOk()).andExpect(jsonPath("$[0].entradaId").value((int)id));
        mvc.perform(post("/api/v1/entradas/"+id+"/reventa").header(AUTHORIZATION,b).contentType(APPLICATION_JSON).content("{\"precio\":10}")).andExpect(status().isConflict());
    }

    @Test
    void dosCompradoresConcurrentesSoloUnoObtieneLaEntrada() throws Exception {
        var datos=prepararEvento(5);
        var vendedor=usuarios.findByEmail(COMPRADOR).orElseThrow();vendedor.setEmailVerificado(true);usuarios.save(vendedor);
        var uno=guardarUsuario("reventa-uno@example.test",Usuario.Rol.COMPRADOR);uno.setEmailVerificado(true);usuarios.save(uno);
        var dos=guardarUsuario("reventa-dos@example.test",Usuario.Rol.COMPRADOR);dos.setEmailVerificado(true);usuarios.save(dos);
        String tv=iniciarSesion(COMPRADOR,PASSWORD),t1=iniciarSesion(uno.getEmail(),PASSWORD),t2=iniciarSesion(dos.getEmail(),PASSWORD);
        long id=confirmar(tv,crearReserva(tv,datos.eventoId(),datos.tipoId(),1,"clave-concurrencia-reventa-123456")).get("entradas").get(0).get("id").longValue();
        mvc.perform(post("/api/v1/entradas/"+id+"/reventa").header(AUTHORIZATION,tv).contentType(APPLICATION_JSON).content("{\"precio\":10}")).andExpect(status().isOk());
        String url="/api/v1/eventos/"+datos.eventoId()+"/reventas/comprar";
        var inicio=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)){
            java.util.concurrent.Callable<Integer> comprarUno=()->{inicio.await();return mvc.perform(post(url).header(AUTHORIZATION,t1).contentType(APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("tipoEntradaId",datos.tipoId(),"precio",10,"cantidad",1,"clave",java.util.UUID.randomUUID().toString())))).andReturn().getResponse().getStatus();};
            java.util.concurrent.Callable<Integer> comprarDos=()->{inicio.await();return mvc.perform(post(url).header(AUTHORIZATION,t2).contentType(APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("tipoEntradaId",datos.tipoId(),"precio",10,"cantidad",1,"clave",java.util.UUID.randomUUID().toString())))).andReturn().getResponse().getStatus();};
            var a=executor.submit(comprarUno);var b=executor.submit(comprarDos);inicio.countDown();
            assertThat(java.util.List.of(a.get(10,TimeUnit.SECONDS),b.get(10,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
        }
        assertThat(entradas.count()).isEqualTo(1);
        assertThat(movimientosEntrada.findAll().stream().filter(m->m.getTipo()==TipoMovimiento.REVENTA).count()).isEqualTo(1);
    }

    private Usuario validadorAsignado(Long eventoId, String email) {
        Usuario organizador = usuarios.findByEmail(ORGANIZADOR).orElseThrow();
        Usuario v = new Usuario("Validador", "Pruebas", email, passwordEncoder.encode(PASSWORD), Usuario.Rol.VALIDADOR, null);
        v.setOrganizadorResponsable(organizador);
        v.setEstadoValidador(Usuario.EstadoValidador.ACTIVO);
        v = usuarios.save(v);
        asignacionesValidadores.save(new com.tfg.ticketflow.entity.AsignacionValidador(eventos.findById(eventoId).orElseThrow(), v));
        return v;
    }

    private org.springframework.test.web.servlet.ResultActions validar(Long eventoId, String token, String codigo) throws Exception {
        return mvc.perform(post("/api/v1/validador/eventos/" + eventoId + "/validar")
                .header(AUTHORIZATION, token).contentType(APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("codigo", codigo))));
    }

    @Test
    void validacionAntesDelInicioRetiraReventaYRegistraUnaSolaVez() throws Exception {
        var datos = prepararEvento(5);
        var comprador = usuarios.findByEmail(COMPRADOR).orElseThrow();
        comprador.setEmailVerificado(true); usuarios.save(comprador);
        var v = validadorAsignado(datos.eventoId(), "val-qr@example.test");
        String tc = iniciarSesion(COMPRADOR, PASSWORD), tv = iniciarSesion(v.getEmail(), PASSWORD);
        long id = confirmar(tc, crearReserva(tc, datos.eventoId(), datos.tipoId(), 1, "clave-validacion-123456"))
                .get("entradas").get(0).get("id").longValue();
        String codigo = "TF2:" + entradas.findById(id).orElseThrow().getCodigo();
        mvc.perform(post("/api/v1/entradas/" + id + "/reventa").header(AUTHORIZATION, tc)
                .contentType(APPLICATION_JSON).content("{\"precio\":10}")).andExpect(status().isOk());
        validar(datos.eventoId(), tc, codigo).andExpect(status().isForbidden());
        validar(datos.eventoId(), tv, "https://example.test/").andExpect(status().isBadRequest());
        int lado = com.tfg.ticketflow.service.LectorQrService.LADO;
        var matrix = new com.google.zxing.qrcode.QRCodeWriter().encode(codigo,
                com.google.zxing.BarcodeFormat.QR_CODE, lado, lado);
        byte[] pixeles = new byte[lado * lado];
        for (int y=0; y<lado; y++) for (int x=0; x<lado; x++)
            pixeles[y*lado+x] = (byte)(matrix.get(x,y) ? 0 : 255);
        mvc.perform(post("/api/v1/validador/eventos/" + datos.eventoId() + "/escanear")
                .header(AUTHORIZATION, tv).contentType("application/octet-stream").content(pixeles))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tipoEntrada").value("General"))
                .andExpect(jsonPath("$.nombreTitular").value("Usuario De pruebas"));
        validar(datos.eventoId(), tv, codigo).andExpect(status().isConflict());
        assertThat(entradas.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoEntrada.UTILIZADA);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM publicaciones_reventa WHERE estado='ACTIVA'", Integer.class)).isZero();
        assertThat(movimientosEntrada.findAll().stream().filter(m -> m.getTipo() == TipoMovimiento.VALIDACION).count()).isEqualTo(1);
        mvc.perform(get("/api/v1/entradas/" + id + "/qr").header(AUTHORIZATION, tc)).andExpect(status().isConflict());
    }

    @Test
    void escaneoRechazaCapturasInvalidasYQrAjenosSinConsumirLaEntrada() throws Exception {
        var datos = prepararEvento(5);
        var validador = validadorAsignado(datos.eventoId(), "val-escaneo-seguro@example.test");
        String tc = iniciarSesion(COMPRADOR, PASSWORD);
        String tv = iniciarSesion(validador.getEmail(), PASSWORD);
        long id = confirmar(tc, crearReserva(tc, datos.eventoId(), datos.tipoId(), 1,
                "clave-captura-invalida-123456")).get("entradas").get(0).get("id").longValue();
        String url = "/api/v1/validador/eventos/" + datos.eventoId() + "/escanear";
        int lado = com.tfg.ticketflow.service.LectorQrService.LADO;
        int bytes = lado * lado;

        var matrix = new com.google.zxing.qrcode.QRCodeWriter().encode("https://example.test/",
                com.google.zxing.BarcodeFormat.QR_CODE, lado, lado);
        byte[] qrAjeno = new byte[bytes];
        for (int y = 0; y < lado; y++) {
            for (int x = 0; x < lado; x++) {
                qrAjeno[y * lado + x] = (byte) (matrix.get(x, y) ? 0 : 255);
            }
        }
        for (byte[] captura : new byte[][] {new byte[1], new byte[bytes + 1], new byte[bytes], qrAjeno}) {
            mvc.perform(post(url).header(AUTHORIZATION, tv)
                    .contentType("application/octet-stream").content(captura))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(url).contentType("application/octet-stream").content(qrAjeno))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(url).header(AUTHORIZATION, tc)
                .contentType("application/octet-stream").content(qrAjeno))
                .andExpect(status().isForbidden());

        assertThat(entradas.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoEntrada.VIGENTE);
        assertThat(movimientosEntrada.findAll())
                .noneMatch(m -> m.getTipo() == TipoMovimiento.VALIDACION);
    }

    @Test
    void laImagenQrEntregadaAlCompradorSePuedeEscanearYNoReutilizar() throws Exception {
        var datos = prepararEvento(5);
        var validador = validadorAsignado(datos.eventoId(), "val-qr-integracion@example.test");
        String tc = iniciarSesion(COMPRADOR, PASSWORD);
        String tv = iniciarSesion(validador.getEmail(), PASSWORD);
        long id = confirmar(tc, crearReserva(tc, datos.eventoId(), datos.tipoId(), 1,
                "clave-qr-imagen-real-123456")).get("entradas").get(0).get("id").longValue();
        byte[] respuesta = mvc.perform(get("/api/v1/entradas/" + id + "/qr").header(AUTHORIZATION, tc))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String dataUrl = json.readTree(respuesta).get("imagen").stringValue();
        assertThat(dataUrl).startsWith("data:image/png;base64,");
        byte[] png = java.util.Base64.getDecoder().decode(dataUrl.substring(dataUrl.indexOf(',') + 1));
        var imagen = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
        assertThat(imagen).isNotNull();

        int lado = com.tfg.ticketflow.service.LectorQrService.LADO;
        byte[] captura = new byte[lado * lado];
        // Redimensionado por vecino más próximo de la imagen realmente entregada.
        for (int y = 0; y < lado; y++) {
            for (int x = 0; x < lado; x++) {
                int rgb = imagen.getRGB(x * imagen.getWidth() / lado, y * imagen.getHeight() / lado);
                captura[y * lado + x] = (byte) ((rgb & 0xff) < 128 ? 0 : 255);
            }
        }
        String url = "/api/v1/validador/eventos/" + datos.eventoId() + "/escanear";
        mvc.perform(post(url).header(AUTHORIZATION, tv)
                .contentType("application/octet-stream").content(captura))
                .andExpect(status().isOk()).andExpect(jsonPath("$.entradaId").value((int) id))
                .andExpect(jsonPath("$.tipoEntrada").value("General"));
        mvc.perform(post(url).header(AUTHORIZATION, tv)
                .contentType("application/octet-stream").content(captura))
                .andExpect(status().isConflict());

        assertThat(entradas.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoEntrada.UTILIZADA);
        assertThat(movimientosEntrada.findAll().stream()
                .filter(m -> m.getTipo() == TipoMovimiento.VALIDACION).count()).isEqualTo(1);
    }

    @Test
    void noValidaQrAnteriorNiEventosNoAsignados() throws Exception {
        var datos = prepararEvento(5);
        var comprador = usuarios.findByEmail(COMPRADOR).orElseThrow();
        comprador.setEmailVerificado(true); usuarios.save(comprador);
        var receptor = guardarUsuario("receptor-validacion@example.test", Usuario.Rol.COMPRADOR);
        receptor.setNombre("Nuevo titular"); usuarios.save(receptor);
        var v = validadorAsignado(datos.eventoId(), "val-transfer@example.test");
        String tc = iniciarSesion(COMPRADOR, PASSWORD), tv = iniciarSesion(v.getEmail(), PASSWORD);
        long id = confirmar(tc, crearReserva(tc, datos.eventoId(), datos.tipoId(), 1, "clave-validacion-transfer-123456"))
                .get("entradas").get(0).get("id").longValue();
        String antiguo = "TF2:" + entradas.findById(id).orElseThrow().getCodigo();
        var e = guardarEvento(usuarios.findByEmail(ORGANIZADOR).orElseThrow(), "Sin asignar", "Bilbao",
                Evento.EstadoEvento.PUBLICADO, LocalDateTime.of(2027,3,14,20,0), null, 50);
        validar(e.getId(), tv, antiguo).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/entradas/" + id + "/transferir").header(AUTHORIZATION, tc)
                .contentType(APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("email", receptor.getEmail()))))
                .andExpect(status().isOk());
        validar(datos.eventoId(), tv, antiguo).andExpect(status().isNotFound());
        String nuevo = "TF2:" + entradas.findById(id).orElseThrow().getCodigo();
        validar(datos.eventoId(), tv, nuevo).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreTitular").value("Nuevo titular De pruebas"));
    }

    @Test
    void dosValidadoresConcurrentesSoloUnoPermiteAcceso() throws Exception {
        var datos = prepararEvento(5);
        var v1 = validadorAsignado(datos.eventoId(), "val-uno@example.test");
        var v2 = validadorAsignado(datos.eventoId(), "val-dos@example.test");
        String tc = iniciarSesion(COMPRADOR, PASSWORD), t1 = iniciarSesion(v1.getEmail(), PASSWORD), t2 = iniciarSesion(v2.getEmail(), PASSWORD);
        long id = confirmar(tc, crearReserva(tc, datos.eventoId(), datos.tipoId(), 1, "clave-validacion-concurrente-123456"))
                .get("entradas").get(0).get("id").longValue();
        String codigo = "TF2:" + entradas.findById(id).orElseThrow().getCodigo();
        var inicio = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { inicio.await(); return validar(datos.eventoId(), t1, codigo).andReturn().getResponse().getStatus(); });
            var b = executor.submit(() -> { inicio.await(); return validar(datos.eventoId(), t2, codigo).andReturn().getResponse().getStatus(); });
            inicio.countDown();
            assertThat(java.util.List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
        }
        assertThat(movimientosEntrada.findAll().stream().filter(m -> m.getTipo() == TipoMovimiento.VALIDACION).count()).isEqualTo(1);
    }

    @Test
    void reventaYValidacionConcurrentesNoPuedenGanarAmbas() throws Exception {
        var datos = prepararEvento(5);
        var vendedor = usuarios.findByEmail(COMPRADOR).orElseThrow();
        vendedor.setEmailVerificado(true); usuarios.save(vendedor);
        var comprador = guardarUsuario("compra-carrera@example.test", Usuario.Rol.COMPRADOR);
        var v = validadorAsignado(datos.eventoId(), "val-carrera@example.test");
        String tv = iniciarSesion(COMPRADOR, PASSWORD), tc = iniciarSesion(comprador.getEmail(), PASSWORD),
                tval = iniciarSesion(v.getEmail(), PASSWORD);
        long id = confirmar(tv, crearReserva(tv, datos.eventoId(), datos.tipoId(), 1, "clave-carrera-validacion-123456"))
                .get("entradas").get(0).get("id").longValue();
        String codigo = "TF2:" + entradas.findById(id).orElseThrow().getCodigo();
        mvc.perform(post("/api/v1/entradas/" + id + "/reventa").header(AUTHORIZATION, tv)
                .contentType(APPLICATION_JSON).content("{\"precio\":10}")).andExpect(status().isOk());
        var inicio = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { inicio.await(); return validar(datos.eventoId(), tval, codigo).andReturn().getResponse().getStatus(); });
            var b = executor.submit(() -> { inicio.await(); return mvc.perform(post("/api/v1/eventos/" + datos.eventoId() + "/reventas/comprar")
                    .header(AUTHORIZATION, tc).contentType(APPLICATION_JSON).content(json.writeValueAsBytes(Map.of(
                            "tipoEntradaId", datos.tipoId(), "precio", 10, "cantidad", 1, "clave", java.util.UUID.randomUUID().toString()))))
                    .andReturn().getResponse().getStatus(); });
            inicio.countDown();
            int validacion = a.get(10, TimeUnit.SECONDS), compra = b.get(10, TimeUnit.SECONDS);
            assertThat((validacion == 200 && compra == 409) || (validacion == 404 && compra == 200)).isTrue();
        }
        assertThat(movimientosEntrada.findAll().stream()
                .filter(m -> m.getTipo() == TipoMovimiento.VALIDACION || m.getTipo() == TipoMovimiento.REVENTA).count()).isEqualTo(1);
    }

    @Test
    void reventaRespetaPoliticasDePrecioYNoCambiaElQrAlPublicar() throws Exception {
        var datos = prepararEvento(5);
        String tv = vendedorVerificado();
        long id = comprarEntradaParaReventa(datos, tv);
        String codigo = entradas.findById(id).orElseThrow().getCodigo();
        String url = "/api/v1/entradas/" + id + "/reventa";

        precioReventa(post(url), tv, "15.01").andExpect(status().isConflict());
        var evento = eventos.findById(datos.eventoId()).orElseThrow();
        evento.setPoliticaPrecioReventa(Evento.PoliticaPrecioReventa.PORCENTAJE_MAXIMO);
        evento.setPorcentajeMaximoReventa(new BigDecimal("10.00"));
        eventos.save(evento);
        precioReventa(post(url), tv, "16.51").andExpect(status().isConflict());
        precioReventa(post(url), tv, "16.50").andExpect(status().isOk());
        precioReventa(put(url), tv, "16.51").andExpect(status().isConflict());

        evento.setPoliticaPrecioReventa(Evento.PoliticaPrecioReventa.SIN_LIMITE);
        eventos.save(evento);
        precioReventa(put(url), tv, "35.00").andExpect(status().isOk());
        assertThat(entradas.findById(id).orElseThrow().getCodigo()).isEqualTo(codigo);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM publicaciones_reventa WHERE estado='ACTIVA'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void editarPrecioConservaHistorialYRetirarEliminaSoloLaOfertaActiva() throws Exception {
        var datos = prepararEvento(5);
        String tv = vendedorVerificado();
        long id = comprarEntradaParaReventa(datos, tv);
        String url = "/api/v1/entradas/" + id + "/reventa";
        long primera = json.readTree(precioReventa(post(url), tv, "10.00").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("id").longValue();
        precioReventa(post(url), tv, "10.00").andExpect(status().isConflict());
        precioReventa(put(url), tv, "10.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) primera));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM publicaciones_reventa", Integer.class)).isEqualTo(1);

        when(reloj.instant()).thenReturn(AHORA.plusSeconds(5));
        long segunda = json.readTree(precioReventa(put(url), tv, "11.00").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("id").longValue();
        assertThat(segunda).isNotEqualTo(primera);
        assertThat(jdbc.queryForObject("SELECT estado FROM publicaciones_reventa WHERE id=?", String.class, primera))
                .isEqualTo("RETIRADA");
        mvc.perform(get("/api/v1/reventas/mias").header(AUTHORIZATION, tv))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value((int) segunda));

        mvc.perform(delete(url).header(AUTHORIZATION, tv)).andExpect(status().isOk());
        mvc.perform(delete(url).header(AUTHORIZATION, tv)).andExpect(status().isConflict());
        precioReventa(put(url), tv, "12.00").andExpect(status().isConflict());
        mvc.perform(get("/api/v1/reventas/mias").header(AUTHORIZATION, tv))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM publicaciones_reventa WHERE estado='RETIRADA'", Integer.class))
                .isEqualTo(2);
        assertThat(entradas.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoEntrada.VIGENTE);
    }

    @Test
    void noPermiteComprarOfertaPropiaNiGestionarlaDesdeOtraCuenta() throws Exception {
        var datos = prepararEvento(5);
        String tv = vendedorVerificado();
        var otro = guardarUsuario("ajeno-mercado@example.test", Usuario.Rol.COMPRADOR);
        otro.setEmailVerificado(true);
        usuarios.save(otro);
        String to = iniciarSesion(otro.getEmail(), PASSWORD);
        long id = comprarEntradaParaReventa(datos, tv);
        String url = "/api/v1/entradas/" + id + "/reventa";
        precioReventa(post(url), to, "10.00").andExpect(status().isNotFound());
        precioReventa(post(url), tv, "10.00").andExpect(status().isOk());
        precioReventa(put(url), to, "9.00").andExpect(status().isNotFound());
        mvc.perform(delete(url).header(AUTHORIZATION, to)).andExpect(status().isNotFound());

        String mercado = "/api/v1/eventos/" + datos.eventoId() + "/reventas";
        mvc.perform(get(mercado).header(AUTHORIZATION, tv)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(mercado).header(AUTHORIZATION, to)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cantidad").value(1));
        comprarReventa(datos, tv, 1, "10.00", java.util.UUID.randomUUID().toString())
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM publicaciones_reventa WHERE estado='ACTIVA'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void compraLoteInsuficienteNoVendeParcialmenteYClaveNoPuedeCambiarParametros() throws Exception {
        var datos = prepararEvento(5);
        String tv = vendedorVerificado();
        var otro = guardarUsuario("comprador-lote@example.test", Usuario.Rol.COMPRADOR);
        String tc = iniciarSesion(otro.getEmail(), PASSWORD);
        long id = comprarEntradaParaReventa(datos, tv);
        String url = "/api/v1/entradas/" + id + "/reventa";
        precioReventa(post(url), tv, "10.00").andExpect(status().isOk());
        String clave = java.util.UUID.randomUUID().toString();
        comprarReventa(datos, tc, 2, "10.00", clave).andExpect(status().isConflict());
        assertThat(entradas.findByPropietarioIdOrderByIdDesc(otro.getId())).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM publicaciones_reventa WHERE estado='ACTIVA'", Integer.class))
                .isEqualTo(1);
        comprarReventa(datos, tc, 1, "10.00", clave).andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value((int) id));
        comprarReventa(datos, tc, 2, "10.00", clave).andExpect(status().isConflict());
        comprarReventa(datos, tc, 1, "9.00", clave).andExpect(status().isConflict());
        assertThat(entradas.findByPropietarioIdOrderByIdDesc(otro.getId())).hasSize(1);
        assertThat(movimientosEntrada.findAll().stream()
                .filter(m -> m.getTipo() == TipoMovimiento.REVENTA).count()).isEqualTo(1);
    }

    @Test
    void elPlazoDeReventaEsExactoYPermiteRetirarDespuesDelCierre() throws Exception {
        var datos = prepararEvento(5);
        String tv = vendedorVerificado();
        var otro = guardarUsuario("comprador-plazo@example.test", Usuario.Rol.COMPRADOR);
        String tc = iniciarSesion(otro.getEmail(), PASSWORD);
        long id = comprarEntradaParaReventa(datos, tv);
        var evento = eventos.findById(datos.eventoId()).orElseThrow();
        Instant limite = AHORA.plusSeconds(60);
        evento.setFechaLimiteReventa(LocalDateTime.ofInstant(limite, ZoneId.of("Europe/Madrid")));
        eventos.save(evento);
        String url = "/api/v1/entradas/" + id + "/reventa";
        when(reloj.instant()).thenReturn(limite.minusSeconds(1));
        precioReventa(post(url), tv, "10.00").andExpect(status().isOk());
        when(reloj.instant()).thenReturn(limite);
        precioReventa(put(url), tv, "9.00").andExpect(status().isConflict());
        comprarReventa(datos, tc, 1, "10.00", java.util.UUID.randomUUID().toString())
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/eventos/" + datos.eventoId() + "/reventas"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete(url).header(AUTHORIZATION, tv)).andExpect(status().isOk());
        precioReventa(post(url), tv, "10.00").andExpect(status().isConflict());
    }

    @Test
    void transferenciaProtegeTitularidadHistorialYLecturaDeNotificaciones() throws Exception {
        var datos = prepararEvento(5);
        String tv = vendedorVerificado();
        var destino = guardarUsuario("receptor-historial@example.test", Usuario.Rol.COMPRADOR);
        String td = iniciarSesion(destino.getEmail(), PASSWORD);
        long id = comprarEntradaParaReventa(datos, tv);
        String url = "/api/v1/entradas/" + id;
        var cuerpo = json.writeValueAsBytes(Map.of("email", destino.getEmail()));
        mvc.perform(post(url + "/transferir").header(AUTHORIZATION, tv).contentType(APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("email", COMPRADOR)))).andExpect(status().isConflict());
        precioReventa(post(url + "/reventa"), tv, "10.00").andExpect(status().isOk());
        mvc.perform(post(url + "/transferir").header(AUTHORIZATION, tv).contentType(APPLICATION_JSON)
                .content(cuerpo)).andExpect(status().isConflict());
        mvc.perform(delete(url + "/reventa").header(AUTHORIZATION, tv)).andExpect(status().isOk());
        mvc.perform(post(url + "/transferir").header(AUTHORIZATION, tv).contentType(APPLICATION_JSON)
                .content(cuerpo)).andExpect(status().isOk());
        mvc.perform(get(url + "/historial").header(AUTHORIZATION, tv)).andExpect(status().isNotFound());
        mvc.perform(get(url + "/historial").header(AUTHORIZATION, td)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("EMISION"))
                .andExpect(jsonPath("$[1].tipo").value("TRANSFERENCIA"));
        byte[] avisos = mvc.perform(get("/api/v1/entradas/notificaciones").header(AUTHORIZATION, td))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andReturn().getResponse().getContentAsByteArray();
        long aviso = json.readTree(avisos).get(0).get("id").longValue();
        String lectura = "/api/v1/entradas/notificaciones/" + aviso + "/leer";
        mvc.perform(post(lectura).header(AUTHORIZATION, tv)).andExpect(status().isConflict());
        mvc.perform(post(lectura).header(AUTHORIZATION, td)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/entradas/notificaciones").header(AUTHORIZATION, td))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(url + "/historial").header(AUTHORIZATION, td)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    private String vendedorVerificado() throws Exception {
        var vendedor = usuarios.findByEmail(COMPRADOR).orElseThrow();
        vendedor.setEmailVerificado(true);
        usuarios.save(vendedor);
        return iniciarSesion(COMPRADOR, PASSWORD);
    }

    private long comprarEntradaParaReventa(DatosEvento datos, String token) throws Exception {
        return confirmar(token, crearReserva(token, datos.eventoId(), datos.tipoId(), 1,
                "clave-cobertura-reventa-123456")).get("entradas").get(0).get("id").longValue();
    }

    private org.springframework.test.web.servlet.ResultActions precioReventa(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion,
            String token, String precio) throws Exception {
        return mvc.perform(peticion.header(AUTHORIZATION, token).contentType(APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("precio", new BigDecimal(precio)))));
    }

    private org.springframework.test.web.servlet.ResultActions comprarReventa(
            DatosEvento datos, String token, int cantidad, String precio, String clave) throws Exception {
        return mvc.perform(post("/api/v1/eventos/" + datos.eventoId() + "/reventas/comprar")
                .header(AUTHORIZATION, token).contentType(APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("tipoEntradaId", datos.tipoId(), "cantidad", cantidad,
                        "precio", new BigDecimal(precio), "clave", clave))));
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
