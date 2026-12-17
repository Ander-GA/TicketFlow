-- Todas las consultas son SELECT. Las variables @vus y @stock se fijan en run.sh.
-- Columnas: comprobacion, esperado, real; cualquier diferencia hace fallar la suite.
SELECT 'Compras originales del evento limitado', @stock, COUNT(*) FROM compras c JOIN reservas r ON r.id=c.reserva_id JOIN eventos e ON e.id=r.evento_id WHERE e.titulo='PERF-AFORO'
UNION ALL SELECT 'Entradas emitidas en evento limitado', @stock, COUNT(*) FROM entradas t JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-AFORO'
UNION ALL SELECT 'Compras distribuidas', @vus, COUNT(*) FROM compras c JOIN reservas r ON r.id=c.reserva_id JOIN eventos e ON e.id=r.evento_id WHERE e.titulo LIKE 'PERF-DISTRIBUIDO-%'
UNION ALL SELECT 'Entradas distribuidas', @vus, COUNT(*) FROM entradas t JOIN eventos e ON e.id=t.evento_id WHERE e.titulo LIKE 'PERF-DISTRIBUIDO-%'
UNION ALL SELECT 'Compras idempotentes', 1, COUNT(*) FROM compras c JOIN reservas r ON r.id=c.reserva_id JOIN eventos e ON e.id=r.evento_id WHERE e.titulo='PERF-IDEMPOTENCIA'
UNION ALL SELECT 'Reservas idempotentes', 1, COUNT(*) FROM reservas r JOIN eventos e ON e.id=r.evento_id WHERE e.titulo='PERF-IDEMPOTENCIA'
UNION ALL SELECT 'Entrada idempotente', 1, COUNT(*) FROM entradas t JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-IDEMPOTENCIA'
UNION ALL SELECT 'Reventa: un solo registro vendido', 1, COUNT(*) FROM publicaciones_reventa p JOIN entradas t ON t.id=p.entrada_id JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-REVENTA' AND p.estado='VENDIDA' AND p.comprador_id=t.propietario_id AND p.comprador_id<>p.vendedor_id
UNION ALL SELECT 'Reventa: ninguna publicacion activa', 0, COUNT(*) FROM publicaciones_reventa p JOIN entradas t ON t.id=p.entrada_id JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-REVENTA' AND p.estado='ACTIVA'
UNION ALL SELECT 'Reventa: exactamente un movimiento', 1, COUNT(*) FROM movimientos_entrada m JOIN entradas t ON t.id=m.entrada_id JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-REVENTA' AND m.tipo='REVENTA' AND m.propietario_nuevo_id=t.propietario_id
UNION ALL SELECT 'Reventa: conserva la unica entrada', 1, COUNT(*) FROM entradas t JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-REVENTA'
UNION ALL SELECT 'QR: exactamente una entrada utilizada', 1, COUNT(*) FROM entradas t JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-VALIDACION' AND t.estado='UTILIZADA'
UNION ALL SELECT 'QR: exactamente un movimiento de validacion', 1, COUNT(*) FROM movimientos_entrada m JOIN entradas t ON t.id=m.entrada_id JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-VALIDACION' AND m.tipo='VALIDACION' AND m.validador_id IS NOT NULL
UNION ALL SELECT 'Transferencia: un cambio de titular', 1, COUNT(*) FROM movimientos_entrada m JOIN entradas t ON t.id=m.entrada_id JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-TRANSFERENCIA' AND m.tipo='TRANSFERENCIA' AND m.propietario_nuevo_id=t.propietario_id AND m.propietario_anterior_id<>m.propietario_nuevo_id
UNION ALL SELECT 'Transferencia: conserva la unica entrada', 1, COUNT(*) FROM entradas t JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-TRANSFERENCIA'
UNION ALL SELECT 'Total de entradas originales', @stock+@vus+4, COUNT(*) FROM entradas
UNION ALL SELECT 'Total de compras originales', @stock+@vus+4, COUNT(*) FROM compras
UNION ALL SELECT 'Reservas confirmadas', @stock+@vus+4, COUNT(*) FROM reservas WHERE estado='CONFIRMADA'
UNION ALL SELECT 'Reservas sin confirmar', 0, COUNT(*) FROM reservas WHERE estado<>'CONFIRMADA'
UNION ALL SELECT 'Compras duplicadas por reserva', 0, COUNT(*) FROM (SELECT reserva_id FROM compras GROUP BY reserva_id HAVING COUNT(*)>1) x
UNION ALL SELECT 'Codigos de entrada duplicados', 0, COUNT(*) FROM (SELECT codigo FROM entradas GROUP BY codigo HAVING COUNT(*)>1) x
UNION ALL SELECT 'Compras con cantidad de entradas incorrecta', 0, COUNT(*) FROM (SELECT c.id FROM compras c JOIN reservas r ON r.id=c.reserva_id LEFT JOIN entradas t ON t.compra_id=c.id GROUP BY c.id,r.cantidad HAVING COUNT(t.id)<>r.cantidad) x
UNION ALL SELECT 'Tipos con sobreventa', 0, COUNT(*) FROM (SELECT ti.id FROM tipos_entrada ti LEFT JOIN entradas t ON t.tipo_entrada_id=ti.id GROUP BY ti.id,ti.cantidad_total HAVING COUNT(t.id)>ti.cantidad_total) x
UNION ALL SELECT 'Eventos con sobreventa', 0, COUNT(*) FROM (SELECT e.id FROM eventos e LEFT JOIN entradas t ON t.evento_id=e.id GROUP BY e.id,e.aforo_maximo HAVING COUNT(t.id)>e.aforo_maximo) x
UNION ALL SELECT 'Entradas sin exactamente una emision', 0, COUNT(*) FROM (SELECT t.id FROM entradas t LEFT JOIN movimientos_entrada m ON m.entrada_id=t.id AND m.tipo='EMISION' GROUP BY t.id HAVING COUNT(m.id)<>1) x
UNION ALL SELECT 'Movimientos de reventa totales', 1, COUNT(*) FROM movimientos_entrada WHERE tipo='REVENTA'
UNION ALL SELECT 'Movimientos de validacion totales', 1, COUNT(*) FROM movimientos_entrada WHERE tipo='VALIDACION'
UNION ALL SELECT 'Movimientos de transferencia totales', 1, COUNT(*) FROM movimientos_entrada WHERE tipo='TRANSFERENCIA';
