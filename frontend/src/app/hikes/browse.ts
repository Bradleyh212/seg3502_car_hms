import { Component, computed, effect, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { CairnApi } from '../core/api';
import { difficulties, type Difficulty, type Hike, type HikeFilters, type MemberHike } from '../core/models';
import { Action, Load } from '../core/request';
import { Session } from '../core/session';
import { civilDate, durationLabel, hikeDate } from '../core/time';
import { Feedback } from '../shared/feedback';
import { HikePanel } from './hike-panel';

const emptyFilters: HikeFilters = { trail: '', date: '', difficulty: '' };

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, HikePanel, Feedback],
  template: `
    <section class="hero">
      <div class="site-width hero-inner"><div>
        <span class="eyebrow">Club de randonnée</span>
        <h1>En route avec Cairn.</h1>
        <p>Trouvez votre prochaine randonnée et découvrez les sentiers de la région de la capitale nationale.</p>
        <a class="button hero-button" href="#liste-randonnees">Voir les randonnées <span aria-hidden="true">↓</span></a>
      </div><div class="landscape" aria-hidden="true"><i></i><i></i><i></i></div></div>
    </section>
    <section class="page site-width explore" id="liste-randonnees">
      <div class="section-heading"><h2>{{ session.state.has('HIKER') ? 'Randonnées et listes d’attente' : 'Randonnées ouvertes' }}</h2></div>
      <form class="filter-bar" [formGroup]="form" (ngSubmit)="apply()">
        <label>Sentier <input type="search" placeholder="Nom du sentier" formControlName="trail"></label>
        <label>Date <input type="date" formControlName="date"></label>
        <label>Difficulté <select formControlName="difficulty">
          <option value="">Toutes les difficultés</option>
          @for (difficulty of options; track difficulty) { <option [value]="difficulty">{{ labels[difficulty] }}</option> }
        </select></label>
        <div class="filter-actions"><button class="button">Filtrer</button>
          <button class="button secondary" type="button" (click)="reset()">Réinitialiser</button></div>
      </form>
      <cairn-feedback [busy]="hikes.busy()" [error]="hikes.error()" />
      @if (hikes.error()) { <button class="button secondary" (click)="reload()">Réessayer</button> }
      @if (hikes.data(); as items) {
        @if (!items.length && !hikes.busy() && !hikes.error()) {
          <div class="panel empty"><h3>Aucune randonnée trouvée</h3><p>Modifiez les filtres ou revenez plus tard.</p></div>
        }
        @if (items.length) {
          <div class="split">
            <div class="result-list" aria-label="Résultats">
              <p class="result-count">{{ items.length }} {{ items.length === 1 ? 'randonnée' : 'randonnées' }}</p>
              @for (hike of items; track hike.hikeId) {
                <button class="hike-card" [attr.aria-pressed]="selected()?.hikeId === hike.hikeId" (click)="choose(hike.hikeId, detail)">
                  <span class="trail-icon" aria-hidden="true">↗</span>
                  <span class="card-copy">
                    <strong>{{ hike.title }}</strong>
                    <span>{{ hike.trail.name }} · {{ hikeDate(hike.startsAt) }}</span>
                    <span class="card-meta">{{ durationLabel(hike.expectedDuration) }} · {{ hike.remainingPlaces }} place(s)</span>
                  </span>
                  <span class="pill">{{ hike.trail.difficulty ? labels[hike.trail.difficulty] : 'Difficulté non publiée' }}</span>
                </button>
              }
            </div>
            <div class="detail-column" #detail tabindex="-1">
              <cairn-feedback [error]="signup.error()" [message]="signup.message()" />
              @if (selected(); as hike) {
                <cairn-hike-panel [hike]="hike" [visitor]="!session.state.user()" [busy]="signup.busy()" (signup)="register($event)" />
              }
            </div>
          </div>
        }
      }
    </section>
  `,
})
export class Browse {
  private readonly api = inject(CairnApi);
  readonly session = inject(Session);
  readonly form = inject(FormBuilder).nonNullable.group({
    trail: '', date: '', difficulty: '' as HikeFilters['difficulty'],
  });
  readonly filters = signal<HikeFilters>(emptyFilters);
  readonly selection = signal<string | null>(null);
  readonly hikes = new Load<Hike[]>();
  readonly signup = new Action();
  readonly labels = difficulties;
  readonly options = Object.keys(difficulties) as Difficulty[];
  readonly hikeDate = hikeDate;
  readonly durationLabel = durationLabel;
  readonly selected = computed(() => {
    const items = this.hikes.data();
    return items?.find(hike => hike.hikeId === this.selection()) ?? items?.[0];
  });

  constructor() {
    effect(() => {
      const member = this.session.state.has('HIKER');
      const filters = this.filters();
      this.hikes.clear();
      void this.load(member, filters);
    });
  }

  apply(): void { this.filters.set(this.form.getRawValue()); }
  reset(): void { this.form.reset(emptyFilters); this.apply(); }
  reload(): void { void this.load(this.session.state.has('HIKER'), this.filters()); }

  choose(id: string, detail: HTMLElement): void {
    if (this.signup.busy()) return;
    this.selection.set(id);
    this.signup.error.set('');
    this.signup.message.set('');
    if (globalThis.matchMedia('(max-width: 800px)').matches) detail.focus();
  }

  register(id: string): void {
    void this.signup.run(async () => {
      const response = await this.api.signUp(id);
      this.signup.message.set(response.status === 'WAITLISTED'
        ? `Vous êtes en position ${response.waitlistPosition} sur la liste d’attente.`
        : 'Votre inscription est confirmée.');
      this.reload();
    });
  }

  private load(member: boolean, filters: HikeFilters): Promise<void> {
    return this.hikes.fetch(async () => {
      if (!member) return this.api.openHikes(filters);
      const items: MemberHike[] = await this.api.availableHikes();
      const term = filters.trail.trim().toLocaleLowerCase('fr-CA');
      return items.filter(hike =>
        (!term || hike.trail.name.toLocaleLowerCase('fr-CA').includes(term)) &&
        (!filters.date || civilDate(hike.startsAt) === filters.date) &&
        (!filters.difficulty || hike.trail.difficulty === filters.difficulty));
    });
  }
}
