import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { StatisticsPage,csvCell } from './statistics';
import type { StatisticsReport,EventStatistics } from '../../core/models/statistics.model';

const base='/api/v1/admin/estadisticas';
const row=(id:number,titulo:string,entradasVendidas:number):EventStatistics=>({
  id,titulo,organizador:'Organizador',estado:'PUBLICADO',fechaInicio:'2026-12-01T10:00:00',aforo:20,ocupadas:5,ocupacion:25,
  compras:1,entradasVendidas,ingresosSimulados:50,reventas:1,volumenReventa:10,transferencias:0,validaciones:1
});
const report:StatisticsReport={desde:'2026-11-18',hasta:'2026-12-17',zonaHoraria:'Europe/Madrid',
  resumen:{eventos:2,compras:2,entradasVendidas:9,ingresosSimulados:100,importeMedioCompra:50,
    reventas:2,volumenReventa:20,transferencias:0,validaciones:2,aforo:40,ocupadas:10,ocupacion:25},
  evolucion:[{desde:'2026-12-01',hasta:'2026-12-07',compras:2,entradasVendidas:9,ingresosSimulados:100,usuariosRegistrados:1}],
  eventos:[row(1,'Festival',4),row(2,'Concierto',5)],usuarios:{total:3,nuevos:1,porRol:[{rol:'COMPRADOR',cantidad:3}]}};

describe('StatisticsPage',()=>{
  let http:HttpTestingController;
  beforeEach(()=>{TestBed.configureTestingModule({imports:[StatisticsPage],providers:[provideHttpClient(),provideHttpClientTesting()]});http=TestBed.inject(HttpTestingController);});
  afterEach(()=>http.verify());
  function create(){
    const f=TestBed.createComponent(StatisticsPage);
    http.expectOne(base+'/opciones').flush([{id:1,titulo:'Festival',organizadorId:1,organizador:'Organizador',estado:'PUBLICADO'},{id:2,titulo:'Concierto',organizadorId:2,organizador:'Otro',estado:'FINALIZADO'}]);
    http.expectOne(x=>x.url===base).flush(report);
    f.detectChanges();return f;
  }
  it('renderiza valores y permite buscar y ordenar sin nuevas peticiones',()=>{
    const f=create(),p=f.componentInstance;
    expect(f.nativeElement.textContent).toContain('Importe original simulado');
    expect(f.nativeElement.textContent).toContain('Festival');
    expect(p.visible()[0].id).toBe(2);
    p.setSearch('festival');expect(p.visible().length).toBe(1);
    p.setSearch('');p.setOrder('nombre');expect(p.visible()[0].id).toBe(2);
    p.setMetric('ingresosSimulados');expect(p.maxSeries()).toBe(100);
  });
  it('envia filtros al backend, no aplica fechas invalidas y limpia evento incompatible',()=>{
    const f=create(),p=f.componentInstance;
    p.setFilter('eventoId','1');p.setFilter('organizadorId','2');expect(p.filters().eventoId).toBe('');
    p.setFilter('desde','2026-12-18');p.setFilter('hasta','2026-12-01');p.load();
    expect(p.rangeError()).not.toBe('');
    p.setFilter('desde','2026-12-01');p.setFilter('hasta','2026-12-18');p.setFilter('estado','FINALIZADO');p.load();
    const req=http.expectOne(x=>x.url===base&&x.params.get('organizadorId')==='2'&&x.params.get('estado')==='FINALIZADO');
    expect(req.request.params.get('desde')).toBe('2026-12-01');req.flush(report);
    expect(p.pending()).toBe(false);
  });
  it('conserva informe anterior si falla la API',()=>{
    const f=create(),p=f.componentInstance;p.load();
    http.expectOne(x=>x.url===base).flush({}, {status:500,statusText:'Error'});
    expect(p.report()).toEqual(report);expect(p.error()).not.toBe('');expect(p.loading()).toBe(false);
  });
  it('escapa formulas y comillas del CSV',()=>{
    expect(csvCell('=1+2')).toBe('"\'=1+2"');
    expect(csvCell('a"b')).toBe('"a""b"');
    expect(csvCell(25)).toBe('"25"');
  });
});
