package com.tfg.ticketflow.dto.estadisticas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import com.tfg.ticketflow.entity.Evento.EstadoEvento;

/** Contrato de lectura: importes simulados, nunca cobros ni datos personales de compradores. */
public record EstadisticasDTO(LocalDate desde, LocalDate hasta, String zonaHoraria,
        Resumen resumen, List<Periodo> evolucion, List<EventoFila> eventos, Usuarios usuarios) {
    public record Resumen(long eventos, long compras, long entradasVendidas, BigDecimal ingresosSimulados,
            BigDecimal importeMedioCompra, long reventas, BigDecimal volumenReventa, long transferencias,
            long validaciones, long aforo, long ocupadas, Double ocupacion) {}
    public record Periodo(LocalDate desde, LocalDate hasta, long compras, long entradasVendidas,
            BigDecimal ingresosSimulados, long usuariosRegistrados) {}
    public record EventoFila(Long id, String titulo, String organizador, EstadoEvento estado,
            LocalDateTime fechaInicio, Integer aforo, long ocupadas, Double ocupacion,
            long compras, long entradasVendidas, BigDecimal ingresosSimulados,
            long reventas, BigDecimal volumenReventa, long transferencias, long validaciones) {}
    public record Usuarios(long total, long nuevos, List<RolCantidad> porRol) {}
    public record RolCantidad(String rol, long cantidad) {}
    public record OpcionEvento(Long id, String titulo, Long organizadorId, String organizador, EstadoEvento estado) {}
}
