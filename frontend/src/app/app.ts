import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Action } from './core/request';
import { Session } from './core/session';

@Component({
  selector: 'cairn-app',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  template: `
    <a class="skip-link" href="#contenu">Aller au contenu</a>
    <header class="site-header">
      <div class="site-width nav-layout">
        <a class="brand" routerLink="/" aria-label="Cairn, accueil">
          <span class="brand-mark" aria-hidden="true"><i></i><i></i><i></i></span>
          <span>Cairn</span>
        </a>
        <nav class="main-nav" aria-label="Navigation principale">
          <a routerLink="/" routerLinkActive="current" [routerLinkActiveOptions]="{ exact: true }" ariaCurrentWhenActive="page">Randonnées</a>
          @if (session.state.has('HIKER')) {
            <a routerLink="/mes-inscriptions" routerLinkActive="current" ariaCurrentWhenActive="page">Mes inscriptions</a>
            <a routerLink="/profil" routerLinkActive="current" ariaCurrentWhenActive="page">Mon profil</a>
          }
          @if (session.state.has('ORGANIZER') || session.state.has('ADMINISTRATOR')) {
            <a routerLink="/gestion/randonnees" routerLinkActive="current" ariaCurrentWhenActive="page">Gestion des randonnées</a>
          }
          @if (session.state.has('ADMINISTRATOR')) {
            <a routerLink="/administration/randonneurs" routerLinkActive="current" ariaCurrentWhenActive="page">Randonneurs</a>
            <a routerLink="/administration/rapports" routerLinkActive="current" ariaCurrentWhenActive="page">Rapports</a>
          }
        </nav>
        <div class="nav-actions">
          @if (session.state.user(); as account) {
            <span class="account" [title]="account.email">{{ account.email }}</span>
            <button class="button secondary compact" [disabled]="logout.busy()" (click)="signOut()">Se déconnecter</button>
          } @else if (session.ready()) {
            <a class="button secondary compact" routerLink="/connexion">Se connecter</a>
            <a class="button compact" routerLink="/inscription">Créer un compte</a>
          }
        </div>
      </div>
    </header>
    <main id="contenu" tabindex="-1">
      @if (session.restoreError() || logout.error()) {
        <div class="site-width"><p class="notice error" role="alert">
          {{ logout.error() || session.restoreError() }}
          @if (session.restoreError()) { <button type="button" class="text-button" (click)="session.restore(true)">Réessayer</button> }
        </p></div>
      }
      <router-outlet />
    </main>
    <footer class="site-footer"><div class="site-width">Cairn <span>Club de randonnée</span></div></footer>
  `,
})
export class App {
  readonly session = inject(Session);
  private readonly router = inject(Router);
  readonly logout = new Action();

  constructor() { void this.session.restore(); }

  signOut(): void {
    void this.logout.run(async () => {
      await this.session.logout();
      await this.router.navigateByUrl('/');
    });
  }
}
