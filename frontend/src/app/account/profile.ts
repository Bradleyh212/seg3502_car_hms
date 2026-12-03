import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { CairnApi } from '../core/api';
import { difficulties, memberships, type Profile as ProfileModel } from '../core/models';
import { Action, Load } from '../core/request';
import { Feedback } from '../shared/feedback';
import { ProfileFields, profileForm } from './profile-fields';

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, ProfileFields, Feedback],
  template: `
    <section class="page form-page">
      <div class="section-heading"><h1>Mon profil</h1></div>
      <cairn-feedback [busy]="profile.busy()" [error]="profile.error()" />
      @if (profile.error()) { <button class="button secondary" (click)="load()">Réessayer</button> }
      @if (profile.data(); as current) {
        <div class="panel profile-summary">
          <div><span class="hint">Courriel</span><strong>{{ current.email }}</strong></div>
          <div><span class="hint">Adhésion</span><strong>{{ memberships[current.membershipStatus] }}</strong></div>
          @if (current.organizerCertification; as cert) {
            <div><span class="hint">Certification</span><strong>{{ cert.certificateNumber }} · {{ difficulties[cert.organizerLevel] }}</strong></div>
          }
        </div>
        <form class="panel form-stack" [formGroup]="form" (ngSubmit)="save()">
          <cairn-profile-fields [form]="form" />
          <cairn-feedback [error]="action.error()" [message]="action.message()" />
          <div><button class="button" [disabled]="form.invalid || action.busy()">Enregistrer le profil</button></div>
        </form>
      }
    </section>
  `,
})
export class Profile {
  private readonly api = inject(CairnApi);
  readonly memberships = memberships;
  readonly difficulties = difficulties;
  readonly form = profileForm(inject(FormBuilder));
  readonly profile = new Load<ProfileModel>();
  readonly action = new Action();

  constructor() { void this.load(); }

  async load(): Promise<void> {
    await this.profile.fetch(() => this.api.profile());
    const current = this.profile.data();
    if (current) this.form.reset(current.details);
  }

  save(): void {
    if (this.form.invalid) return;
    void this.action.run(async () => {
      await this.api.saveProfile(this.form.getRawValue());
      this.action.message.set('Votre profil a été mis à jour.');
    });
  }
}
