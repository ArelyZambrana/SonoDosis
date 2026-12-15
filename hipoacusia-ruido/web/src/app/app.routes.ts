import { Routes } from '@angular/router';
import { adminGuard, authGuard, sessionGuard } from './core/http';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./pages/login').then((m) => m.Login) },
  { path: 'cambiar-password', canActivate: [sessionGuard], loadComponent: () => import('./pages/cambiar-password').then((m) => m.CambiarPassword) },
  { path: 'reporte', canActivate: [authGuard], loadComponent: () => import('./pages/reporte').then((m) => m.Reporte) },
  { path: 'trabajadores', canActivate: [authGuard], loadComponent: () => import('./pages/trabajadores').then((m) => m.Trabajadores) },
  { path: 'trabajadores/:org/:id', canActivate: [authGuard], loadComponent: () => import('./pages/trabajador').then((m) => m.Trabajador) },
  { path: 'admin', canActivate: [adminGuard], loadComponent: () => import('./pages/admin').then((m) => m.Admin) },
  { path: '', pathMatch: 'full', redirectTo: 'reporte' },
  { path: '**', redirectTo: 'reporte' },
];
