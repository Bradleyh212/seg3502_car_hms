declare module 'leaflet' {
  type Position = [number, number];
  interface Layer { addTo(map: Map): this; remove(): this }
  interface TileLayer extends Layer { on(event: 'tileerror', callback: () => void): this }
  interface Map {
    setView(point: Position, zoom: number): this;
    fitBounds(points: Position[], options: { padding: Position; maxZoom: number }): this;
    on(event: 'click', callback: (event: { latlng: { lat: number; lng: number } }) => void): this;
    remove(): this;
  }
  export function map(node: HTMLElement, options: { scrollWheelZoom: boolean }): Map;
  export function tileLayer(url: string, options: { attribution: string; maxZoom: number }): TileLayer;
  export function polyline(lines: Position[][], options: { color: string; weight: number }): Layer;
  export function circleMarker(point: Position, options: { color: string; fillColor: string; fillOpacity: number; radius: number }): Layer;
}
