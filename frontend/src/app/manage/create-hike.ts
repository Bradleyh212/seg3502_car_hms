import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { distinctUntilChanged, map } from 'rxjs';
import { CairnApi } from '../core/api';
import { difficulties, type GeoPoint, type HikeMap, type OrganizerOption, type Trail } from '../core/models';
import { Load, Action } from '../core/request';
import { torontoOffsetDateTime } from '../core/time';
import { TrailMap } from '../maps/trail-map';
import { Feedback } from '../shared/feedback';

@Component({
  standalone: true,
  imports: [RouterLink, ReactiveFormsModule, Feedback, TrailMap],
  template: `
    <section class="page form-page">
      <p><a routerLink="/gestion/randonnees">← Retour à mes randonnées</a></p>
      <div class="section-heading"><h1>Créer une randonnée</h1><p>Les heures sont exprimées dans le fuseau de Toronto.</p></div>
      <form class="panel form-stack" [formGroup]="form" (ngSubmit)="submit()">
        <div class="form-grid">
          <label class="full">Titre <input formControlName="title" required maxlength="160"></label>
          <label class="full">Description <textarea formControlName="description" rows="4" required maxlength="4000"></textarea></label>
          <label>Départ <input type="datetime-local" formControlName="startsAt" required></label>
          <label>Date limite d’inscription <input type="datetime-local" formControlName="registrationDeadline" required></label>
          <label class="full">Sentier
            <select formControlName="trailId" required>
              <option value="">Choisir un sentier</option>
              @for (trail of trails.data() ?? []; track trail.trailId) {
                <option [value]="trail.trailId">{{ trail.name }} · {{ trail.difficulty ? labels[trail.difficulty] : 'Difficulté non publiée' }}</option>
              }
            </select>
            @if (!form.controls.startsAt.value) { <span class="hint">Choisissez la date de départ pour afficher les sentiers admissibles.</span> }
            @if (trails.data()?.length === 0) { <span class="hint">Aucun sentier admissible à cette date.</span> }
          </label>
          <label>Durée (minutes) <input type="number" min="1" step="1" formControlName="minutes" required></label>
          <label>Capacité <input type="number" min="1" step="1" formControlName="capacity" required></label>
        </div>
        <div class="form-stack" role="group" aria-labelledby="meeting-point-label">
          <strong id="meeting-point-label">Point de rencontre (facultatif)</strong>
          @if (map.data(); as route) {
            @if (route.geography) {
              <p>Cliquez sur la carte pour sélectionner ou déplacer le point de rencontre.</p>
              <cairn-trail-map [name]="trailName()" [geography]="route.geography" [point]="meetingPoint()"
                [selectable]="true" (selected)="meetingPoint.set($event)" />
              @if (meetingPoint()) { <div><button type="button" class="button secondary" (click)="meetingPoint.set(null)">Retirer le point</button></div> }
            } @else { <p class="hint">Ce sentier ne dispose pas de tracé publié.</p> }
          }
          @if (!meetingPoint()) { <p class="hint" role="status">Aucun point de rencontre sélectionné.</p> }
        </div>
        <cairn-feedback [error]="map.error()" />
        <cairn-feedback [busy]="trails.busy()" [error]="trails.error()" />
        @if (trails.error()) { <button type="button" class="button secondary" (click)="loadTrails(form.controls.startsAt.value.slice(0, 10))">Recharger les sentiers</button> }
        @if (organizers.data(); as options) {
          @if (options.length) {
            <details><summary>Organisateurs admissibles pour ce sentier</summary>
              <ul>@for (organizer of options; track $index) { <li>{{ organizer.name }} · {{ labels[organizer.level] }}</li> }</ul>
            </details>
          }
        }
        <cairn-feedback [error]="organizers.error() || action.error()" />
        <div><button class="button" [disabled]="form.invalid || trails.busy() || action.busy()">Publier la randonnée</button></div>
      </form>
    </section>
  `,
})
export class CreateHike {
  private readonly api = inject(CairnApi);
  private readonly router = inject(Router);
  readonly trails = new Load<Trail[]>();
  readonly organizers = new Load<OrganizerOption[]>();
  readonly action = new Action();
  readonly map = new Load<HikeMap>();
  readonly meetingPoint = signal<GeoPoint | null>(null);
  trailName(): string {
    return this.trails.data()?.find(trail => trail.trailId === this.form.controls.trailId.value)?.name ?? 'Sentier';
  }
  readonly labels = difficulties;
  readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(160)]],
    description: ['', [Validators.required, Validators.maxLength(4000)]],
    startsAt: ['', Validators.required],
    registrationDeadline: ['', Validators.required],
    trailId: ['', Validators.required],
    minutes: [120, [Validators.required, Validators.min(1)]],
    capacity: [8, [Validators.required, Validators.min(1), Validators.max(2_147_483_647)]],
  });

  constructor() {
    const destroy = inject(DestroyRef);
    this.form.controls.startsAt.valueChanges.pipe(map(value => value.slice(0, 10)), distinctUntilChanged(),
      takeUntilDestroyed(destroy)).subscribe(date => this.loadTrails(date));
    this.form.controls.trailId.valueChanges.pipe(distinctUntilChanged(), takeUntilDestroyed(destroy)).subscribe(id => {
      this.organizers.clear();
      this.map.clear();
      this.meetingPoint.set(null);
      if (id) void this.map.fetch(() => this.api.trailMap(id));
      const date = this.form.controls.startsAt.value.slice(0, 10);
      if (id && date) void this.organizers.fetch(() => this.api.eligibleOrganizers(id, date));
    });
  }

  loadTrails(date: string): void {
    this.form.controls.trailId.reset();
    this.trails.clear();
    if (date) void this.trails.fetch(() => this.api.eligibleTrails(date));
  }

  submit(): void {
    if (this.form.invalid) return;
    void this.action.run(async () => {
      const { title, description, startsAt, registrationDeadline, trailId, minutes, capacity } = this.form.getRawValue();
      if (!Number.isSafeInteger(minutes) || !Number.isInteger(capacity)) throw new Error('La durée et la capacité doivent être des nombres entiers.');
      const start = torontoOffsetDateTime(startsAt);
      const deadline = torontoOffsetDateTime(registrationDeadline);
      if (Date.parse(deadline) >= Date.parse(start)) throw new Error('La date limite doit précéder le départ.');
      const result = await this.api.createHike({
        title, description, startsAt: start, registrationDeadline: deadline, trailId, expectedDuration: `PT${minutes}M`, capacity,
        meetingPoint: this.meetingPoint() ?? undefined,
      });
      await this.router.navigate(['/randonnees', result.hikeId]);
    });
  }
}
