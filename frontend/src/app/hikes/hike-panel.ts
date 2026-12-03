import { Component, computed, effect, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { difficulties, hikeStates, type Hike, type HikeMap, type MemberHike } from '../core/models';
import { CairnApi } from '../core/api';
import { Load } from '../core/request';
import { TrailMap } from '../maps/trail-map';
import { durationLabel, hikeDate, hikeTime } from '../core/time';

@Component({
  selector: 'cairn-hike-panel',
  standalone: true,
  imports: [RouterLink, TrailMap],
  template: `
    <article class="panel hike-detail">
      <div class="detail-top">
        @let difficulty = hike().trail.difficulty;
        <span class="pill">{{ difficulty ? difficulties[difficulty] : 'Difficulté non publiée' }}</span>
        @if (member(); as hike) { <span class="pill muted">{{ hikeStates[hike.state] }}</span> }
      </div>
      <h2>{{ hike().title }}</h2>
      <p class="detail-description">{{ hike().description }}</p>
      <dl class="detail-facts">
        <div><dt>Quand</dt><dd>{{ hikeDate(hike().startsAt) }} · {{ hikeTime(hike().startsAt) }}</dd></div>
        <div><dt>Sentier</dt><dd>{{ hike().trail.name }}</dd></div>
        @if (hike().trail.startLocation) { <div><dt>Point de départ</dt><dd>{{ hike().trail.startLocation }}</dd></div> }
        @if (hike().trail.surface; as surface) { <div><dt>Surface</dt><dd>{{ surface }}</dd></div> }
        @if (hike().trail.publishedSeason; as season) { <div><dt>Saison CCN</dt><dd>{{ season }}</dd></div> }
        @if (hike().trail.parkingAvailable === true) { <div><dt>Stationnement</dt><dd>Disponible</dd></div> }
        @if (hike().trail.parkingAvailable === false) { <div><dt>Stationnement</dt><dd>Indisponible</dd></div> }
        <div><dt>Durée</dt><dd>{{ durationLabel(hike().expectedDuration) }}</dd></div>
        <div><dt>Organisateur</dt><dd>{{ hike().organizerName }}</dd></div>
        <div><dt>Places disponibles</dt><dd>{{ hike().remainingPlaces }} sur {{ hike().capacity }}</dd></div>
        <div><dt>Date limite</dt><dd>{{ hikeDate(hike().registrationDeadline) }} · {{ hikeTime(hike().registrationDeadline) }}</dd></div>
      </dl>
      @if (map.data(); as route) {
        @if (route.geography || route.meetingPoint) {
          <cairn-trail-map [name]="hike().trail.name" [geography]="route.geography" [point]="route.meetingPoint" />
        } @else { <p class="hint">Tracé indisponible.</p> }
        @if (!route.meetingPoint) { <p class="hint">Aucun point de rencontre indiqué.</p> }
      } @else if (map.error()) { <p class="hint">La carte est indisponible.</p> }
      @if (member(); as hike) {
        @if (hike.myRegistration && hike.myRegistration !== 'CANCELLED') {
          <p class="notice" role="status">{{ hike.myRegistration === 'WAITLISTED' ? 'En liste d’attente' : 'Inscription confirmée' }}
            · <a routerLink="/mes-inscriptions">Voir mes inscriptions</a></p>
        } @else if (hike.canRegister) {
          <button [disabled]="busy()" class="button" (click)="signup.emit(hike.hikeId)">
            {{ hike.state === 'FULL' ? 'Rejoindre la liste d’attente' : 'M’inscrire' }}
          </button>
        }
      } @else if (visitor()) {
        <a class="button secondary" routerLink="/connexion" [queryParams]="{ retour: '/randonnees/' + hike().hikeId }">
          Se connecter pour s’inscrire
        </a>
      }
    </article>
  `,
})
export class HikePanel {
  readonly hike = input.required<Hike | MemberHike>();
  readonly visitor = input(false);
  readonly busy = input(false);
  readonly signup = output<string>();
  readonly hikeDate = hikeDate;
  readonly hikeTime = hikeTime;
  readonly durationLabel = durationLabel;
  readonly difficulties = difficulties;
  readonly hikeStates = hikeStates;
  readonly map = new Load<HikeMap>();
  private readonly api = inject(CairnApi);

  constructor() {
    effect(() => {
      const id = this.hike().hikeId;
      this.map.clear();
      void this.map.fetch(() => this.api.hikeMap(id));
    });
  }

  readonly member = computed(() => {
    const hike = this.hike();
    return 'state' in hike ? hike : null;
  });
}
