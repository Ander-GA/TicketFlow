import { AfterViewInit, Directive, ElementRef, inject, OnDestroy, output } from '@angular/core';

/** Native modal: top layer, inert background, focus management and Escape. */
@Directive({selector: 'dialog[tfModal]', host: {'(cancel)': 'cancel($event)'}})
export class ModalDirective implements AfterViewInit, OnDestroy {
  private readonly dialog = inject<ElementRef<HTMLDialogElement>>(ElementRef).nativeElement;
  readonly dismissed = output<void>();
  ngAfterViewInit(): void { this.dialog.showModal(); }
  cancel(event: Event): void { event.preventDefault(); this.dismissed.emit(); }
  ngOnDestroy(): void { if (this.dialog.open) this.dialog.close(); }
}
