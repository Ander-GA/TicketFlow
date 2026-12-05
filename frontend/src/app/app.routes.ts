import { inject } from '@angular/core';
import { Router, type Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { roleGuard } from './core/auth/role.guard';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    redirectTo: ({ queryParams }) => {
      const codigo = queryParams['verificarEmail'];
      if (typeof codigo !== 'string' || !codigo) return 'eventos';
      return inject(Router).createUrlTree(['/verificar-email'], { queryParams: { codigo } });
    },
  },
  {
    path: 'eventos', title: 'Descubre eventos | TicketFlow',
    loadComponent: () => import('./features/events/event-catalog').then(m => m.EventCatalog),
  },
  {
    path: 'eventos/:id', title: 'Detalle del evento | TicketFlow',
    loadComponent: () => import('./features/events/event-detail').then(m => m.EventDetail),
  },
  {
    path: 'acceso', title: 'Iniciar sesión | TicketFlow',
    loadComponent: () => import('./features/auth/login').then(m => m.Login),
  },
  {
    path: 'registro', title: 'Crear cuenta | TicketFlow',
    loadComponent: () => import('./features/auth/register').then(m => m.Register),
  },
  {
    path: 'verificar-email', title: 'Verificar correo | TicketFlow',
    loadComponent: () => import('./features/auth/verify-email').then(m => m.VerifyEmail),
  },
  {
    path: 'mi-cuenta', title: 'Mi cuenta | TicketFlow', canActivate: [authGuard],
    loadComponent: () => import('./features/account/profile').then(m => m.Profile),
  },
  {
    path: 'ser-organizador', title: 'Solicitar acceso como organizador | TicketFlow',
    canActivate: [roleGuard(['COMPRADOR', 'ORGANIZADOR'])],
    loadComponent: () => import('./features/roles/organizer-request').then(m => m.OrganizerRequestPage),
  },
  {
    path: 'admin/solicitudes', title: 'Solicitudes | Administración TicketFlow',
    canActivate: [roleGuard(['ADMIN'])],
    loadComponent: () => import('./features/admin/organizer-requests').then(m => m.OrganizerAdmin),
  },
  {
    path: 'organizador/validadores', title: 'Gestionar validadores | TicketFlow',
    canActivate: [roleGuard(['ORGANIZADOR'])],
    loadComponent: () => import('./features/organizer/validators').then(m => m.ValidatorsPage),
  },
  {
    path: 'activar-validador', title: 'Activar cuenta de validador | TicketFlow',
    loadComponent: () => import('./features/auth/validator-activation').then(m => m.ValidatorActivation),
  },
  {path: '**', redirectTo: 'eventos'},
];
