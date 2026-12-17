-- Cuenta de SOLO LECTURA para el runner. Credencial ficticia, no reutilizar fuera del laboratorio.
CREATE USER IF NOT EXISTS 'perf_audit'@'%' IDENTIFIED BY 'perf-audit-only-2026';
GRANT SELECT ON ticketflow_perf.* TO 'perf_audit'@'%';
