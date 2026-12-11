package com.tfg.ticketflow.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tfg.ticketflow.dto.usuario.SolicitudOrganizadorCreacionDTO;
import com.tfg.ticketflow.dto.usuario.SolicitudOrganizadorRechazoDTO;
import com.tfg.ticketflow.dto.usuario.SolicitudOrganizadorRespuestaDTO;
import com.tfg.ticketflow.service.SolicitudOrganizadorService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
public class SolicitudOrganizadorController {

    private final SolicitudOrganizadorService solicitudService;

    public SolicitudOrganizadorController(SolicitudOrganizadorService solicitudService) {
        this.solicitudService = solicitudService;
    }

    @PostMapping("/usuarios/solicitudes-organizador")
    public ResponseEntity<SolicitudOrganizadorRespuestaDTO> solicitar(
            @Valid @RequestBody SolicitudOrganizadorCreacionDTO datos,
            Authentication autenticacion) {

        SolicitudOrganizadorRespuestaDTO respuesta = solicitudService.solicitar(
                autenticacion.getName(), datos.getMotivo());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @GetMapping("/usuarios/solicitudes-organizador")
    public ResponseEntity<List<SolicitudOrganizadorRespuestaDTO>> misSolicitudes(
            Authentication autenticacion) {

        return ResponseEntity.ok(solicitudService.obtenerMisSolicitudes(autenticacion.getName()));
    }

    @GetMapping("/admin/solicitudes-organizador")
    public ResponseEntity<List<SolicitudOrganizadorRespuestaDTO>> pendientes(
            @RequestParam(defaultValue = "false") boolean todas, Authentication autenticacion) {

        return ResponseEntity.ok(todas ? solicitudService.obtenerTodas(autenticacion.getName()) : solicitudService.obtenerPendientes(autenticacion.getName()));
    }

    @GetMapping("/admin/solicitudes-organizador/historial/{solicitanteId}")
    public ResponseEntity<List<SolicitudOrganizadorRespuestaDTO>> historialDeSolicitante(
            @PathVariable Long solicitanteId, Authentication autenticacion) {
        return ResponseEntity.ok(solicitudService.obtenerHistorialDeSolicitante(
                solicitanteId, autenticacion.getName()));
    }

    @PatchMapping("/admin/solicitudes-organizador/{id}/aprobar")
    public ResponseEntity<SolicitudOrganizadorRespuestaDTO> aprobar(
            @PathVariable Long id, Authentication autenticacion) {

        return ResponseEntity.ok(solicitudService.aprobar(id, autenticacion.getName()));
    }

    @PatchMapping("/admin/solicitudes-organizador/{id}/rechazar")
    public ResponseEntity<SolicitudOrganizadorRespuestaDTO> rechazar(
            @PathVariable Long id,
            @Valid @RequestBody SolicitudOrganizadorRechazoDTO datos,
            Authentication autenticacion) {

        return ResponseEntity.ok(solicitudService.rechazar(
                id, autenticacion.getName(), datos.getMotivo()));
    }
}
