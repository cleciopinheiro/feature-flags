import { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';

export const routes: Routes = [
  {
    path: 'login',
    title: 'Sign in · Feature Flags',
    loadComponent: () => import('./pages/login/login').then((m) => m.LoginPage),
  },
  {
    path: '',
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'flags' },
      {
        path: 'flags',
        title: 'Flags · Feature Flags',
        loadComponent: () => import('./pages/flag-list/flag-list').then((m) => m.FlagListPage),
      },
      {
        path: 'flags/:key',
        title: 'Flag · Feature Flags',
        loadComponent: () =>
          import('./pages/flag-detail/flag-detail').then((m) => m.FlagDetailPage),
      },
      {
        path: 'playground',
        title: 'Playground · Feature Flags',
        loadComponent: () => import('./pages/playground/playground').then((m) => m.PlaygroundPage),
      },
      {
        path: 'audit',
        title: 'Audit log · Feature Flags',
        loadComponent: () => import('./pages/audit/audit').then((m) => m.AuditPage),
      },
      {
        path: 'environments',
        title: 'Environments · Feature Flags',
        loadComponent: () =>
          import('./pages/environments/environments').then((m) => m.EnvironmentsPage),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
