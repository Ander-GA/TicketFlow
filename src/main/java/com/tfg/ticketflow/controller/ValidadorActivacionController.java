package com.tfg.ticketflow.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tfg.ticketflow.dto.usuario.ValidadorActivacionDTO;
import com.tfg.ticketflow.dto.usuario.ValidadorRespuestaDTO;
import com.tfg.ticketflow.service.ValidadorService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/validadores")
public class ValidadorActivacionController {

    private final ValidadorService validadorService;

    public ValidadorActivacionController(ValidadorService validadorService) {
        this.validadorService = validadorService;
    }

    // No requiere JWT: el empleado todavía no dispone de una cuenta activa.
    @PostMapping("/activar")
    public ResponseEntity<ValidadorRespuestaDTO> activar(
            @Valid @RequestBody ValidadorActivacionDTO datos) {
        return ResponseEntity.ok(validadorService.activarValidador(
                datos.getCodigo(), datos.getPasswordNueva()));
    }
}
