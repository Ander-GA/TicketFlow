package com.tfg.ticketflow.api;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import com.tfg.ticketflow.entity.*;

class EstadisticasApiTests extends ApiTestSupport {
    private static final String URL="/api/v1/admin/estadisticas";
    private static final Instant FECHA=Instant.parse("2026-03-10T23:30:00Z"); // 11 de marzo en Madrid

    @Test
    void soloAdminAccedeYValidaIntervalos() throws Exception {
        guardarUsuario("admin-stats@test.example",Usuario.Rol.ADMIN);
        guardarUsuario("buyer-stats@test.example",Usuario.Rol.COMPRADOR);
        guardarUsuario("org-stats@test.example",Usuario.Rol.ORGANIZADOR);
        String admin=iniciarSesion("admin-stats@test.example",PASSWORD);
        for(String ruta:new String[]{URL,URL+"/opciones"}) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
            for(String email:new String[]{"buyer-stats@test.example","org-stats@test.example"})
                mvc.perform(get(ruta).header(AUTHORIZATION,iniciarSesion(email,PASSWORD))).andExpect(status().isForbidden());
            mvc.perform(get(ruta).header(AUTHORIZATION,admin)).andExpect(status().isOk());
        }
        mvc.perform(get(URL).header(AUTHORIZATION,admin).param("desde","2026-03-12").param("hasta","2026-03-11"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(URL).header(AUTHORIZATION,admin).param("desde","2024-01-01").param("hasta","2026-01-01"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(URL).header(AUTHORIZATION,admin).param("eventoId","0")).andExpect(status().isBadRequest());
    }

    @Test
    void separaImportesYMovimientosYRespetaFechasYFiltros() throws Exception {
        Usuario adm=guardarUsuario("admin-stats@test.example",Usuario.Rol.ADMIN);
        Usuario org=guardarUsuario("org-stats@test.example",Usuario.Rol.ORGANIZADOR);
        Usuario otro=guardarUsuario("otro-stats@test.example",Usuario.Rol.ORGANIZADOR);
        Usuario comprador=guardarUsuario("buyer-stats@test.example",Usuario.Rol.COMPRADOR);
        Usuario receptor=guardarUsuario("receptor-stats@test.example",Usuario.Rol.COMPRADOR);
        LocalDateTime inicio=LocalDateTime.of(2026,6,1,18,0);
        Evento e=guardarEvento(org,"Festival","Bilbao",Evento.EstadoEvento.PUBLICADO,inicio,inicio.plusHours(2),10);
        Evento cancelado=guardarEvento(otro,"Cancelado","Bilbao",Evento.EstadoEvento.CANCELADO,inicio,inicio.plusHours(2),20);
        Evento vacio=guardarEvento(org,"Sin ventas","Bilbao",Evento.EstadoEvento.PUBLICADO,inicio,inicio.plusHours(2),10);
        var tipo=tiposEntrada.save(new TipoEntrada("General","",new BigDecimal("12.50"),10,e));
        var tipo2=tiposEntrada.save(new TipoEntrada("General","",new BigDecimal("5.00"),20,cancelado));
        Compra c=compra(comprador,e,tipo,2,FECHA,"a".repeat(64));
        Entrada primera=entradas.save(new Entrada(c,c.getReserva(),FECHA));
        Entrada segunda=entradas.save(new Entrada(c,c.getReserva(),FECHA));
        primera.setPropietario(receptor);
        primera.setEstado(Entrada.EstadoEntrada.UTILIZADA);
        entradas.save(primera);
        movimientosEntrada.save(new MovimientoEntrada(primera,MovimientoEntrada.TipoMovimiento.REVENTA,comprador,receptor,FECHA,new BigDecimal("8.50"),null));
        movimientosEntrada.save(new MovimientoEntrada(primera,MovimientoEntrada.TipoMovimiento.VALIDACION,receptor,receptor,FECHA));
        movimientosEntrada.save(new MovimientoEntrada(segunda,MovimientoEntrada.TipoMovimiento.TRANSFERENCIA,comprador,receptor,FECHA));
        Compra fuera=compra(comprador,e,tipo,1,FECHA.minusSeconds(86400),"b".repeat(64));
        entradas.save(new Entrada(fuera,fuera.getReserva(),FECHA.minusSeconds(86400)));
        Compra anulada=compra(comprador,cancelado,tipo2,1,FECHA,"c".repeat(64));
        Entrada anuladaEntrada=new Entrada(anulada,anulada.getReserva(),FECHA);
        anuladaEntrada.setEstado(Entrada.EstadoEntrada.ANULADA);entradas.save(anuladaEntrada);
        String token=iniciarSesion(adm.getEmail(),PASSWORD);
        mvc.perform(get(URL).header(AUTHORIZATION,token).param("desde","2026-03-11").param("hasta","2026-03-11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumen.eventos").value(3))
                .andExpect(jsonPath("$.resumen.compras").value(2))
                .andExpect(jsonPath("$.resumen.entradasVendidas").value(3))
                .andExpect(jsonPath("$.resumen.ingresosSimulados").value(30.0))
                .andExpect(jsonPath("$.resumen.importeMedioCompra").value(15.0))
                .andExpect(jsonPath("$.resumen.reventas").value(1))
                .andExpect(jsonPath("$.resumen.volumenReventa").value(8.5))
                .andExpect(jsonPath("$.resumen.transferencias").value(1))
                .andExpect(jsonPath("$.resumen.validaciones").value(1))
                .andExpect(jsonPath("$.resumen.aforo").value(20))
                .andExpect(jsonPath("$.resumen.ocupadas").value(3))
                .andExpect(jsonPath("$.resumen.ocupacion").value(15.0))
                .andExpect(jsonPath("$.evolucion[0].entradasVendidas").value(3))
                .andExpect(jsonPath("$.usuarios.total").value(5));
        mvc.perform(get(URL).header(AUTHORIZATION,token).param("desde","2026-03-11").param("hasta","2026-03-11")
                .param("organizadorId",org.getId().toString()).param("estado","PUBLICADO").param("eventoId",e.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.eventos.length()").value(1))
                .andExpect(jsonPath("$.resumen.ingresosSimulados").value(25.0))
                .andExpect(jsonPath("$.resumen.ocupacion").value(30.0))
                .andExpect(jsonPath("$.usuarios.total").value(5));
        mvc.perform(get(URL).header(AUTHORIZATION,token).param("desde","2026-03-12").param("hasta","2026-03-12")
                .param("eventoId",vacio.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resumen.compras").value(0))
                .andExpect(jsonPath("$.evolucion[0].ingresosSimulados").value(0))
                .andExpect(jsonPath("$.resumen.ocupacion").value(0));
        mvc.perform(get(URL+"/opciones").header(AUTHORIZATION,token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
    }

    private Compra compra(Usuario u,Evento e,TipoEntrada t,int cantidad,Instant fecha,String clave) {
        Reserva r=new Reserva(u,e,t,cantidad,fecha.minusSeconds(5),fecha.plusSeconds(600),t.getPrecio(),clave);
        r.setEstado(Reserva.EstadoReserva.CONFIRMADA);r=reservas.save(r);
        return compras.save(new Compra(r,fecha));
    }
}
