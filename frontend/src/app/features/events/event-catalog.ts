import { ListPage, ListPageControls } from '../../core/ui/list-page';
import { feedbackSignal } from '../../core/ui/feedback';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { EventItem } from '../../core/models/event.model';
import { diaEvento, esFuturo, fechaLocal, mesEvento, resumenError } from '../../core/models/event-format';
import { EventsService } from '../../core/services/events.service';

@Component({
  selector: 'app-event-catalog',
  imports: [ListPageControls, FormsModule, RouterLink],
  templateUrl: './event-catalog.html',
  styleUrl: './event-catalog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EventCatalog implements OnInit {
  private readonly api = inject(EventsService);
  private readonly destroyRef = inject(DestroyRef);
  readonly eventos = signal<EventItem[]>([]);
  readonly cargando = signal(true);
  readonly error = feedbackSignal<string | null>(null, 'error');
  readonly page = new ListPage(this.eventos,9);
  readonly cantidadProximos = computed(() => this.eventos().filter(evento => esFuturo(evento.fechaInicio)).length);

  // Campos que modifica el usuario, separados de los filtros de la última petición.
  titulo = '';
  ubicacion = '';
  private peticionActual = 0;

  readonly dia = diaEvento;
  readonly mes = mesEvento;
  readonly esFuturo = esFuturo;

  ngOnInit(): void { this.cargar(); }

  buscar(): void { this.cargar(); }

  limpiar(): void {
    this.titulo = '';
    this.ubicacion = '';
    this.cargar();
  }

  reintentar(): void { this.cargar(); }

  private cargar(): void {
    this.page.reset();
    const peticion = ++this.peticionActual;
    this.cargando.set(true);
    this.error.set(null);
    this.api.listar({ titulo: this.titulo, ubicacion: this.ubicacion })
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: eventos => {
        if (peticion !== this.peticionActual) return;
        // Primero los próximos por fecha ascendente y después los pasados.
        this.eventos.set([...eventos].sort((a, b) => {
          const futuroA = esFuturo(a.fechaInicio);
          const futuroB = esFuturo(b.fechaInicio);
          if (futuroA !== futuroB) return futuroA ? -1 : 1;
          return futuroA
            ? fechaLocal(a.fechaInicio).getTime() - fechaLocal(b.fechaInicio).getTime()
            : fechaLocal(b.fechaInicio).getTime() - fechaLocal(a.fechaInicio).getTime();
        }));
        this.cargando.set(false);
      },
      error: error => {
        if (peticion !== this.peticionActual) return;
        this.error.set(resumenError(error));
        this.cargando.set(false);
      },
    });
  }
}
