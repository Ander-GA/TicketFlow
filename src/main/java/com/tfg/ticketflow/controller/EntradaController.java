package com.tfg.ticketflow.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.web.bind.annotation.PathVariable;
import com.tfg.ticketflow.service.EntradaQrService;
import com.tfg.ticketflow.dto.compra.EntradaQrDTO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tfg.ticketflow.dto.compra.EntradaRespuestaDTO;
import com.tfg.ticketflow.service.CompraService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
@RequestMapping("/api/v1/entradas")
@SecurityRequirement(name = "bearerAuth")
public class EntradaController {

    private final CompraService compraService;

    private final EntradaQrService qrService;

    public EntradaController(CompraService compraService, EntradaQrService qrService) {
        this.compraService = compraService;
        this.qrService = qrService;
    }

    @GetMapping("/{id}/qr")
    public ResponseEntity<EntradaQrDTO> qr(@PathVariable Long id, Authentication autenticacion) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(qrService.generar(id, autenticacion.getName()));
    }

    @GetMapping("/mis-entradas")
    public ResponseEntity<List<EntradaRespuestaDTO>> misEntradas(Authentication autenticacion) {
        return ResponseEntity.ok(compraService.obtenerMisEntradas(autenticacion.getName()));
    }
}
