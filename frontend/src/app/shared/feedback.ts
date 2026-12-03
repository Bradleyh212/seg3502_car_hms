import { Component, input } from '@angular/core';

@Component({
  selector: 'cairn-feedback',
  standalone: true,
  template: `
    @if (busy()) { <p class="notice" role="status">Chargement en cours…</p> }
    @if (error()) { <p class="notice error" role="alert">{{ error() }}</p> }
    @if (message()) { <p class="notice success" role="status">{{ message() }}</p> }
  `,
})
export class Feedback {
  readonly busy = input(false);
  readonly error = input('');
  readonly message = input('');
}
