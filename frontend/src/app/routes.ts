import { Component } from '@angular/core';
import { RouterLink, type Routes } from '@angular/router';
import { roleGuard } from './core/session';

@Component({
  standalone: true,
  imports: [RouterLink],
  template: '<section class="page narrow"><h1>Accès refusé</h1><p>Votre compte ne donne pas accès à cette page.</p><a class="button" routerLink="/">Retour aux randonnées</a></section>',
})
class Forbidden {}

@Component({
  standalone: true,
  imports: [RouterLink],
  template: '<section class="page narrow"><h1>Page introuvable</h1><a class="button" routerLink="/">Retour aux randonnées</a></section>',
})
class NotFound {}

export const routes: Routes = [
  { path: '', pathMatch: 'full', title: 'Cairn · Club de randonnée', loadComponent: () => import('./hikes/browse').then(m => m.Browse) },
  { path: 'connexion', title: 'Connexion · Cairn', loadComponent: () => import('./account/login').then(m => m.Login) },
  { path: 'inscription', title: 'Créer un compte · Cairn', loadComponent: () => import('./account/register').then(m => m.Register) },
  { path: 'mes-inscriptions', title: 'Mes inscriptions · Cairn', canActivate: [roleGuard('HIKER')],
    loadComponent: () => import('./hikes/registrations').then(m => m.Registrations) },
  { path: 'profil', title: 'Mon profil · Cairn', canActivate: [roleGuard('HIKER')],
    loadComponent: () => import('./account/profile').then(m => m.Profile) },
  { path: 'randonnees/:id', title: 'Randonnée · Cairn', canActivate: [roleGuard('HIKER', 'ADMINISTRATOR')],
    loadComponent: () => import('./hikes/member-hike').then(m => m.MemberHike) },
  { path: 'gestion/randonnees/nouvelle', title: 'Créer une randonnée · Cairn', canActivate: [roleGuard('ORGANIZER')],
    loadComponent: () => import('./manage/create-hike').then(m => m.CreateHike) },
  { path: 'gestion/randonnees', title: 'Gestion des randonnées · Cairn', canActivate: [roleGuard('ORGANIZER', 'ADMINISTRATOR')],
    loadComponent: () => import('./manage/managed-hikes').then(m => m.ManagedHikes) },
  { path: 'administration/randonneurs', title: 'Gestion des randonneurs · Cairn', canActivate: [roleGuard('ADMINISTRATOR')],
    loadComponent: () => import('./manage/hikers').then(m => m.Hikers) },
  { path: 'administration/rapports', title: 'Utilisation des sentiers · Cairn', canActivate: [roleGuard('ADMINISTRATOR')],
    loadComponent: () => import('./manage/reports').then(m => m.Reports) },
  { path: 'acces-refuse', title: 'Accès refusé · Cairn', component: Forbidden },
  { path: '**', title: 'Page introuvable · Cairn', component: NotFound },
];
