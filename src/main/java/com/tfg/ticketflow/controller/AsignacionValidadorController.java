package com.tfg.ticketflow.controller;

import com.tfg.ticketflow.dto.evento.EventoRespuestaDTO;
import com.tfg.ticketflow.dto.usuario.ValidadorRespuestaDTO;
import com.tfg.ticketflow.service.AsignacionValidadorService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
public class AsignacionValidadorController {
    private final AsignacionValidadorService servicio;
    public AsignacionValidadorController(AsignacionValidadorService servicio) { this.servicio = servicio; }

    @GetMapping("/eventos/{eventoId}/validadores")
    public List<ValidadorRespuestaDTO> listar(@PathVariable Long eventoId, Authentication auth) {
        return servicio.listar(eventoId, auth.getName());
    }
    @PutMapping("/eventos/{eventoId}/validadores/{validadorId}")
    public ResponseEntity<Void> asignar(@PathVariable Long eventoId, @PathVariable Long validadorId, Authentication auth) {
        servicio.cambiar(eventoId, validadorId, auth.getName(), true);
        return ResponseEntity.noContent().build();
    }
    @DeleteMapping("/eventos/{eventoId}/validadores/{validadorId}")
    public ResponseEntity<Void> quitar(@PathVariable Long eventoId, @PathVariable Long validadorId, Authentication auth) {
        servicio.cambiar(eventoId, validadorId, auth.getName(), false);
        return ResponseEntity.noContent().build();
    }
    @GetMapping("/validador/eventos")
    public List<EventoRespuestaDTO> misEventos(Authentication auth) {
        return servicio.misEventos(auth.getName());
    }
}
