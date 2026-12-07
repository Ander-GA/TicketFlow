import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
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
