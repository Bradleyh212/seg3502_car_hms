import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CairnApi } from '../core/api';
import { registrationLabels, type Registration } from '../core/models';
import { Action, Load } from '../core/request';
import { hikeDate, hikeTime } from '../core/time';
import { Feedback } from '../shared/feedback';

@Component({
  standalone: true,
  imports: [RouterLink, Feedback],
  template: `
    <section class="page site-width">
      <div class="section-heading"><h1>Mes inscriptions</h1></div>
      <cairn-feedback [busy]="items.busy()" [error]="items.error() || action.error()" [message]="action.message()" />
      @if (items.error()) { <button class="button secondary" (click)="load()">Réessayer</button> }
      @if (items.data(); as registrations) {
        <div class="stack">
          @for (entry of registrations; track entry.hikeId) {
            <article class="panel row-card">
              <div><h2><a [routerLink]="['/randonnees', entry.hikeId]">{{ entry.hikeTitle }}</a></h2>
                <p>{{ entry.trailName }} · {{ date(entry.startsAt) }} · {{ time(entry.startsAt) }}</p></div>
              <div class="row-actions">
                <span class="pill" [class.muted]="entry.status === 'CANCELLED'">{{ labels[entry.status] }}</span>
                @if (cancelId() === entry.hikeId) {
                  <button class="button danger compact" [disabled]="action.busy()" (click)="cancel(entry.hikeId)">Confirmer l’annulation</button>
                  <button class="button secondary compact" [disabled]="action.busy()" (click)="cancelId.set(null)">Garder mon inscription</button>
                } @else if (entry.canCancel) {
                  <button class="button secondary compact" [disabled]="action.busy()" (click)="cancelId.set(entry.hikeId)">Annuler l’inscription</button>
                }
              </div>
            </article>
          } @empty {
            <div class="panel empty"><h2>Aucune inscription</h2><a routerLink="/">Explorer les randonnées</a></div>
          }
        </div>
      }
    </section>
  `,
})
export class Registrations {
  private readonly api = inject(CairnApi);
  readonly items = new Load<Registration[]>();
  readonly action = new Action();
  readonly cancelId = signal<string | null>(null);
  readonly date = hikeDate;
  readonly time = hikeTime;
  readonly labels = registrationLabels;

  constructor() { void this.load(); }
  load() { return this.items.fetch(() => this.api.registrations()); }

  cancel(id: string): void {
    void this.action.run(async () => {
      await this.api.cancelSignup(id);
      this.cancelId.set(null);
      this.action.message.set('Votre inscription a été annulée.');
      await this.load();
    });
  }
}
