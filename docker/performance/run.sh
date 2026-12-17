#!/bin/bash
set -euo pipefail
VUS="${PERF_VUS:-100}"
STOCK="${PERF_STOCK:-25}"
if [[ ! "$VUS" =~ ^[1-9][0-9]{0,2}$ || ! "$STOCK" =~ ^[1-9][0-9]{0,2}$ ]] || (( VUS < 2 || VUS > 500 || STOCK < 1 || STOCK >= VUS )); then
  echo 'PERF_VUS: 2..500, PERF_STOCK: 1..VUS-1. Formato entero sin ceros iniciales.' >&2; exit 2
fi
mkdir -p /results
if ! mkdir /results/.suite-lock 2>/dev/null; then
  echo 'Ya hay una suite activa (o un bloqueo residual). Comprueba que no hay runner antes de eliminar performance-results/.suite-lock.' >&2; exit 2
fi
trap 'rmdir /results/.suite-lock' EXIT
sql() { mysql --protocol=TCP --host=mysql --user=perf_audit --database=ticketflow_perf --ssl-mode=PREFERRED --get-server-public-key --batch --skip-column-names --raw --connect-timeout=5 "$@"; }
# Fail closed: no reset automatico, ninguna escritura SQL, ni siquiera si ya hay resultados.
identity="$(sql -e 'SELECT CONCAT(DATABASE(),"|",CURRENT_USER())')"
if [[ "$identity" != 'ticketflow_perf|perf_audit@%' ]]; then echo 'Base o cuenta no experimental: abortado.' >&2; exit 2; fi
state="$(sql -e "SELECT CONCAT((SELECT COUNT(*) FROM eventos),'|',(SELECT COUNT(*) FROM usuarios),'|',(SELECT COUNT(*) FROM reservas),'|',(SELECT COUNT(*) FROM compras),'|',(SELECT COUNT(*) FROM entradas),'|',(SELECT COUNT(*) FROM publicaciones_reventa),'|',(SELECT COUNT(*) FROM movimientos_entrada),'|',(SELECT cantidad_total FROM tipos_entrada t JOIN eventos e ON e.id=t.evento_id WHERE e.titulo='PERF-AFORO'))")"
if [[ "$state" != "9|507|0|0|0|0|0|$STOCK" ]]; then
  echo 'Fixtures no disponibles, stock distinto o laboratorio ya utilizado. No se ejecutara sobre datos sucios.' >&2
  echo 'Consulta FASE12-RENDIMIENTO.md para restaurar solo el laboratorio y repetir.' >&2; exit 2
fi
stamp="$(date -u +%Y%m%dT%H%M%SZ)-$$"
out="/results/$stamp"
mkdir -p "$out"
export PERF_SUMMARY="$out/k6-summary.json"
export K6_WEB_DASHBOARD=true K6_WEB_DASHBOARD_PORT=-1 K6_WEB_DASHBOARD_PERIOD=5s K6_WEB_DASHBOARD_EXPORT="$out/k6-dashboard.html"
printf 'inicio_utc=%s\nvus=%s\nstock=%s\n' "$(date -u +%FT%TZ)" "$VUS" "$STOCK" > "$out/experiment.txt"
k6 version >> "$out/experiment.txt"
# Ejecutar auditoria aunque fallen los thresholds o la preparacion HTTP.
set +e
k6 run /suite/suite.js 2>&1 | tee "$out/k6.log"
k6_code=${PIPESTATUS[0]}
sql -e "SET @vus=$VUS; SET @stock=$STOCK; $(cat /suite/audit.sql)" > "$out/audit.tsv"
sql_code=$?
set -e
rows="$(wc -l < "$out/audit.tsv")"
audit_code=0
if (( sql_code != 0 || rows != 28 )); then audit_code=1; fi
if ! awk -F '\t' 'NF!=3 || $2!=$3 {bad=1} END{exit bad?1:0}' "$out/audit.tsv"; then audit_code=1; fi
result=CORRECTO
if (( k6_code != 0 || audit_code != 0 )) || [[ ! -s "$out/k6-summary.json" ]]; then result=FALLO; fi
cat > "$out/index.html" <<HTML
<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>TicketFlow | Resultado experimental</title><style>body{font-family:system-ui;margin:2rem auto;max-width:1000px;padding:0 1rem;color:#162338;background:#f4f6f9}section{background:white;border:1px solid #dce1e8;border-radius:12px;padding:1.2rem;margin:1rem 0}table{width:100%;border-collapse:collapse}th,td{text-align:left;padding:.6rem;border-bottom:1px solid #e8ebef}th{background:#e8edf4}b.ok{color:#087d41}b.bad{color:#b42318}a{color:#205ca3}.meta{color:#475569}</style></head><body><h1>TicketFlow | Bateria experimental</h1><p class="meta">$stamp · $VUS compradores · $STOCK plazas limitadas</p><section><h2>Resultado: $result</h2><p>Codigo k6: $k6_code · auditoria MySQL: $audit_code (0 = correcto)</p><p><a href="k6-dashboard.html">Informe visual de k6 (si se genero)</a> · <a href="k6-summary.json">Resumen JSON</a> · <a href="k6.log">Log</a> · <a href="audit.tsv">Auditoria TSV</a></p><p>Los rechazos esperados de negocio no son fallos tecnicos. La auditoria compara el estado persistido, sin modificarlo.</p></section><section><h2>Comprobaciones de persistencia</h2><table><thead><tr><th>Comprobacion</th><th>Esperado</th><th>Real</th><th>Estado</th></tr></thead><tbody>
HTML
awk -F '\t' 'NF==3 {cls=($2==$3?"ok":"bad"); status=($2==$3?"OK":"FALLO");printf "<tr><td>%s</td><td>%s</td><td>%s</td><td><b class=\"%s\">%s</b></td></tr>\n",$1,$2,$3,cls,status}' "$out/audit.tsv" >> "$out/index.html"
printf '</tbody></table><p>Filas recibidas: %s/28. Si falta alguna, la auditoria no es valida.</p></section></body></html>\n' "$rows" >> "$out/index.html"
printf 'fin_utc=%s\nk6_exit=%s\naudit_exit=%s\nresultado=%s\n' "$(date -u +%FT%TZ)" "$k6_code" "$audit_code" "$result" >> "$out/experiment.txt"
echo "Resultado $result. Abre performance-results/$stamp/index.html en Windows."
if [[ "$result" != CORRECTO ]]; then exit 1; fi
