import { ChangeDetectionStrategy, Component, DestroyRef, LOCALE_ID, computed, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe, DecimalPipe, registerLocaleData } from '@angular/common';
import localeEs from '@angular/common/locales/es';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import type { Subscription } from 'rxjs';
import { StatisticsService } from '../../core/services/statistics.service';
import type { EventOption, EventStatistics, StatisticsFilter, StatisticsPeriod, StatisticsReport } from '../../core/models/statistics.model';
import { apiErrorMessage } from '../../core/models/api-errors';
import { ListPage, ListPageControls } from '../../core/ui/list-page';

registerLocaleData(localeEs);

type Metric = 'entradasVendidas'|'ingresosSimulados'|'compras'|'usuariosRegistrados';
type Order = 'ventas'|'ingresos'|'ocupacion'|'validaciones'|'nombre'|'fecha';
const blank = ():StatisticsFilter => ({desde:'',hasta:'',eventoId:'',organizadorId:'',estado:''});

function dateInMadrid(now:Date):string {
  const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Europe/Madrid',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(now);
  return ['year','month','day'].map(k=>parts.find(p=>p.type===k)?.value).join('-');
}
function daysBefore(date:string,days:number):string {
  const d=new Date(date+'T00:00:00Z');d.setUTCDate(d.getUTCDate()-days);return d.toISOString().slice(0,10);
}
// Impide que nombres introducidos por usuarios se interpreten como fórmulas en una hoja de cálculo.
export function csvCell(value:string|number|null):string {
  if(value===null)return '';
  const v=String(value);
  return '"'+(typeof value==='string' && /^[\s]*[=+\-@\t\r\n]/.test(v)?"'"+v:v).replace(/"/g,'""')+'"';
}

@Component({
  selector:'app-statistics', providers:[{provide:LOCALE_ID,useValue:'es'}], imports:[CurrencyPipe,DatePipe,DecimalPipe,ListPageControls],
  templateUrl:'./statistics.html',styleUrl:'./statistics.scss',changeDetection:ChangeDetectionStrategy.OnPush
})
export class StatisticsPage {
  private readonly api=inject(StatisticsService);
  private readonly destroy=inject(DestroyRef);
  private request?:Subscription;
  readonly filters=signal<StatisticsFilter>(blank());
  readonly applied=signal<StatisticsFilter>(blank());
  readonly options=signal<EventOption[]>([]);
  readonly loading=signal(true);
  readonly optionsError=signal('');
  readonly error=signal('');
  readonly report=signal<StatisticsReport|null>(null);
  readonly preset=signal(30);
  readonly metric=signal<Metric>('entradasVendidas');
  readonly search=signal('');
  readonly order=signal<Order>('ventas');
  readonly states=['BORRADOR','PUBLICADO','CANCELADO','FINALIZADO'];
  readonly organizers=computed(()=>Array.from(new Map(this.options().map(x=>[x.organizadorId,x.organizador])).entries())
    .sort((a,b)=>a[1].localeCompare(b[1],'es')));
  readonly eventOptions=computed(()=>this.options().filter(e=>
    (!this.filters().organizadorId||String(e.organizadorId)===this.filters().organizadorId)
    &&(!this.filters().estado||e.estado===this.filters().estado)));
  readonly appliedLabel=computed(()=>{
    const f=this.applied();
    const event=this.options().find(e=>String(e.id)===f.eventoId);
    const organizer=this.organizers().find(o=>String(o[0])===f.organizadorId);
    return [f.eventoId?(event?.titulo??'Evento '+f.eventoId):'Todos los eventos',
      f.organizadorId?(organizer?.[1]??'Organizador '+f.organizadorId):'Todos los organizadores',
      f.estado||'Todos los estados'].join(' · ');
  });
  readonly pending=computed(()=>JSON.stringify(this.filters())!==JSON.stringify(this.applied()));
  readonly rangeError=computed(()=>{
    const {desde,hasta}=this.filters();
    if(!desde||!hasta)return 'Selecciona ambas fechas.';
    const days=(Date.parse(hasta)-Date.parse(desde))/86400000+1;
    return !Number.isFinite(days)||days<1||days>366?'El periodo debe tener entre 1 y 366 días.':'';
  });
  readonly visible=computed(()=>{
    const q=this.search().trim().toLocaleLowerCase('es');
    return [...(this.report()?.eventos??[])].filter(x=>[x.titulo,x.organizador,x.estado].join(' ').toLocaleLowerCase('es').includes(q))
      .sort((a,b)=>this.compare(a,b)||a.id-b.id);
  });
  readonly page=new ListPage(this.visible,10);
  readonly top=computed(()=>[...(this.report()?.eventos??[])].filter(x=>x.entradasVendidas>0)
    .sort((a,b)=>b.entradasVendidas-a.entradasVendidas||a.id-b.id).slice(0,5));
  readonly maxTop=computed(()=>Math.max(1,...this.top().map(e=>e.entradasVendidas)));
  readonly maxSeries=computed(()=>Math.max(0,...(this.report()?.evolucion??[]).map(x=>x[this.metric()])));
  readonly metricLabel=computed(()=>({entradasVendidas:'Entradas vendidas',ingresosSimulados:'Importe original simulado',compras:'Compras confirmadas',usuariosRegistrados:'Altas de usuarios (global)'}[this.metric()]));

  constructor(){this.loadOptions();this.setPreset(30);this.load();}
  loadOptions(){
    this.optionsError.set('');
    this.api.options().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:x=>this.options.set(x),error:e=>this.optionsError.set(apiErrorMessage(e))});
  }
  setPreset(days:number) {
    const today=dateInMadrid(new Date());
    this.preset.set(days);this.filters.update(f=>({...f,desde:daysBefore(today,days-1),hasta:today}));
  }
  setFilter(key:keyof StatisticsFilter,value:string){
    this.filters.update(f=>({...f,[key]:value}));
    if(key==='desde'||key==='hasta')this.preset.set(0);
    if((key==='organizadorId'||key==='estado')&&this.filters().eventoId&&!this.eventOptions().some(x=>String(x.id)===this.filters().eventoId))
      this.filters.update(f=>({...f,eventoId:''}));
  }
  clear(){
    this.filters.set(blank());this.setPreset(30);this.search.set('');this.order.set('ventas');this.page.reset();this.load();
  }
  load(){
    if(this.rangeError())return;
    this.request?.unsubscribe();this.loading.set(true);this.error.set('');
    const filter={...this.filters()};
    this.request=this.api.report(filter).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:r=>{this.report.set(r);this.applied.set(filter);this.page.reset();this.loading.set(false);},
      error:e=>{this.error.set(apiErrorMessage(e));this.loading.set(false);}
    });
  }
  setMetric(m:Metric){this.metric.set(m);}
  setSearch(v:string){this.search.set(v);this.page.reset();}
  setOrder(v:string){this.order.set(v as Order);this.page.reset();}
  percent(n:number,max:number){return max>0?Math.max(0,Math.min(100,n/max*100)):0;}
  periodLabel(p:StatisticsPeriod){return p.desde.slice(8,10)+'/'+p.desde.slice(5,7)+(p.desde===p.hasta?'':'–'+p.hasta.slice(8,10)+'/'+p.hasta.slice(5,7));}
  valueText(n:number){return new Intl.NumberFormat('es-ES',this.metric()==='ingresosSimulados'?{style:'currency',currency:'EUR'}:{maximumFractionDigits:0}).format(n);}
  private compare(a:EventStatistics,b:EventStatistics){
    switch(this.order()){
      case 'ingresos':return b.ingresosSimulados-a.ingresosSimulados;
      case 'ocupacion':return (b.ocupacion??-1)-(a.ocupacion??-1);
      case 'validaciones':return b.validaciones-a.validaciones;
      case 'nombre':return a.titulo.localeCompare(b.titulo,'es');
      case 'fecha':return b.fechaInicio.localeCompare(a.fechaInicio);
      default:return b.entradasVendidas-a.entradasVendidas;
    }
  }
  exportCsv(){
    const report=this.report();if(!report||!this.visible().length)return;
    const rows:(string|number|null)[][]=[['Evento','Organizador','Estado','Fecha de evento','Compras','Entradas vendidas','Importe original simulado EUR','Reventas','Volumen reventa EUR','Transferencias','Validaciones','Aforo','Ocupadas actuales','Ocupación actual %'],
      ...this.visible().map(e=>[e.titulo,e.organizador,e.estado,e.fechaInicio,e.compras,e.entradasVendidas,e.ingresosSimulados,e.reventas,e.volumenReventa,e.transferencias,e.validaciones,e.aforo,e.ocupadas,e.ocupacion])];
    const blob=new Blob(['\uFEFF'+rows.map(row=>row.map(csvCell).join(';')).join('\r\n')],{type:'text/csv;charset=utf-8'});
    const url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;a.download='ticketflow-'+report.desde+'-'+report.hasta+'.csv';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
  }
}
