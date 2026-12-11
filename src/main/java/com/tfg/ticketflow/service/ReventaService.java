package com.tfg.ticketflow.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import com.tfg.ticketflow.entity.*;
import com.tfg.ticketflow.entity.PublicacionReventa.Estado;
import com.tfg.ticketflow.exception.*;
import com.tfg.ticketflow.repository.*;

@Service
public class ReventaService {
 private final EventoRepository eventos;
 private final TipoEntradaRepository tiposEntrada;
 private final EntradaRepository entradas;
 private final UsuarioRepository usuarios;
 private final PublicacionReventaRepository publicaciones;
 private final MovimientoEntradaRepository movimientos;
 private final Clock clock;
 public ReventaService(EventoRepository eventos,EntradaRepository entradas,UsuarioRepository usuarios,PublicacionReventaRepository publicaciones,MovimientoEntradaRepository movimientos,TipoEntradaRepository tiposEntrada,Clock reservasClock){
  this.eventos=eventos;this.entradas=entradas;this.usuarios=usuarios;this.publicaciones=publicaciones;this.movimientos=movimientos;this.clock=reservasClock;this.tiposEntrada=tiposEntrada;
 }
 public record Grupo(Long tipoEntradaId,String nombreTipoEntrada,BigDecimal precio,int cantidad){}
 public record Publicacion(Long id,Long entradaId,BigDecimal precio){}
 public record Movimiento(Long id,Long entradaId,String evento,String tipoEntrada,String tipo,Instant fecha,BigDecimal precio){}
 private ConflictoNegocioException error(String mensaje){return new ConflictoNegocioException(mensaje);}
 private Usuario usuario(String email){return usuarios.findByEmail(email).orElseThrow(()->error("Usuario no disponible."));}
 private Usuario bloquearUsuario(Long id){return usuarios.bloquearPorId(id).orElseThrow(()->error("Usuario no disponible."));}
 private void habilitado(Usuario u,boolean verificado){
  if(!Boolean.TRUE.equals(u.getActivo()) || (u.getRol()!=Usuario.Rol.COMPRADOR && u.getRol()!=Usuario.Rol.ORGANIZADOR))throw error("Usuario no habilitado.");
  if(verificado && !Boolean.TRUE.equals(u.getEmailVerificado()))throw error("Verifica tu correo electrónico.");
 }
 private Evento bloquearEvento(Long id){return eventos.bloquearPorId(id).orElseThrow(()->new RecursoNoEncontradoException("Evento no encontrado."));}
 private void abierto(Evento e,boolean reventa){
  LocalDateTime ahora=LocalDateTime.ofInstant(clock.instant(),clock.getZone());
  if(e.getEstado()!=Evento.EstadoEvento.PUBLICADO || !ahora.isBefore(e.getFechaInicio()))throw error("Evento no disponible.");
  if(reventa && e.getFechaLimiteReventa()!=null && !ahora.isBefore(e.getFechaLimiteReventa()))throw error("El plazo de reventa ha finalizado.");
 }
 private Evento eventoEntrada(Long id){return bloquearEvento(entradas.eventoId(id).orElseThrow(()->new RecursoNoEncontradoException("Entrada no encontrada.")));}
 private Entrada propia(Long id,Usuario u){
  Entrada e=entradas.findByIdAndPropietarioId(id,u.getId()).orElseThrow(()->new RecursoNoEncontradoException("Entrada no encontrada."));
  if(e.getEstado()!=Entrada.EstadoEntrada.VIGENTE)throw error("Entrada no vigente.");return e;
 }
 private boolean activa(PublicacionReventa p){return p.getEntrada().getEstado()==Entrada.EstadoEntrada.VIGENTE && p.getEntrada().getPropietario().getId().equals(p.getVendedor().getId());}
 private BigDecimal precio(BigDecimal p){
  if(p==null || p.signum()<0 || p.compareTo(new BigDecimal("99999999.99"))>0 || p.stripTrailingZeros().scale()>2)throw error("Precio no válido.");
  return p.setScale(2,RoundingMode.UNNECESSARY);
 }
 private void precioPermitido(Entrada e,BigDecimal p){
  BigDecimal max=e.getPrecioMaximoReventa();
  if(max!=null && p.compareTo(max)>0)throw error("El precio supera el máximo permitido por el evento.");
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public void transferir(Long id,String email,String destinatario){
  Evento ev=eventoEntrada(id);abierto(ev,false);
  Usuario origen=usuario(email), destino=usuario(destinatario.trim().toLowerCase(Locale.ROOT));
  if(origen.getId().equals(destino.getId()))throw error("No puedes transferirte una entrada.");
  // Orden global: evento, usuarios por id, después entradas/publicaciones.
  Long menor=Math.min(origen.getId(),destino.getId()), mayor=Math.max(origen.getId(),destino.getId());
  Usuario a=bloquearUsuario(menor),b=bloquearUsuario(mayor);
  origen=a.getId().equals(origen.getId())?a:b;destino=a.getId().equals(destino.getId())?a:b;
  habilitado(origen,true);habilitado(destino,false);
  Entrada e=propia(id,origen);
  if(publicaciones.findByEntradaIdAndEstado(id,Estado.ACTIVA).isPresent())throw error("Retira primero la reventa.");
  e.setPropietario(destino);
  movimientos.save(new MovimientoEntrada(e,MovimientoEntrada.TipoMovimiento.TRANSFERENCIA,origen,destino,clock.instant()));
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Publicacion publicar(Long id,String email,BigDecimal importe){
  Evento ev=eventoEntrada(id);abierto(ev,true);Usuario u=bloquearUsuario(usuario(email).getId());habilitado(u,true);
  Entrada e=propia(id,u);BigDecimal p=precio(importe);precioPermitido(e,p);
  if(publicaciones.findByEntradaIdAndEstado(id,Estado.ACTIVA).isPresent())throw error("Ya está publicada.");
  var x=publicaciones.save(new PublicacionReventa(e,u,p,clock.instant()));return new Publicacion(x.getId(),id,p);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Publicacion cambiarPrecio(Long id,String email,BigDecimal importe){
  Evento ev=eventoEntrada(id);abierto(ev,true);Usuario u=bloquearUsuario(usuario(email).getId());habilitado(u,true);
  Entrada e=propia(id,u);BigDecimal p=precio(importe);precioPermitido(e,p);
  var anterior=publicaciones.findByEntradaIdAndEstado(id,Estado.ACTIVA).orElseThrow(()->error("No hay publicación activa."));
  if(anterior.getPrecio().compareTo(p)==0)return new Publicacion(anterior.getId(),id,p);
  // Cambiar de grupo de precio inicia una publicación nueva; conserva el historial.
  anterior.retirar(clock.instant());
  var x=publicaciones.save(new PublicacionReventa(e,u,p,clock.instant()));return new Publicacion(x.getId(),id,p);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public void retirar(Long id,String email){
  eventoEntrada(id);Usuario u=bloquearUsuario(usuario(email).getId());habilitado(u,false);propia(id,u);
  var p=publicaciones.findByEntradaIdAndEstado(id,Estado.ACTIVA).orElseThrow(()->error("No hay publicación activa."));
  p.retirar(clock.instant());
 }
 public record TipoFiltro(Long id,String nombre){}
 @Transactional(readOnly=true)
 public List<TipoFiltro> tiposMercado(Long id){
  Evento ev=eventos.findById(id).orElseThrow(()->new RecursoNoEncontradoException("Evento no encontrado."));
  if(ev.getEstado()!=Evento.EstadoEvento.PUBLICADO)return List.of();
  return tiposEntrada.findByEventoIdOrderByIdAsc(id).stream().map(t->new TipoFiltro(t.getId(),t.getNombre())).toList();
 }
 @Transactional(readOnly=true)
 public List<Grupo> mercado(Long id,String email){
  Evento ev=eventos.findById(id).orElseThrow(()->new RecursoNoEncontradoException("Evento no encontrado."));
  try{abierto(ev,true);}catch(ConflictoNegocioException ex){return List.of();}
  Long propio=email==null?null:usuarios.findByEmail(email).map(Usuario::getId).orElse(null);
  record Clave(Long tipo,String nombre,BigDecimal precio){}
  Map<Clave,Integer> grupos=new LinkedHashMap<>();
  for(var p:publicaciones.mercado(id,Estado.ACTIVA))if(activa(p) && !p.getVendedor().getId().equals(propio)){
   var t=p.getEntrada().getTipoEntrada();grupos.merge(new Clave(t.getId(),t.getNombre(),p.getPrecio().stripTrailingZeros()),1,Integer::sum);
  }
  return grupos.entrySet().stream().map(x->new Grupo(x.getKey().tipo(),x.getKey().nombre(),x.getKey().precio(),x.getValue())).toList();
 }
 @Transactional(readOnly=true)
 public List<Publicacion> propias(String email){
  Usuario u=usuario(email);habilitado(u,false);
  return publicaciones.findByVendedorIdAndEstadoOrderByFechaPublicacionDesc(u.getId(),Estado.ACTIVA).stream().filter(this::activa).map(p->new Publicacion(p.getId(),p.getEntrada().getId(),p.getPrecio())).toList();
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public List<Long> comprar(Long evento,Long tipo,BigDecimal importe,int cantidad,String clave,String email){
  if(cantidad<1||cantidad>10)throw error("Cantidad entre 1 y 10.");
  if(clave==null || !clave.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"))throw error("Clave de operación inválida.");
  BigDecimal p=precio(importe);Evento ev=bloquearEvento(evento);Usuario u=bloquearUsuario(usuario(email).getId());habilitado(u,false);
  var anterior=publicaciones.findByCompradorIdAndClaveOperacionOrderByFechaPublicacionAscIdAsc(u.getId(),clave);
  if(!anterior.isEmpty()){
   if(anterior.size()!=cantidad || anterior.stream().anyMatch(x->!x.getEntrada().getEvento().getId().equals(evento)||!x.getEntrada().getTipoEntrada().getId().equals(tipo)||x.getPrecio().compareTo(p)!=0))throw error("Clave reutilizada para otra operación.");
   return anterior.stream().map(x->x.getEntrada().getId()).toList();
  }
  abierto(ev,true);
  var elegidas=publicaciones.grupo(evento,tipo,p,Estado.ACTIVA).stream().filter(this::activa).filter(x->!x.getVendedor().getId().equals(u.getId())).limit(cantidad).toList();
  if(elegidas.size()!=cantidad)throw error("No quedan suficientes entradas a ese precio.");
  Instant ahora=clock.instant();
  for(var x:elegidas){Entrada e=x.getEntrada();Usuario vendedor=x.getVendedor();e.setPropietario(u);x.vender(u,clave,ahora);movimientos.save(new MovimientoEntrada(e,MovimientoEntrada.TipoMovimiento.REVENTA,vendedor,u,ahora,p,null));}
  return elegidas.stream().map(x->x.getEntrada().getId()).toList();
 }
 @Transactional(readOnly=true)
 public List<Movimiento> notificaciones(String email){
  Usuario u=usuario(email);return movimientos.findByPropietarioNuevoIdAndTipoAndNotificacionLeidaIsNull(u.getId(),MovimientoEntrada.TipoMovimiento.TRANSFERENCIA).stream().map(this::dto).toList();
 }
 @Transactional
 public void leer(Long id,String email){
  Usuario u=usuario(email);var m=movimientos.findById(id).orElseThrow(()->error("Notificación no disponible."));
  if(m.getTipo()!=MovimientoEntrada.TipoMovimiento.TRANSFERENCIA || !m.getPropietarioNuevo().getId().equals(u.getId()))throw error("Notificación no disponible.");
  m.marcarLeida(clock.instant());
 }
 @Transactional(readOnly=true)
 public List<Movimiento> historial(Long id,String email){
  Usuario u=usuario(email);entradas.findByIdAndPropietarioId(id,u.getId()).orElseThrow(()->new RecursoNoEncontradoException("Entrada no encontrada."));
  return movimientos.findByEntradaIdOrderByFechaMovimientoAscIdAsc(id).stream().map(this::dto).toList();
 }
 private Movimiento dto(MovimientoEntrada m){var e=m.getEntrada();return new Movimiento(m.getId(),e.getId(),e.getEvento().getTitulo(),e.getTipoEntrada().getNombre(),m.getTipo().name(),m.getFechaMovimiento(),m.getPrecioOperacion());}
}
