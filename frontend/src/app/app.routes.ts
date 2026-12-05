import type { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'eventos' },
  {
    path: 'eventos',
    title: 'Descubre eventos | TicketFlow',
    loadComponent: () => import('./features/events/event-catalog').then(m => m.EventCatalog),
  },
  {
    path: 'eventos/:id',
    title: 'Detalle del evento | TicketFlow',
    loadComponent: () => import('./features/events/event-detail').then(m => m.EventDetail),
  },
  { path: '**', redirectTo: 'eventos' },
];
