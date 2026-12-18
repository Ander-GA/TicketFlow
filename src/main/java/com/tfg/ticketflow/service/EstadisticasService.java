package com.tfg.ticketflow.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.tfg.ticketflow.dto.estadisticas.EstadisticasDTO;
import com.tfg.ticketflow.dto.estadisticas.EstadisticasDTO.*;
import com.tfg.ticketflow.entity.Evento.EstadoEvento;
import com.tfg.ticketflow.entity.MovimientoEntrada.TipoMovimiento;
import com.tfg.ticketflow.repository.EstadisticasRepository;
import com.tfg.ticketflow.repository.EstadisticasRepository.*;

@Service
public class EstadisticasService {
    private final EstadisticasRepository repo;
    private final Clock reloj;
    public EstadisticasService(EstadisticasRepository repo, Clock reservasClock) {
        this.repo=repo; this.reloj=reservasClock;
    }
    @Transactional(readOnly=true)
    public List<OpcionEvento> opciones() { return repo.opciones(); }

    // Snapshot coherente para los agregados de una misma respuesta. No se bloquean escrituras de negocio.
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public EstadisticasDTO consultar(LocalDate desde, LocalDate hasta, Long eventoId, Long organizadorId, EstadoEvento estado) {
        LocalDate fin = hasta==null ? LocalDate.now(reloj) : hasta;
        if(fin.getYear()<1901 || fin.getYear()>9998)
            throw new IllegalArgumentException("La fecha final no es válida.");
        LocalDate inicio = desde==null ? fin.minusDays(29) : desde;
        long dias = ChronoUnit.DAYS.between(inicio,fin)+1;
        if(dias<1 || dias>366 || inicio.getYear()<1900 || fin.getYear()>9998)
            throw new IllegalArgumentException("Selecciona un intervalo de entre 1 y 366 días.");
        if((eventoId!=null && eventoId<=0)||(organizadorId!=null && organizadorId<=0))
            throw new IllegalArgumentException("El identificador del filtro debe ser positivo.");
        var zona = reloj.getZone();
        var a = inicio.atStartOfDay(zona).toInstant();
        var b = fin.plusDays(1).atStartOfDay(zona).toInstant();
        var f = new Filtro(eventoId,organizadorId,estado);
        var ventas = repo.ventas(f,a,b).stream().collect(Collectors.toMap(Venta::eventoId,Function.identity()));
        var movimientos = repo.movimientos(f,a,b).stream().collect(Collectors.groupingBy(Movimiento::eventoId));
        var ocupadas = repo.ocupacion(f).stream().collect(Collectors.toMap(Ocupacion::eventoId,Ocupacion::entradas));
        List<EventoFila> filas = new ArrayList<>();
        long compras=0, vendidas=0, reventas=0, transferencias=0, validaciones=0, aforo=0, ocupacion=0;
        BigDecimal ingresos=BigDecimal.ZERO, volumen=BigDecimal.ZERO;
        for(var e:repo.eventos(f)) {
            var v=ventas.getOrDefault(e.id(),new Venta(e.id(),0,0,BigDecimal.ZERO));
            long rev=0,trans=0,val=0;
            BigDecimal importeRev=BigDecimal.ZERO;
            for(var m:movimientos.getOrDefault(e.id(),List.of())) {
                if(m.tipo()==TipoMovimiento.REVENTA){rev=m.cantidad();importeRev=m.importe();}
                if(m.tipo()==TipoMovimiento.TRANSFERENCIA)trans=m.cantidad();
                if(m.tipo()==TipoMovimiento.VALIDACION)val=m.cantidad();
            }
            long ocupadasEvento=ocupadas.getOrDefault(e.id(),0L);
            boolean aforoValido=(e.estado()==EstadoEvento.PUBLICADO||e.estado()==EstadoEvento.FINALIZADO)
                    && e.aforo()!=null && e.aforo()>0;
            Double porcentaje=aforoValido? porcentaje(ocupadasEvento,e.aforo()):null;
            if(aforoValido){aforo+=e.aforo();ocupacion+=ocupadasEvento;}
            filas.add(new EventoFila(e.id(),e.titulo(),e.organizador(),e.estado(),e.fechaInicio(),e.aforo(),ocupadasEvento,
                    porcentaje,v.compras(),v.entradas(),v.importe(),rev,importeRev,trans,val));
            compras+=v.compras();vendidas+=v.entradas();ingresos=ingresos.add(v.importe());
            reventas+=rev;volumen=volumen.add(importeRev);transferencias+=trans;validaciones+=val;
        }
        var resumen=new Resumen(filas.size(),compras,vendidas,ingresos,
                compras==0?BigDecimal.ZERO:ingresos.divide(BigDecimal.valueOf(compras),2,RoundingMode.HALF_UP),
                reventas,volumen,transferencias,validaciones,aforo,ocupacion,aforo==0?null:porcentaje(ocupacion,aforo));
        // Hasta 14 intervalos; cada consulta devuelve solo agregados, nunca compras individuales.
        List<Periodo> evolucion=new ArrayList<>();
        long nuevos=0;
        for(LocalDate cursor=inicio;!cursor.isAfter(fin);) {
            LocalDate siguiente=dias<=14?cursor.plusDays(1):dias<=93?cursor.plusDays(7):cursor.withDayOfMonth(1).plusMonths(1);
            if(siguiente.isAfter(fin.plusDays(1)))siguiente=fin.plusDays(1);
            var v=repo.ventaPeriodo(f,cursor.atStartOfDay(zona).toInstant(),siguiente.atStartOfDay(zona).toInstant());
            long altas=repo.nuevosUsuarios(cursor.atStartOfDay(),siguiente.atStartOfDay());
            nuevos+=altas;
            evolucion.add(new Periodo(cursor,siguiente.minusDays(1),v.compras(),v.entradas(),v.importe(),altas));
            cursor=siguiente;
        }
        var roles=repo.usuariosPorRol();
        var usuarios=new Usuarios(roles.stream().mapToLong(RolCantidad::cantidad).sum(),nuevos,roles);
        return new EstadisticasDTO(inicio,fin,zona.getId(),resumen,List.copyOf(evolucion),List.copyOf(filas),usuarios);
    }
    private static double porcentaje(long n,long d) { return Math.round(1000.0*n/d)/10.0; }
}
