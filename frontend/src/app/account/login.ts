import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Action } from '../core/request';
import { safeReturnUrl, Session } from '../core/session';
import { Feedback } from '../shared/feedback';

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, Feedback],
  template: `
    <section class="page narrow">
      <div class="section-heading"><h1>Connexion</h1></div>
      @if (expired) { <p class="notice" role="status">Votre session a expiré. Reconnectez-vous pour continuer.</p> }
      @if (created) { <p class="notice success" role="status">Votre compte est prêt. Vous pouvez vous connecter.</p> }
      <form class="panel form-stack" [formGroup]="form" (ngSubmit)="submit()">
        <label>Courriel <input type="email" formControlName="email" autocomplete="username" required></label>
        <label>Mot de passe <input type="password" formControlName="password" autocomplete="current-password" required></label>
        <cairn-feedback [error]="action.error()" />
        <button class="button" [disabled]="form.invalid || action.busy()">
          {{ action.busy() ? 'Connexion en cours…' : 'Se connecter' }}
        </button>
      </form>
      <p>Un code d’invitation? <a routerLink="/inscription">Créer un compte</a></p>
    </section>
  `,
})
export class Login {
  private readonly session = inject(Session);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  readonly created = this.route.snapshot.queryParamMap.get('compte') === 'cree';
  readonly expired = this.route.snapshot.queryParamMap.get('expiree') === 'oui';
  readonly action = new Action();
  readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', Validators.required],
  });

  submit(): void {
    if (this.form.invalid) return;
    void this.action.run(async () => {
      const { email, password } = this.form.getRawValue();
      await this.session.login(email.trim(), password);
      this.form.controls.password.reset();
      await this.router.navigateByUrl(safeReturnUrl(this.route.snapshot.queryParamMap.get('retour')));
    });
  }
}
