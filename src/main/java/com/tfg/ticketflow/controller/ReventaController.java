package com.tfg.ticketflow.controller;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.tfg.ticketflow.service.ReventaService;

@RestController
@RequestMapping("/api/v1")
public class ReventaController {
 private final ReventaService service;
 public ReventaController(ReventaService service){this.service=service;}
 public record Transferencia(@NotBlank @Email @Size(max=150) String email){}
 public record Precio(@NotNull @DecimalMin("0.00") @Digits(integer=8,fraction=2) BigDecimal precio){}
 public record Comprar(@NotNull @Positive Long tipoEntradaId,@NotNull @DecimalMin("0.00") @Digits(integer=8,fraction=2) BigDecimal precio,@Min(1) @Max(10) int cantidad,@NotBlank @Size(max=36) String clave){}
 @PostMapping("/entradas/{id}/transferir") public void transferir(@PathVariable Long id,@Valid @RequestBody Transferencia body,Authentication auth){service.transferir(id,auth.getName(),body.email());}
 @PostMapping("/entradas/{id}/reventa") public ReventaService.Publicacion publicar(@PathVariable Long id,@Valid @RequestBody Precio body,Authentication auth){return service.publicar(id,auth.getName(),body.precio());}
 @PutMapping("/entradas/{id}/reventa") public ReventaService.Publicacion cambiarPrecio(@PathVariable Long id,@Valid @RequestBody Precio body,Authentication auth){return service.cambiarPrecio(id,auth.getName(),body.precio());}
 @DeleteMapping("/entradas/{id}/reventa") public void retirar(@PathVariable Long id,Authentication auth){service.retirar(id,auth.getName());}
 @GetMapping("/eventos/{id}/reventas/tipos") public List<ReventaService.TipoFiltro> tipos(@PathVariable Long id){return service.tiposMercado(id);}
 @GetMapping("/eventos/{id}/reventas") public List<ReventaService.Grupo> mercado(@PathVariable Long id,Authentication auth){return service.mercado(id,auth==null?null:auth.getName());}
 @PostMapping("/eventos/{id}/reventas/comprar") public List<Long> comprar(@PathVariable Long id,@Valid @RequestBody Comprar body,Authentication auth){return service.comprar(id,body.tipoEntradaId(),body.precio(),body.cantidad(),body.clave(),auth.getName());}
 @GetMapping("/reventas/mias") public List<ReventaService.Publicacion> propias(Authentication auth){return service.propias(auth.getName());}
 @GetMapping("/entradas/{id}/historial") public List<ReventaService.Movimiento> historial(@PathVariable Long id,Authentication auth){return service.historial(id,auth.getName());}
 @GetMapping("/entradas/notificaciones") public List<ReventaService.Movimiento> notificaciones(Authentication auth){return service.notificaciones(auth.getName());}
 @PostMapping("/entradas/notificaciones/{id}/leer") public void leer(@PathVariable Long id,Authentication auth){service.leer(id,auth.getName());}
}
