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
import org.springframework.web.bind.annotation.RestController;

import com.tfg.ticketflow.dto.usuario.ValidadorCreacionDTO;
import com.tfg.ticketflow.dto.usuario.ValidadorCreacionRespuestaDTO;
import com.tfg.ticketflow.dto.usuario.ValidadorRespuestaDTO;
import com.tfg.ticketflow.service.ValidadorService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/organizador/validadores")
@SecurityRequirement(name = "bearerAuth")
public class ValidadorController {

    private final ValidadorService validadorService;

    public ValidadorController(ValidadorService validadorService) {
        this.validadorService = validadorService;
    }

    @PostMapping
    public ResponseEntity<ValidadorCreacionRespuestaDTO> crear(
            @Valid @RequestBody ValidadorCreacionDTO datos,
            Authentication autenticacion) {

        ValidadorCreacionRespuestaDTO respuesta = validadorService.crearValidador(
                autenticacion.getName(), datos.getNombre(), datos.getApellidos(),
                datos.getEmail(), datos.getTelefono());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @GetMapping
    public ResponseEntity<List<ValidadorRespuestaDTO>> listar(Authentication autenticacion) {
        return ResponseEntity.ok(
                validadorService.obtenerMisValidadores(autenticacion.getName()));
    }

    @PostMapping("/{id}/regenerar-codigo")
    public ResponseEntity<ValidadorCreacionRespuestaDTO> regenerarCodigo(
            @PathVariable Long id, Authentication autenticacion) {

        return ResponseEntity.ok(
                validadorService.regenerarCodigo(id, autenticacion.getName()));
    }

    @PatchMapping("/{id}/desactivar")
    public ResponseEntity<ValidadorRespuestaDTO> desactivar(
            @PathVariable Long id, Authentication autenticacion) {

        return ResponseEntity.ok(
                validadorService.desactivarValidador(id, autenticacion.getName()));
    }
    @PatchMapping("/{id}/suspender")
    public ResponseEntity<ValidadorRespuestaDTO> suspender(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(validadorService.suspenderValidador(id, auth.getName()));
    }

    @PatchMapping("/{id}/reactivar")
    public ResponseEntity<ValidadorRespuestaDTO> reactivar(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(validadorService.reactivarValidador(id, auth.getName()));
    }

    @PatchMapping("/{id}/archivar")
    public ResponseEntity<ValidadorRespuestaDTO> archivar(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(validadorService.desactivarValidador(id, auth.getName()));
    }

    @PostMapping("/{id}/recuperar")
    public ResponseEntity<ValidadorCreacionRespuestaDTO> recuperar(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(validadorService.recuperarValidador(id, auth.getName()));
    }
}
