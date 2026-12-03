import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { CairnApi } from '../core/api';
import type { Trail, TrailUsage } from '../core/models';
import { Load } from '../core/request';
import { Feedback } from '../shared/feedback';

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, Feedback],
  template: `
    <section class="page site-width">
      <div class="section-heading"><h1>Utilisation des sentiers</h1><p>Consultez l’activité d’un sentier pour une période donnée.</p></div>
      <cairn-feedback [busy]="trails.busy()" [error]="trails.error()" />
      @if (trails.error()) { <button class="button secondary" (click)="loadTrails()">Réessayer</button> }
      @if (trails.data(); as options) {
        @if (options.length) {
          <form class="filter-bar" [formGroup]="form" (ngSubmit)="submit()">
            <label>Sentier <select formControlName="trailId" required>
              <option value="">Choisir un sentier</option>
              @for (trail of options; track trail.trailId) { <option [value]="trail.trailId">{{ trail.name }}</option> }
            </select></label>
            <label>Date de début <input type="date" formControlName="from" required></label>
            <label>Date de fin <input type="date" formControlName="to" required></label>
            <button class="button" [disabled]="form.invalid || report.busy()">Générer le rapport</button>
          </form>
        } @else { <div class="panel empty"><p>Aucun sentier disponible.</p></div> }
      }
      <cairn-feedback [busy]="report.busy()" [error]="report.error()" />
      @if (report.data(); as result) {
        <article class="panel">
          <h2>{{ result.trail.name }}</h2><p>Du {{ result.from }} au {{ result.to }}</p>
          <dl class="report-grid">
            <div><dt>Randonnées</dt><dd>{{ result.hikes }}</dd></div>
            <div><dt>Participants confirmés</dt><dd>{{ result.participants }}</dd></div>
            <div><dt>Randonnées annulées</dt><dd>{{ result.cancelledHikes }}</dd></div>
          </dl>
        </article>
      }
    </section>
  `,
})
export class Reports {
  private readonly api = inject(CairnApi);
  readonly trails = new Load<Trail[]>();
  readonly report = new Load<TrailUsage>();
  readonly form = inject(FormBuilder).nonNullable.group({
    trailId: ['', Validators.required], from: ['', Validators.required], to: ['', Validators.required],
  });

  constructor() { void this.loadTrails(); }
  loadTrails() { return this.trails.fetch(() => this.api.reportTrails()); }

  submit(): void {
    if (this.form.invalid) return;
    const { trailId, from, to } = this.form.getRawValue();
    this.report.clear();
    void this.report.fetch(() => {
      if (to < from) throw new Error('La date de fin doit être égale ou postérieure à la date de début.');
      return this.api.report(trailId, from, to);
    });
  }
}
