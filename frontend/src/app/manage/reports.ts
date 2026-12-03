import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { CairnApi } from '../core/api';
import type { HikeMap, Trail, TrailUsage } from '../core/models';
import { Action, Load } from '../core/request';
import { Feedback } from '../shared/feedback';
import { TrailMap } from '../maps/trail-map';
import { DemoControls } from './demo-controls';

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, Feedback, TrailMap, DemoControls],
  template: `
    <section class="page site-width">
      <div class="section-heading"><h1>Utilisation des sentiers</h1><p>Consultez l’activité d’un sentier pour une période donnée.</p></div>
      <div class="row-actions">
        <button class="button secondary" [disabled]="refresh.busy()" (click)="refreshTrails()">Actualiser les sentiers CCN</button>
      </div>
      <cairn-feedback [busy]="refresh.busy()" [error]="refresh.error()" [message]="refresh.message()" />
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
          @if (map.data()?.geography; as geometry) {
            <cairn-trail-map [name]="result.trail.name" [geography]="geometry" />
          } @else if (map.error() || !map.busy()) {
            <p class="hint">Tracé du sentier indisponible.</p>
          }
        </article>
      }
      <cairn-demo-controls />
    </section>
  `,
})
export class Reports {
  private readonly api = inject(CairnApi);
  readonly trails = new Load<Trail[]>();
  readonly report = new Load<TrailUsage>();
  readonly map = new Load<HikeMap>();
  readonly refresh = new Action();
  readonly form = inject(FormBuilder).nonNullable.group({
    trailId: ['', Validators.required], from: ['', Validators.required], to: ['', Validators.required],
  });

  constructor() { void this.loadTrails(); }
  loadTrails() { return this.trails.fetch(() => this.api.reportTrails()); }

  refreshTrails(): void {
    void this.refresh.run(async () => {
      const result = await this.api.refreshTrails();
      this.refresh.message.set(result.updated ? `${result.count} segments CCN actualisés.` :
        'La source CCN est indisponible. Les données locales sont conservées.');
      await this.loadTrails();
    });
  }

  submit(): void {
    if (this.form.invalid) return;
    const { trailId, from, to } = this.form.getRawValue();
    this.report.clear();
    this.map.clear();
    void this.report.fetch(() => {
      if (to < from) throw new Error('La date de fin doit être égale ou postérieure à la date de début.');
      return this.api.report(trailId, from, to);
    }).then(() => {
      if (this.report.data()?.trail.trailId === trailId) void this.map.fetch(() => this.api.trailMap(trailId));
    });
  }
}
