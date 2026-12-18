package com.tfg.ticketflow.controller;

import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import com.tfg.ticketflow.dto.estadisticas.EstadisticasDTO;
import com.tfg.ticketflow.entity.Evento.EstadoEvento;
import com.tfg.ticketflow.service.EstadisticasService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
@RequestMapping("/api/v1/admin/estadisticas")
@SecurityRequirement(name="bearerAuth")
public class EstadisticasController {
    private final EstadisticasService service;
    public EstadisticasController(EstadisticasService service) { this.service=service; }

    @GetMapping
    public EstadisticasDTO consultar(
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required=false) Long eventoId, @RequestParam(required=false) Long organizadorId,
            @RequestParam(required=false) EstadoEvento estado) {
        return service.consultar(desde,hasta,eventoId,organizadorId,estado);
    }

    @GetMapping("/opciones")
    public List<EstadisticasDTO.OpcionEvento> opciones() {return service.opciones();}
}
