import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CairnApi } from '../core/api';
import { Action } from '../core/request';
import { Feedback } from '../shared/feedback';

@Component({
  selector: 'cairn-demo-controls',
  standalone: true,
  imports: [Feedback, RouterLink],
  template: `
    @if (available()) {
      <section class="panel form-stack" aria-labelledby="demo-title">
        <h2 id="demo-title">Démonstration du planificateur</h2>
        <p>Préparez une randonnée dont l’échéance est dépassée et une randonnée pour demain avec un participant confirmé.</p>
        <div class="row-actions">
          <button type="button" class="button secondary" [disabled]="action.busy()" (click)="run('prepare')">Préparer la démonstration</button>
          <button type="button" class="button secondary" [disabled]="action.busy()" (click)="run('close')">Fermer les randonnées arrivées à échéance</button>
          <button type="button" class="button secondary" [disabled]="action.busy()" (click)="run('remind')">Envoyer les rappels</button>
          <button type="button" class="button secondary" [disabled]="action.busy()" (click)="run('outage')">Envoyer les rappels sans météo</button>
        </div>
        @if (fixtures(); as demo) {
          <div class="row-actions">
            <a [routerLink]="['/randonnees', demo.closing]">Randonnée à fermer</a>
            <a [routerLink]="['/randonnees', demo.reminder]">Randonnée de demain</a>
          </div>
        }
        <cairn-feedback [error]="action.error()" [message]="action.message()" />
      </section>
    }
  `,
})
export class DemoControls {
  private readonly api = inject(CairnApi);
  readonly available = signal(false);
  readonly fixtures = signal<{ closing: string; reminder: string } | null>(null);
  readonly action = new Action();

  constructor() { void this.api.demoAvailable().then(() => this.available.set(true)).catch(() => undefined); }

  run(kind: 'prepare' | 'close' | 'remind' | 'outage'): void {
    void this.action.run(async () => {
      if (kind === 'prepare') {
        this.fixtures.set(await this.api.demoPrepare());
        this.action.message.set('Les deux randonnées de démonstration sont prêtes.');
        return;
      }
      const result = kind === 'close' ? await this.api.demoClose() : await this.api.demoRemind(kind === 'outage');
      this.action.message.set(`${result.processed} randonnée(s) traitée(s), ${result.failed} échec(s).`);
    });
  }
}
