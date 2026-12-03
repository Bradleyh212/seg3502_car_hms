import type { Routes } from '@angular/router';

export const routes: Routes = [
  { path: 'connexion', title: 'Connexion · Cairn', loadComponent: () => import('./account/login').then(m => m.Login) },
];
