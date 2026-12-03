import * as leaflet from 'leaflet';
import type { GeoPoint, TrailGeography } from '../core/models';

function position(point: GeoPoint): [number, number] {
  return [point.latitude, point.longitude];
}

export class LeafletMap {
  private readonly map: ReturnType<typeof leaflet.map>;
  private route?: ReturnType<typeof leaflet.polyline>;
  private marker?: ReturnType<typeof leaflet.circleMarker>;
  private geography?: TrailGeography | null;

  constructor(element: HTMLElement, unavailable: () => void, selected: (point: GeoPoint) => void) {
    this.map = leaflet.map(element, { scrollWheelZoom: false }).setView([45.42, -75.7], 10);
    leaflet.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
      maxZoom: 19,
    }).on('tileerror', unavailable).addTo(this.map);
    this.map.on('click', ({ latlng }) => selected({
      latitude: Math.max(-90, Math.min(90, latlng.lat)),
      longitude: ((latlng.lng + 180) % 360 + 360) % 360 - 180,
    }));
  }

  render(geography: TrailGeography | null, point: GeoPoint | null): void {
    if (geography !== this.geography) {
      this.route?.remove();
      this.geography = geography;
      const lines = geography?.lines.map(line => line.map(position)) ?? [];
      if (lines.length) {
        this.route = leaflet.polyline(lines, { color: '#1a6a45', weight: 5 }).addTo(this.map);
        this.map.fitBounds(lines.flat(), { padding: [24, 24], maxZoom: 16 });
      } else if (point) {
        this.map.setView(position(point), 15);
      }
    }
    this.marker?.remove();
    if (point) {
      this.marker = leaflet.circleMarker(position(point), {
        color: '#fffdf5', fillColor: '#a64024', fillOpacity: 1, radius: 8,
      }).addTo(this.map);
    }
  }

  destroy(): void { this.map.remove(); }
}
