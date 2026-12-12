package com.tfg.ticketflow.controller;

import java.io.IOException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.tfg.ticketflow.service.ValidacionEntradaService;
import com.tfg.ticketflow.service.LectorQrService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
@RequestMapping("/api/v1/validador/eventos/{eventoId}")
@SecurityRequirement(name = "bearerAuth")
public class ValidacionEntradaController {
    private final ValidacionEntradaService servicio;
    private final LectorQrService lector;

    public ValidacionEntradaController(ValidacionEntradaService servicio, LectorQrService lector) {
        this.servicio = servicio; this.lector = lector;
    }

    public record Codigo(@NotBlank @Size(max = 40) String codigo) {}

    @PostMapping("/validar")
    public ValidacionEntradaService.Resultado validar(@PathVariable Long eventoId,
            @Valid @RequestBody Codigo datos, Authentication auth) {
        return servicio.validar(eventoId, auth.getName(), datos.codigo());
    }

    @PostMapping(value = "/escanear", consumes = "application/octet-stream")
    public ValidacionEntradaService.Resultado escanear(@PathVariable Long eventoId,
            HttpServletRequest request, Authentication auth) throws IOException {
        // Lectura acotada incluso si no existe Content-Length.
        if (request.getContentLengthLong() > LectorQrService.BYTES)
            throw new IllegalArgumentException("Captura demasiado grande.");
        byte[] pixeles = request.getInputStream().readNBytes(LectorQrService.BYTES + 1);
        return servicio.validar(eventoId, auth.getName(), lector.leer(pixeles));
    }
}
