import { ChangeDetectionStrategy, Component, inject, effect, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { BuyerService } from './core/services/buyer.service';
import { TicketMovement } from './core/models/buyer.model';
import { Feedback } from './core/ui/feedback';
import { SessionStore } from './core/auth/session.store';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  styleUrl: './app.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {'(submit)': 'invalidSubmit($event)'},
})
export class App {
  private readonly router = inject(Router);
  readonly session = inject(SessionStore);
  readonly feedback = inject(Feedback);
  readonly canBuy = () => ['COMPRADOR', 'ORGANIZADOR'].includes(this.session.jwtRole() ?? '');
  private readonly buyer = inject(BuyerService);
  readonly transfers = signal<TicketMovement[]>([]);
  constructor(){
    effect(onCleanup=>{
      const token=this.session.token();const role=this.session.jwtRole();
      this.transfers.set([]);
      if(token && (role==='COMPRADOR'||role==='ORGANIZADOR')){
        const sub=this.buyer.notifications().subscribe({next:xs=>this.transfers.set(xs),error:()=>{}});
        onCleanup(()=>sub.unsubscribe());
      }
    });
  }
  acknowledge(id:number){
    this.buyer.readNotification(id).subscribe({next:()=>this.transfers.update(xs=>xs.filter(x=>x.id!==id)),error:()=>this.feedback.show('error','No se pudo marcar la notificación.')});
  }
  readonly year = new Date().getFullYear();

  invalidSubmit(event: Event): void {
    const form = event.target;
    if (!(form instanceof HTMLFormElement) || form.closest('app-event-workspace')) return;
    // Angular's form handler runs before the bubbling event reaches the shell.
    if (!form.classList.contains('ng-invalid')) return;
    this.feedback.show('error', 'Revisa los campos señalados del formulario.');
    const first = form.querySelector<HTMLElement>('input.ng-invalid, textarea.ng-invalid, select.ng-invalid');
    if (first) { first.focus({preventScroll:true}); first.scrollIntoView({block:'center'}); }
  }

  salir(): void {
    this.session.clear();
    void this.router.navigate(['/eventos']);
  }
}
