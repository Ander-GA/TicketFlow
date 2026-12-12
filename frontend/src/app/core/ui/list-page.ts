import { ChangeDetectionStrategy, Component, computed, input, output, signal, Signal } from '@angular/core';

/** Client-side pagination of an already authorized, filtered collection. */
export class ListPage<T> {
  readonly requested = signal(1);
  readonly pages = computed(() => Math.max(1, Math.ceil(this.items().length / this.size)));
  readonly page = computed(() => Math.min(this.pages(), this.requested()));
  readonly visible = computed(() => this.items().slice((this.page()-1)*this.size, this.page()*this.size));
  constructor(readonly items: Signal<readonly T[]>, readonly size = 10) {}
  reset() { this.requested.set(1); }
  go(page: number) { this.requested.set(Math.max(1, Math.min(this.pages(), page))); }
}

@Component({
  selector: 'tf-list-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (total() > 0) {
      <nav class="tf-pagination" aria-label="Paginación">
        <span>{{ (page()-1)*size()+1 }}–{{ end() }} de {{ total() }}</span>
        @if (pages()>1) {
          <button type="button" class="button button--ghost" [disabled]="page()===1" (click)="move.emit(page()-1)">Anterior</button>
          <span>Página {{ page() }}/{{ pages() }}</span>
          <button type="button" class="button button--ghost" [disabled]="page()>=pages()" (click)="move.emit(page()+1)">Siguiente</button>
        }
      </nav>
    }
  `
})
export class ListPageControls {
  readonly total = input.required<number>();
  readonly page = input.required<number>();
  readonly pages = input.required<number>();
  readonly size = input(10);
  readonly move = output<number>();
  readonly end = computed(() => Math.min(this.total(),this.page()*this.size()));
}
