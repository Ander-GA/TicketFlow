package com.tfg.ticketflow.entity;

import java.math.BigDecimal;
import java.time.Instant;
import jakarta.persistence.*;

@Entity
@Table(name="publicaciones_reventa", indexes={
 @Index(name="idx_reventa_entrada", columnList="entrada_id,estado"),
 @Index(name="idx_reventa_orden", columnList="estado,precio,fecha_publicacion,id"),
 @Index(name="idx_reventa_operacion", columnList="comprador_id,clave_operacion")
})
public class PublicacionReventa {
 public enum Estado { ACTIVA, VENDIDA, RETIRADA }
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="entrada_id",nullable=false) private Entrada entrada;
 @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="vendedor_id",nullable=false) private Usuario vendedor;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="comprador_id") private Usuario comprador;
 @Column(nullable=false,precision=10,scale=2) private BigDecimal precio;
 @Column(name="fecha_publicacion",nullable=false) private Instant fechaPublicacion;
 private Instant fechaCierre;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Estado estado;
 @Column(name="clave_operacion",length=36) private String claveOperacion;
 protected PublicacionReventa() {}
 public PublicacionReventa(Entrada entrada, Usuario vendedor, BigDecimal precio, Instant ahora) {
  this.entrada=entrada; this.vendedor=vendedor; this.precio=precio; this.fechaPublicacion=ahora; this.estado=Estado.ACTIVA;
 }
 public Long getId(){return id;} public Entrada getEntrada(){return entrada;} public Usuario getVendedor(){return vendedor;}
 public Usuario getComprador(){return comprador;} public BigDecimal getPrecio(){return precio;} public Instant getFechaPublicacion(){return fechaPublicacion;}
 public Estado getEstado(){return estado;} public Instant getFechaCierre(){return fechaCierre;}
 public void retirar(Instant ahora){estado=Estado.RETIRADA;fechaCierre=ahora;}
 public void vender(Usuario comprador,String clave,Instant ahora){this.comprador=comprador;this.claveOperacion=clave;estado=Estado.VENDIDA;fechaCierre=ahora;}
}
