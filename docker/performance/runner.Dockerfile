# k6 es un binario Go independiente; MySQL aporta el cliente de auditoria.
FROM grafana/k6:1.8.3 AS k6
FROM mysql:8.0.46
COPY --from=k6 /usr/bin/k6 /usr/local/bin/k6
COPY docker/performance/run.sh docker/performance/suite.js docker/performance/audit.sql /suite/
RUN chmod +x /suite/run.sh && k6 version
ENTRYPOINT ["/bin/bash", "/suite/run.sh"]
