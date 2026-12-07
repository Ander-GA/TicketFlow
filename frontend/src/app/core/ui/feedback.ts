import { Injectable, inject, signal, WritableSignal } from '@angular/core';

export interface Toast { id: number; kind: 'error' | 'success'; text: string; }

@Injectable({providedIn: 'root'})
export class Feedback {
  readonly notices = signal<Toast[]>([]);
  private next = 0;
  private timers = new Map<number, ReturnType<typeof setTimeout>>();
  show(kind: Toast['kind'], text: string): void {
    if (!text) return;
    // One visible message avoids covering the mobile controls. A new result supersedes the previous notice.
    for (const old of this.notices()) this.dismiss(old.id);
    const id = ++this.next;
    this.notices.update(xs => [...xs, {id, kind, text}]);
    // Errors remain until explicitly dismissed; successes fade automatically.
    if (kind === 'success') this.timers.set(id, setTimeout(() => this.dismiss(id), 5500));
  }
  dismiss(id: number): void {
    clearTimeout(this.timers.get(id)); this.timers.delete(id);
    this.notices.update(xs => xs.filter(n => n.id !== id));
  }
}

/** Retains inline messages and also surfaces a new nonempty value at the viewport. */
export function feedbackSignal<T extends string | null>(initial: T, kind: Toast['kind']): WritableSignal<T> {
  const feedback = inject(Feedback);
  const value = signal(initial);
  const set = value.set.bind(value);
  value.set = (next: T) => { set(next); if (next) feedback.show(kind, next); };
  value.update = fn => value.set(fn(value()));
  return value;
}
