export type EventStatus = 'BORRADOR' | 'PUBLICADO' | 'CANCELADO' | 'FINALIZADO';
export interface StatisticsFilter {
  desde: string; hasta: string; eventoId: string; organizadorId: string; estado: string;
}
export interface EventOption { id: number; titulo: string; organizadorId: number; organizador: string; estado: EventStatus; }
export interface SalesMetrics {
  compras: number; entradasVendidas: number; ingresosSimulados: number;
  reventas: number; volumenReventa: number; transferencias: number; validaciones: number;
}
export interface StatisticsSummary extends SalesMetrics {
  eventos: number; importeMedioCompra: number; aforo: number; ocupadas: number; ocupacion: number | null;
}
export interface StatisticsPeriod {
  desde: string; hasta: string; compras: number; entradasVendidas: number; ingresosSimulados: number; usuariosRegistrados: number;
}
export interface EventStatistics extends SalesMetrics {
  id: number; titulo: string; organizador: string; estado: EventStatus; fechaInicio: string;
  aforo: number | null; ocupadas: number; ocupacion: number | null;
}
export interface StatisticsReport {
  desde: string; hasta: string; zonaHoraria: string; resumen: StatisticsSummary;
  evolucion: StatisticsPeriod[]; eventos: EventStatistics[];
  usuarios: { total: number; nuevos: number; porRol: {rol: string; cantidad: number}[] };
}
