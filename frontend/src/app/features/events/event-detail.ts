import { ListPage, ListPageControls } from '../../core/ui/list-page';
import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, EMPTY, forkJoin, map, of, switchMap } from 'rxjs';
import { EventItem, TicketAvailability, TicketType, TicketWithAvailability } from '../../core/models/event.model';
import { esFuturo, euros, fechaLarga, resumenError } from '../../core/models/event-format';
import { ModalDirective } from '../../core/ui/modal.directive';
import { ResaleGroup } from '../../core/models/buyer.model';
import { BuyerService } from '../../core/services/buyer.service';
import { SessionStore } from '../../core/auth/session.store';
import { apiErrorMessage } from '../../core/models/api-errors';
import { Feedback } from '../../core/ui/feedback';
import { EventsService } from '../../core/services/events.service';

@Component({
  selector: 'app-event-detail',
  imports: [ListPageControls, RouterLink, ModalDirective],
  templateUrl: './event-detail.html',
  styleUrl: './event-detail.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EventDetail {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(EventsService);
  private readonly buyer = inject(BuyerService);
  private readonly router = inject(Router);
  private readonly session = inject(SessionStore);
  private readonly feedback = inject(Feedback);
  readonly authenticated = this.session.authenticated;
  readonly canBuy = computed(() => ['COMPRADOR','ORGANIZADOR'].includes(this.session.jwtRole() ?? ''));
  readonly tab = signal<'original'|'reventa'>('original');
  readonly groups = signal<ResaleGroup[]>([]);
  readonly marketError = signal('');
  readonly typeFilter = signal('');
  readonly priceFilter = signal('');
  readonly resaleTypes = signal<{id:number;nombre:string}[]>([]);
  readonly types = computed(()=>Array.from(new Map<number,string>([
    ...this.modalidades().map(x=>[x.tipo.id,x.tipo.nombre] as [number,string]),
    ...this.resaleTypes().map(x=>[x.id,x.nombre] as [number,string]),
    ...this.groups().map(g=>[g.tipoEntradaId,g.nombreTipoEntrada] as [number,string]),
  ]).entries()));
  readonly minPrice = signal('');
  readonly minQuantity = signal('1');
  readonly resaleSort = signal('price-asc');
  readonly filtered = computed(()=>this.groups().filter(g=>(!this.typeFilter()||String(g.tipoEntradaId)===this.typeFilter())&&
    (!this.priceFilter()||g.precio<=Number(this.priceFilter()))&&(!this.minPrice()||g.precio>=Number(this.minPrice()))&&g.cantidad>=Number(this.minQuantity()||1))
    .sort((a,b)=>this.resaleSort()==='price-desc'?b.precio-a.precio:this.resaleSort()==='quantity'?b.cantidad-a.cantidad||a.precio-b.precio:a.precio-b.precio));
  readonly resalePage = new ListPage(this.filtered);
  clearResaleFilters(){this.resalePage.reset();this.typeFilter.set('');this.priceFilter.set('');this.minPrice.set('');this.minQuantity.set('1');this.resaleSort.set('price-asc');}
  readonly resaleQuantities = signal<Record<string,number>>({});
  readonly offer = signal<{reserva:number; tipo:number; precio:number}|null>(null);
  readonly buyDialog = signal<ResaleGroup|null>(null);
  readonly buying = signal(false);
  groupKey(g:ResaleGroup){return g.tipoEntradaId+':'+g.precio;}
  resaleQuantity(g:ResaleGroup){return Math.min(g.cantidad,this.resaleQuantities()[this.groupKey(g)]??1);}
  changeResale(g:ResaleGroup,d:number){this.resaleQuantities.update(q=>({...q,[this.groupKey(g)]:Math.max(1,Math.min(10,g.cantidad,this.resaleQuantity(g)+d))}));}
  loadMarket(){
    const id=this.evento()?.id;if(!id)return;
    this.marketError.set('');
    this.buyer.resaleTypes(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:types=>{if(this.evento()?.id===id)this.resaleTypes.set(types);},error:()=>{}});
    this.buyer.market(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:g=>{if(this.evento()?.id===id)this.groups.set(g);},error:e=>this.marketError.set(apiErrorMessage(e))});
  }
  continueOriginal(){const o=this.offer();this.offer.set(null);if(o)void this.router.navigate(['/mis-entradas'],{queryParams:{reserva:o.reserva}});}
  seeResale(){const o=this.offer();if(!o)return;this.offer.set(null);this.tab.set('reventa');this.clearResaleFilters();this.typeFilter.set(String(o.tipo));this.priceFilter.set(String(o.precio));this.loadMarket();}
  purchaseResale(){
    const g=this.buyDialog(), e=this.evento();if(!g||!e||this.buying())return;
    this.buying.set(true);
    this.buyer.buyResale(e.id,g.tipoEntradaId,g.precio,this.resaleQuantity(g)).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next:()=>{this.buying.set(false);this.buyDialog.set(null);this.feedback.show('success','Compra de reventa confirmada. Consulta tus entradas.');void this.router.navigate(['/mis-entradas']);},
      error:err=>{this.buying.set(false);this.buyDialog.set(null);this.feedback.show('error',apiErrorMessage(err));this.loadMarket();}
    });
  }
  readonly reserving = signal<number | null>(null);
  readonly quantities = signal<Record<number, number>>({});
  quantity(id: number) { return this.quantities()[id] ?? 1; }
  maxQuantity(item: TicketWithAvailability) { return Math.min(10, item.disponibilidad?.plazasDisponibles ?? 0); }
  changeQuantity(item: TicketWithAvailability, delta: number) {
    this.quantities.update(q => ({...q, [item.tipo.id]: Math.max(1, Math.min(this.maxQuantity(item), this.quantity(item.tipo.id) + delta))}));
  }
  reserve(item: TicketWithAvailability): void {
    const event = this.evento();
    if (!event || this.reserving() !== null || this.estadoVenta(item.tipo, item.disponibilidad) !== 'Disponibles') return;
    if (!this.authenticated()) {
      void this.router.navigate(['/acceso'], {queryParams: {returnUrl: '/eventos/' + event.id}}); return;
    }
    const quantity = this.quantity(item.tipo.id);
    if (!this.canBuy() || quantity < 1 || quantity > this.maxQuantity(item)) return;
    this.reserving.set(item.tipo.id);
    this.buyer.reserve(event.id, item.tipo.id, quantity).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: r => { this.feedback.show('success','Reserva creada. Revisa el plazo antes de confirmar.');
        this.buyer.market(event.id).pipe(catchError(()=>of([] as ResaleGroup[])),takeUntilDestroyed(this.destroyRef)).subscribe(groups=>{
          this.reserving.set(null);this.groups.set(groups);
          if(r.estado==='ACTIVA' && groups.some(g=>g.tipoEntradaId===item.tipo.id && g.precio<=r.precioUnitario))this.offer.set({reserva:r.id,tipo:item.tipo.id,precio:r.precioUnitario});
          else void this.router.navigate(['/mis-entradas'],{queryParams:{reserva:r.id}});
        }); },
      error: err => {
        this.reserving.set(null);
        this.feedback.show('error', apiErrorMessage(err) + ' Puedes reintentar o consultar Mis entradas.');
        this.api.disponibilidad(event.id, item.tipo.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: disponibilidad => { if(this.evento()?.id === event.id) this.modalidades.update(xs => xs.map(x => x.tipo.id === item.tipo.id ? {...x, disponibilidad} : x)); },
          error: () => {},
        });
      },
    });
  }
  private readonly destroyRef = inject(DestroyRef);
  readonly evento = signal<EventItem | null>(null);
  readonly modalidades = signal<TicketWithAvailability[]>([]);
  readonly originalPage = new ListPage(this.modalidades);
  readonly cargando = signal(true);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly fechaLarga = fechaLarga;
  readonly euros = euros;
  readonly esFuturo = esFuturo;
  readonly mapa = computed(() => {
    const e = this.evento();
    return e ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${e.direccion}, ${e.ubicacion}`)}` : '';
  });

  constructor() {
    this.route.paramMap.pipe(
      switchMap(params => {
        const id = Number(params.get('id'));
        this.cargando.set(true);
        this.error.set(null);
        this.evento.set(null);
        this.modalidades.set([]);
        this.resaleTypes.set([]);this.resalePage.reset();this.originalPage.reset();
        this.groups.set([]);
        this.quantities.set({});
        if (!Number.isSafeInteger(id) || id <= 0) {
          this.error.set('Identificador de evento no válido.');
          this.cargando.set(false);
          return EMPTY;
        }
        return forkJoin({ evento: this.api.obtener(id), tipos: this.api.listarTipos(id) }).pipe(
          switchMap(({ evento, tipos }) => {
            if (!tipos.length) return of({ evento, modalidades: [] as TicketWithAvailability[] });
            return forkJoin(tipos.map(tipo =>
              this.api.disponibilidad(id, tipo.id).pipe(
                map(disponibilidad => ({ tipo, disponibilidad })),
                // Un fallo de disponibilidad no debe ocultar todo el evento.
                catchError(() => of({ tipo, disponibilidad: null })),
              )
            )).pipe(map(modalidades => ({ evento, modalidades })));
          }),
          catchError(error => {
            this.error.set(resumenError(error));
            this.cargando.set(false);
            return EMPTY;
          }),
        );
      }),
      takeUntilDestroyed(),
    ).subscribe({
      next: ({ evento, modalidades }) => {
        this.evento.set(evento);
        this.modalidades.set(modalidades);
        this.cargando.set(false);
        this.tab.set('original');this.clearResaleFilters();this.loadMarket();
      },
    });
  }

  estadoVenta(tipo: TicketType, disponibilidad: TicketAvailability | null): string {
    const evento = this.evento();
    if (!evento || !esFuturo(evento.fechaInicio)) return 'Evento pasado';
    if (!disponibilidad) return 'Disponibilidad no confirmada';
    if (tipo.fechaInicioVentaEfectiva && new Date(tipo.fechaInicioVentaEfectiva).getTime() > Date.now()) {
      return 'Venta próximamente';
    }
    if (!disponibilidad.ventaAbierta) return 'Venta no disponible';
    if (disponibilidad.plazasDisponibles <= 0) return 'Agotadas';
    return 'Disponibles';
  }
}
