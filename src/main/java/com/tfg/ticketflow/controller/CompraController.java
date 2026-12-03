package com.tfg.ticketflow.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tfg.ticketflow.dto.compra.CompraConfirmacionDTO;
import com.tfg.ticketflow.dto.compra.CompraRespuestaDTO;
import com.tfg.ticketflow.service.CompraService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/compras")
@SecurityRequirement(name = "bearerAuth")
public class CompraController {

    private final CompraService compraService;

    public CompraController(CompraService compraService) {
        this.compraService = compraService;
    }

    @PostMapping
    public ResponseEntity<CompraRespuestaDTO> confirmarCompra(
            @Valid @RequestBody CompraConfirmacionDTO datos, Authentication autenticacion) {
        CompraRespuestaDTO respuesta = compraService.confirmarCompra(
                datos.getReservaId(), autenticacion.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @GetMapping("/mis-compras")
    public ResponseEntity<List<CompraRespuestaDTO>> misCompras(Authentication autenticacion) {
        return ResponseEntity.ok(compraService.obtenerMisCompras(autenticacion.getName()));
    }
}
