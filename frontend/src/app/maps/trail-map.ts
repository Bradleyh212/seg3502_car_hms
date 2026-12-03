import { Component, ElementRef, ViewEncapsulation, effect, input, output, signal, viewChild } from '@angular/core';
import type { GeoPoint, TrailGeography } from '../core/models';
import type { LeafletMap } from './leaflet-map';

@Component({
  selector: 'cairn-trail-map',
  standalone: true,
  encapsulation: ViewEncapsulation.None,
  styleUrl: "./trail-map.css",
  template: `
    <figure class="trail-map">
      <div #canvas class="map-canvas" [attr.aria-label]="'Carte de ' + name()"></div>
      @if (tilesUnavailable()) { <p class="hint" role="status">Fond de carte indisponible.</p> }
      @if (point(); as selected) {
        <p class="hint">Point de rencontre · {{ selected.latitude.toFixed(5) }}, {{ selected.longitude.toFixed(5) }}</p>
      }
      <figcaption class="hint">{{ name() }} · Tracé CCN, Licence du gouvernement ouvert – Canada</figcaption>
    </figure>
  `,
})
export class TrailMap {
  readonly name = input.required<string>();
  readonly geography = input<TrailGeography | null>(null);
  readonly point = input<GeoPoint | null>(null);
  readonly selectable = input(false);
  readonly selected = output<GeoPoint>();
  readonly tilesUnavailable = signal(false);
  private readonly canvas = viewChild<ElementRef<HTMLDivElement>>('canvas');
  private readonly adapter = signal<LeafletMap | null>(null);

  constructor() {
    effect(onCleanup => {
      const node = this.canvas()?.nativeElement;
      if (!node) return;
      let active = true;
      let instance: LeafletMap | undefined;
      void import('./leaflet-map').then(({ LeafletMap }) => {
        if (!active) return;
        instance = new LeafletMap(node, () => this.tilesUnavailable.set(true), point => {
          if (this.selectable()) this.selected.emit(point);
        });
        this.adapter.set(instance);
      }).catch(() => { if (active) this.tilesUnavailable.set(true); });
      onCleanup(() => { active = false; instance?.destroy(); });
    });
    effect(() => this.adapter()?.render(this.geography(), this.point()));
  }
}
