package com.tfg.ticketflow.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import com.tfg.ticketflow.entity.PublicacionReventa;
import com.tfg.ticketflow.entity.PublicacionReventa.Estado;

public interface PublicacionReventaRepository extends JpaRepository<PublicacionReventa,Long> {
 @org.springframework.data.jpa.repository.Modifying
 @Query("update PublicacionReventa p set p.estado=:nuevo,p.fechaCierre=:ahora where p.entrada.id in (select e.id from Entrada e where e.evento.id=:evento) and p.estado=:actual")
 int cerrarEvento(Long evento,Estado actual,Estado nuevo,java.time.Instant ahora);
 Optional<PublicacionReventa> findByEntradaIdAndEstado(Long id,Estado estado);
 List<PublicacionReventa> findByVendedorIdAndEstadoOrderByFechaPublicacionDesc(Long id,Estado estado);
 List<PublicacionReventa> findByCompradorIdAndClaveOperacionOrderByFechaPublicacionAscIdAsc(Long id,String clave);
 @Query("select p from PublicacionReventa p where p.entrada.evento.id=:evento and p.estado=:estado order by p.precio,p.fechaPublicacion,p.id")
 List<PublicacionReventa> mercado(Long evento,Estado estado);
 @Query("select p from PublicacionReventa p where p.entrada.evento.id=:evento and p.entrada.tipoEntrada.id=:tipo and p.precio=:precio and p.estado=:estado order by p.fechaPublicacion,p.id")
 List<PublicacionReventa> grupo(Long evento,Long tipo,BigDecimal precio,Estado estado);
}
