import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';

export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return 'Le serveur Cairn est inaccessible. Réessayez dans un instant.';
    if (error.status === 401) {
      return error.error?.code === 'INVALID_CREDENTIALS'
        ? 'Courriel ou mot de passe invalide.'
        : 'Votre session a expiré. Connectez-vous pour continuer.';
    }
    if (error.status === 403) return 'Cette action est refusée. Vérifiez votre accès ou actualisez la page.';
    if (error.status >= 500) return 'Une erreur est survenue sur le serveur Cairn.';
    if (typeof error.error?.message === 'string') return error.error.message;
    if (error.status === 404) return 'Cette ressource est introuvable.';
  }
  return error instanceof Error ? error.message : 'Une erreur est survenue.';
}

export class Load<T> {
  readonly data = signal<T | undefined>(undefined);
  readonly busy = signal(false);
  readonly error = signal('');
  private generation = 0;

  async fetch(load: () => Promise<T>): Promise<void> {
    const generation = ++this.generation;
    this.busy.set(true);
    this.error.set('');
    try {
      const result = await load();
      if (generation === this.generation) this.data.set(result);
    } catch (error) {
      if (generation === this.generation) this.error.set(errorMessage(error));
    } finally {
      if (generation === this.generation) this.busy.set(false);
    }
  }

  clear(): void {
    this.generation++;
    this.data.set(undefined);
    this.error.set('');
    this.busy.set(false);
  }
}

export class Action {
  readonly busy = signal(false);
  readonly error = signal('');
  readonly message = signal('');

  async run(work: () => Promise<void>): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.message.set('');
    try {
      await work();
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
