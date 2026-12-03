import { Component, effect, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { CairnApi } from '../core/api';
import type { MemberHike as Hike } from '../core/models';
import { Action, Load } from '../core/request';
import { Feedback } from '../shared/feedback';
import { HikePanel } from './hike-panel';

@Component({
  standalone: true,
  imports: [RouterLink, Feedback, HikePanel],
  template: `
    <section class="page form-page">
      <p><a routerLink="/">← Retour aux randonnées</a></p>
      <cairn-feedback [busy]="hike.busy()" [error]="hike.error() || signup.error()" [message]="signup.message()" />
      @if (hike.data(); as details) {
        <cairn-hike-panel [hike]="details" [busy]="signup.busy()" (signup)="register($event)" />
      }
    </section>
  `,
})
export class MemberHike {
  private readonly api = inject(CairnApi);
  private readonly params = toSignal(inject(ActivatedRoute).paramMap, { requireSync: true });
  readonly hike = new Load<Hike>();
  readonly signup = new Action();

  constructor() {
    effect(() => {
      const id = this.params().get('id');
      this.hike.clear();
      if (id) void this.hike.fetch(() => this.api.hike(id));
    });
  }

  register(id: string): void {
    void this.signup.run(async () => {
      const result = await this.api.signUp(id);
      this.signup.message.set(result.status === 'WAITLISTED'
        ? `Vous êtes en position ${result.waitlistPosition} sur la liste d’attente.` : 'Votre inscription est confirmée.');
      if (this.params().get('id') === id) await this.hike.fetch(() => this.api.hike(id));
    });
  }
}
