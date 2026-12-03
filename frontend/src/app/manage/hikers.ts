import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { CairnApi } from '../core/api';
import { difficulties, memberships, skills, type Difficulty, type HikerEntry, type Membership, type Profile } from '../core/models';
import { Action, Load } from '../core/request';
import { Feedback } from '../shared/feedback';

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, Feedback],
  template: `
    <section class="page site-width">
      <div class="section-heading"><h1>Gestion des randonneurs</h1></div>
      <label class="search-field">Rechercher un randonneur
        <input type="search" [formControl]="search" placeholder="Nom ou courriel">
      </label>
      <cairn-feedback [busy]="hikers.busy()" [error]="hikers.error()" />
      @if (hikers.error()) { <button class="button secondary" (click)="load()">Réessayer</button> }
      @if (hikers.data()) {
        <div class="split admin-split">
          <div class="result-list">
            @for (entry of filtered(); track entry.email) {
              <button class="hike-card person-card" [disabled]="update.busy()" [attr.aria-pressed]="selected() === entry.email"
                (click)="choose(entry.email, detailsPanel)">
                <span class="card-copy"><strong>{{ entry.name }}</strong><span>{{ entry.email }}</span></span>
                <span class="pill">{{ memberships[entry.membershipStatus] }}</span>
              </button>
            } @empty { <div class="panel empty"><p>Aucun randonneur trouvé.</p></div> }
          </div>
          <div #detailsPanel tabindex="-1" class="detail-column stack">
            <cairn-feedback [busy]="profile.busy()" [error]="profile.error() || update.error()" [message]="update.message()" />
            @if (profile.error() && selected(); as email) {
              <button class="button secondary" (click)="choose(email, detailsPanel)">Recharger le profil</button>
            }
            @if (profile.data(); as current) {
              <article class="panel">
                <h2>{{ current.details.name }}</h2><p>{{ current.email }}</p>
                <dl class="detail-facts">
                  <div><dt>Téléphone</dt><dd>{{ current.details.phoneNumber }}</dd></div>
                  <div><dt>Adresse</dt><dd>{{ current.details.homeAddress }}</dd></div>
                  <div><dt>Date de naissance</dt><dd>{{ current.details.dateOfBirth }}</dd></div>
                  <div><dt>Niveau</dt><dd>{{ skillLabels[current.details.skillLevel] }}</dd></div>
                  <div><dt>Contact d’urgence</dt><dd>{{ current.details.emergencyContact.name }} · {{ current.details.emergencyContact.phoneNumber }}</dd></div>
                </dl>
              </article>
              <form class="panel form-stack" [formGroup]="membership" (ngSubmit)="saveMembership(current.email)">
                <h3>Adhésion</h3>
                <label>Statut de l’adhésion
                  <select formControlName="membershipStatus">
                    @for (status of membershipOptions; track status) { <option [value]="status">{{ memberships[status] }}</option> }
                  </select>
                </label>
                <div><button class="button secondary" [disabled]="update.busy()">Enregistrer l’adhésion</button></div>
              </form>
              <form class="panel form-stack" [formGroup]="certification" (ngSubmit)="saveCertification(current.email)">
                <h3>Certification d’organisateur</h3>
                <div class="form-grid">
                  <label>Numéro du certificat <input formControlName="certificateNumber" maxlength="160" required></label>
                  <label>Niveau d’organisateur <select formControlName="organizerLevel">
                    @for (level of levels; track level) { <option [value]="level">{{ difficulties[level] }}</option> }
                  </select></label>
                  <label>Date de délivrance <input type="date" formControlName="issuedOn" required></label>
                  <label>Date d’expiration <input type="date" formControlName="expiresOn" required></label>
                </div>
                <div><button class="button" [disabled]="certification.invalid || update.busy()">Enregistrer la certification</button></div>
              </form>
            } @else if (!profile.busy() && !profile.error()) {
              <div class="panel empty"><p>Sélectionnez un randonneur pour afficher son profil.</p></div>
            }
          </div>
        </div>
      }
    </section>
  `,
})
export class Hikers {
  private readonly api = inject(CairnApi);
  private readonly builder = inject(FormBuilder).nonNullable;
  readonly hikers = new Load<HikerEntry[]>();
  readonly profile = new Load<Profile>();
  readonly update = new Action();
  readonly selected = signal<string | null>(null);
  readonly search = new FormControl('', { nonNullable: true });
  private readonly term = toSignal(this.search.valueChanges, { initialValue: '' });
  readonly filtered = computed(() => {
    const term = this.term().trim().toLocaleLowerCase('fr-CA');
    return (this.hikers.data() ?? []).filter(entry => `${entry.name} ${entry.email}`.toLocaleLowerCase('fr-CA').includes(term));
  });
  readonly memberships = memberships;
  readonly difficulties = difficulties;
  readonly skillLabels = skills;
  readonly membershipOptions = Object.keys(memberships) as Membership[];
  readonly levels = Object.keys(difficulties) as Difficulty[];
  readonly membership = this.builder.group({ membershipStatus: this.builder.control<Membership>('ACTIVE') });
  readonly certification = this.builder.group({
    certificateNumber: ['', [Validators.required, Validators.maxLength(160)]],
    issuedOn: ['', Validators.required],
    expiresOn: ['', Validators.required],
    organizerLevel: this.builder.control<Difficulty>('EASY'),
  });

  constructor() { void this.load(); }
  load() { return this.hikers.fetch(() => this.api.hikers()); }

  choose(email: string, panel: HTMLElement): void {
    this.selected.set(email);
    this.update.error.set('');
    this.update.message.set('');
    this.profile.clear();
    void this.loadProfile(email);
    if (globalThis.matchMedia('(max-width: 800px)').matches) panel.focus();
  }

  private async loadProfile(email: string): Promise<void> {
    await this.profile.fetch(() => this.api.hiker(email));
    const current = this.profile.data();
    if (current?.email === email) {
      this.membership.reset({ membershipStatus: current.membershipStatus });
      this.certification.reset(current.organizerCertification ?? undefined);
    }
  }

  saveMembership(email: string): void {
    void this.update.run(async () => {
      await this.api.membership(email, this.membership.controls.membershipStatus.value);
      this.update.message.set('L’adhésion a été mise à jour.');
      await Promise.all([this.load(), this.loadProfile(email)]);
    });
  }

  saveCertification(email: string): void {
    if (this.certification.invalid) return;
    void this.update.run(async () => {
      const values = this.certification.getRawValue();
      if (values.expiresOn < values.issuedOn) throw new Error('L’expiration doit suivre la date de délivrance.');
      await this.api.certify(email, values);
      this.update.message.set('La certification a été enregistrée.');
      await Promise.all([this.load(), this.loadProfile(email)]);
    });
  }
}
