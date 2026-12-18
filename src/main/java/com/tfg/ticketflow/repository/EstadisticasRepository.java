package com.tfg.ticketflow.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;
import com.tfg.ticketflow.entity.Evento.EstadoEvento;
import com.tfg.ticketflow.entity.Compra.EstadoCompra;
import com.tfg.ticketflow.entity.Entrada.EstadoEntrada;
import com.tfg.ticketflow.entity.MovimientoEntrada.TipoMovimiento;
import com.tfg.ticketflow.dto.estadisticas.EstadisticasDTO.OpcionEvento;
import com.tfg.ticketflow.dto.estadisticas.EstadisticasDTO.RolCantidad;

@Repository
public class EstadisticasRepository {
    private final EntityManager em;
    public EstadisticasRepository(EntityManager em) { this.em = em; }

    public record Filtro(Long evento, Long organizador, EstadoEvento estado) {}
    public record EventoBase(Long id, String titulo, String organizador, EstadoEvento estado,
            LocalDateTime fechaInicio, Integer aforo) {}
    public record Venta(Long eventoId, long compras, long entradas, BigDecimal importe) {}
    public record Movimiento(Long eventoId, TipoMovimiento tipo, long cantidad, BigDecimal importe) {}
    public record Ocupacion(Long eventoId, long entradas) {}

    // Solo se concatenan fragmentos constantes; cualquier valor procede de parámetros enlazados.
    private String condiciones(Filtro f) {
        return (f.evento()!=null ? " and e.id = :evento" : "")
                + (f.organizador()!=null ? " and e.organizador.id = :organizador" : "")
                + (f.estado()!=null ? " and e.estado = :estado" : "");
    }
    private <T> TypedQuery<T> consulta(String jpql, Class<T> tipo, Filtro f) {
        var q = em.createQuery(jpql, tipo);
        if (f.evento()!=null) q.setParameter("evento", f.evento());
        if (f.organizador()!=null) q.setParameter("organizador", f.organizador());
        if (f.estado()!=null) q.setParameter("estado", f.estado());
        return q;
    }
    private static BigDecimal importe(Object x) { return x==null ? BigDecimal.ZERO : (BigDecimal)x; }

    public List<OpcionEvento> opciones() {
        return em.createQuery("""
                select e.id,e.titulo,o.id,concat(concat(o.nombre,' '),o.apellidos),e.estado
                from Evento e join e.organizador o order by e.titulo,e.id
                """, Object[].class).getResultList().stream()
                .map(x -> new OpcionEvento((Long)x[0],(String)x[1],(Long)x[2],(String)x[3],(EstadoEvento)x[4])).toList();
    }
    public List<EventoBase> eventos(Filtro f) {
        return consulta("""
                select e.id,e.titulo,concat(concat(o.nombre,' '),o.apellidos),e.estado,e.fechaInicio,e.aforoMaximo
                from Evento e join e.organizador o where 1=1
                """ + condiciones(f) + " order by e.id",Object[].class,f).getResultList().stream()
                .map(x -> new EventoBase((Long)x[0],(String)x[1],(String)x[2],(EstadoEvento)x[3],(LocalDateTime)x[4],(Integer)x[5])).toList();
    }
    private String ventasBase(Filtro f) {
        return " from Compra c join c.reserva r join r.evento e"
                + " where c.estado = :confirmada and c.fechaCompra >= :desde and c.fechaCompra < :hasta"
                + condiciones(f);
    }
    private TypedQuery<Object[]> ventasQuery(String jpql, Filtro f, Instant desde, Instant hasta) {
        return consulta(jpql,Object[].class,f).setParameter("confirmada",EstadoCompra.CONFIRMADA)
                .setParameter("desde",desde).setParameter("hasta",hasta);
    }
    public List<Venta> ventas(Filtro f, Instant desde, Instant hasta) {
        return ventasQuery("select e.id,count(c),sum(r.cantidad),sum(c.importeTotal)"
                + ventasBase(f) + " group by e.id",f,desde,hasta).getResultList().stream()
                .map(x -> new Venta((Long)x[0],(Long)x[1],(Long)x[2],importe(x[3]))).toList();
    }
    public Venta ventaPeriodo(Filtro f, Instant desde, Instant hasta) {
        Object[] x = ventasQuery("select count(c),sum(r.cantidad),sum(c.importeTotal)"
                + ventasBase(f),f,desde,hasta).getSingleResult();
        return new Venta(null,(Long)x[0],x[1]==null?0:(Long)x[1],importe(x[2]));
    }
    public List<Movimiento> movimientos(Filtro f, Instant desde, Instant hasta) {
        return consulta("""
                select e.id,m.tipo,count(m),sum(m.precioOperacion)
                from MovimientoEntrada m join m.entrada t join t.evento e
                where m.fechaMovimiento >= :desde and m.fechaMovimiento < :hasta
                and m.tipo in :tipos
                """ + condiciones(f) + " group by e.id,m.tipo",Object[].class,f)
                .setParameter("desde",desde).setParameter("hasta",hasta)
                .setParameter("tipos",List.of(TipoMovimiento.REVENTA,TipoMovimiento.TRANSFERENCIA,TipoMovimiento.VALIDACION))
                .getResultList().stream()
                .map(x -> new Movimiento((Long)x[0],(TipoMovimiento)x[1],(Long)x[2],importe(x[3]))).toList();
    }
    public List<Ocupacion> ocupacion(Filtro f) {
        return consulta("""
                select e.id,count(t) from Entrada t join t.evento e
                where t.estado in :estados
                """ + condiciones(f) + " group by e.id",Object[].class,f)
                .setParameter("estados",List.of(EstadoEntrada.VIGENTE,EstadoEntrada.UTILIZADA))
                .getResultList().stream().map(x -> new Ocupacion((Long)x[0],(Long)x[1])).toList();
    }
    public List<RolCantidad> usuariosPorRol() {
        return em.createQuery("select u.rol,count(u) from Usuario u group by u.rol order by u.rol",Object[].class)
                .getResultList().stream().map(x -> new RolCantidad(x[0].toString(),(Long)x[1])).toList();
    }
    public long nuevosUsuarios(LocalDateTime desde, LocalDateTime hasta) {
        return em.createQuery("select count(u) from Usuario u where u.fechaRegistro >= :desde and u.fechaRegistro < :hasta",Long.class)
                .setParameter("desde",desde).setParameter("hasta",hasta).getSingleResult();
    }
}
