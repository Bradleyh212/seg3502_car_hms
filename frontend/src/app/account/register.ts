import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { CairnApi } from '../core/api';
import { Action } from '../core/request';
import { Feedback } from '../shared/feedback';
import { ProfileFields, profileForm } from './profile-fields';

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, Feedback, ProfileFields],
  template: `
    <section class="page form-page">
      <div class="section-heading"><h1>Créer un compte</h1><p>Utilisez le code d’invitation remis par le club.</p></div>
      <form class="panel form-stack" [formGroup]="form" (ngSubmit)="submit()">
        <div class="form-grid">
          <label>Courriel <input type="email" formControlName="email" autocomplete="username" required></label>
          <label>Code d’invitation <input formControlName="invitationCode" required maxlength="128"></label>
          <label class="full">Mot de passe
            <input type="password" formControlName="password" autocomplete="new-password" minlength="12" required>
            <span class="hint">Au moins 12 caractères. Maximum de 72 octets.</span>
          </label>
        </div>
        <cairn-profile-fields [form]="details" />
        <label>Nom du tuteur légal
          <input formControlName="legalGuardianName" maxlength="120" placeholder="Requis pour un membre mineur">
        </label>
        <label class="check"><input type="checkbox" formControlName="liabilityWaiverAccepted" required> J’accepte la décharge de responsabilité.</label>
        <cairn-feedback [error]="action.error()" />
        <div><button class="button" [disabled]="form.invalid || action.busy()">{{ action.busy() ? 'Création en cours…' : 'Créer mon compte' }}</button></div>
      </form>
      <p>Déjà membre? <a routerLink="/connexion">Se connecter</a></p>
    </section>
  `,
})
export class Register {
  private readonly builder = inject(FormBuilder);
  private readonly api = inject(CairnApi);
  private readonly router = inject(Router);
  readonly action = new Action();
  readonly details = profileForm(this.builder);
  readonly form = this.builder.nonNullable.group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.minLength(12)]],
    invitationCode: ['', [Validators.required, Validators.maxLength(128)]],
    legalGuardianName: ['', Validators.maxLength(120)],
    liabilityWaiverAccepted: [false, Validators.requiredTrue],
    details: this.details,
  });

  submit(): void {
    if (this.form.invalid) return;
    void this.action.run(async () => {
      const body = this.form.getRawValue();
      if (new TextEncoder().encode(body.password).length > 72) throw new Error('Le mot de passe dépasse 72 octets.');
      await this.api.register({ ...body, email: body.email.trim(), legalGuardianName: body.legalGuardianName.trim() || null });
      this.form.controls.password.reset();
      await this.router.navigate(['/connexion'], { queryParams: { compte: 'cree' } });
    });
  }
}
