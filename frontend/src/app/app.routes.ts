import { inject } from '@angular/core';
import { Router, type Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { roleGuard } from './core/auth/role.guard';
import { nonValidatorGuard } from './core/auth/validator-shell.guard';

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
    path: 'eventos', canActivate: [nonValidatorGuard], title: 'Descubre eventos | TicketFlow',
    loadComponent: () => import('./features/events/event-catalog').then(m => m.EventCatalog),
  },
  {
    path: 'eventos/:id', canActivate: [nonValidatorGuard], title: 'Detalle del evento | TicketFlow',
    loadComponent: () => import('./features/events/event-detail').then(m => m.EventDetail),
  },
  {
    path: 'acceso', title: 'Iniciar sesión | TicketFlow',
    loadComponent: () => import('./features/auth/login').then(m => m.Login),
  },
  {
    path: 'registro', canActivate: [nonValidatorGuard], title: 'Crear cuenta | TicketFlow',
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
    path: 'admin/estadisticas', title: 'Estadísticas | Administración TicketFlow',
    canActivate: [roleGuard(['ADMIN'])],
    loadComponent: () => import('./features/admin/statistics').then(m => m.StatisticsPage),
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
  {
    path: 'organizador/eventos', title: 'Mis eventos | TicketFlow',
    canActivate: [roleGuard(['ORGANIZADOR'])],
    loadComponent: () => import('./features/organizer/event-workspace').then(m => m.EventWorkspace),
  },
  {
    path: 'validador/eventos', title: 'Control de acceso | TicketFlow',
    canActivate: [roleGuard(['VALIDADOR'])],
    loadComponent: () => import('./features/validator/assigned-events').then(m => m.AssignedEvents),
  },
  {
    path: 'mis-entradas', title: 'Mis entradas | TicketFlow',
    canActivate: [roleGuard(['COMPRADOR', 'ORGANIZADOR'])],
    loadComponent: () => import('./features/buyer/wallet').then(m => m.Wallet),
  },
  {path: '**', redirectTo: 'eventos'},
];
