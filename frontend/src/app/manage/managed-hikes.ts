import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { CairnApi } from '../core/api';
import { hikeStates, type MemberHike } from '../core/models';
import { Action, Load } from '../core/request';
import { SessionState } from '../core/session';
import { hikeDate, hikeTime } from '../core/time';
import { Feedback } from '../shared/feedback';

@Component({
  standalone: true,
  imports: [RouterLink, ReactiveFormsModule, Feedback],
  template: `
    <section class="page site-width">
      <div class="section-heading heading-actions">
        <div><h1>{{ session.has('ADMINISTRATOR') ? 'Gestion des randonnées' : 'Mes randonnées' }}</h1></div>
        @if (session.has('ORGANIZER')) { <a class="button" routerLink="/gestion/randonnees/nouvelle">Créer une randonnée</a> }
      </div>
      <cairn-feedback [busy]="hikes.busy()" [error]="hikes.error() || action.error()" [message]="action.message()" />
      @if (hikes.error()) { <button class="button secondary" (click)="load()">Réessayer</button> }
      @if (hikes.data(); as items) {
        <div class="stack">
          @for (hike of items; track hike.hikeId) {
            <article class="panel">
              <div class="row-card flat">
                <div><h2><a [routerLink]="['/randonnees', hike.hikeId]">{{ hike.title }}</a></h2>
                  <p>{{ hike.trail.name }} · {{ date(hike.startsAt) }} · {{ time(hike.startsAt) }} · {{ hike.organizerName }}</p></div>
                <div class="row-actions"><span class="pill" [class.muted]="hike.state === 'CANCELLED'">{{ states[hike.state] }}</span>
                  @if (hike.canCancel && selected() !== hike.hikeId) {
                    <button class="button secondary compact" [disabled]="action.busy()" (click)="choose(hike.hikeId)">Annuler la randonnée</button>
                  }
                </div>
              </div>
              @if (selected() === hike.hikeId) {
                <form class="form-stack inline-form" [formGroup]="form" (ngSubmit)="cancel(hike.hikeId)">
                  <label>Motif d’annulation <textarea formControlName="reason" rows="3" maxlength="1000" required></textarea></label>
                  <div class="row-actions">
                    <button class="button danger" [disabled]="form.invalid || action.busy()">Confirmer l’annulation</button>
                    <button class="button secondary" type="button" [disabled]="action.busy()" (click)="selected.set(null)">Retour</button>
                  </div>
                </form>
              }
            </article>
          } @empty { <div class="panel empty"><h2>Aucune randonnée à gérer</h2></div> }
        </div>
      }
    </section>
  `,
})
export class ManagedHikes {
  private readonly api = inject(CairnApi);
  readonly session = inject(SessionState);
  readonly hikes = new Load<MemberHike[]>();
  readonly action = new Action();
  readonly selected = signal<string | null>(null);
  readonly states = hikeStates;
  readonly date = hikeDate;
  readonly time = hikeTime;
  readonly form = inject(FormBuilder).nonNullable.group({ reason: ['', [Validators.required, Validators.maxLength(1000)]] });

  constructor() { void this.load(); }
  load() { return this.hikes.fetch(() => this.api.managedHikes()); }
  choose(id: string): void { this.selected.set(id); this.form.reset(); }

  cancel(id: string): void {
    if (this.form.invalid) return;
    void this.action.run(async () => {
      const reason = this.form.controls.reason.value.trim();
      if (!reason) throw new Error('Indiquez un motif d’annulation.');
      await this.api.cancelHike(id, reason);
      this.selected.set(null);
      this.action.message.set('La randonnée a été annulée.');
      await this.load();
    });
  }
}
