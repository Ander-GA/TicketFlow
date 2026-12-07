import { feedbackSignal } from '../../core/ui/feedback';
import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { OrganizerEventsService } from '../../core/services/organizer-events.service';
import { SessionStore } from '../../core/auth/session.store';
import { apiErrorMessage } from '../../core/models/api-errors';
import type { EventItem } from '../../core/models/event.model';

@Component({
  selector: 'app-assigned-events',
  imports: [DatePipe, RouterLink],
  templateUrl: './assigned-events.html',
  styleUrl: './assigned-events.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AssignedEvents {
  private readonly api = inject(OrganizerEventsService);
  private readonly destroy = inject(DestroyRef);
  private readonly router = inject(Router);
  readonly session = inject(SessionStore);
  readonly events = signal<EventItem[]>([]);
  readonly selected = signal<EventItem | null>(null);
  readonly loading = signal(true);
  readonly error = feedbackSignal<string>('', 'error');
  readonly ordered = computed(() => [...this.events()].sort((a,b) => a.fechaInicio.localeCompare(b.fechaInicio)));
  constructor() { this.load(); }
  load() {
    this.loading.set(true); this.error.set('');
    this.api.validatorEvents().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: events => { this.events.set(events); this.loading.set(false);
        if (this.selected()) this.selected.set(events.find(e => e.id === this.selected()?.id) ?? null);
      },
      error: e => { this.loading.set(false); this.events.set([]); this.selected.set(null); this.error.set(apiErrorMessage(e));
        if (!this.session.token()) void this.router.navigate(['/acceso'], {queryParams: {sesionNoValida: '1'}});
      },
    });
  }
}
