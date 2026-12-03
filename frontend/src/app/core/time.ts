const toronto = 'America/Toronto';
const civilFormat = new Intl.DateTimeFormat('sv-SE', {
  timeZone: toronto, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  hourCycle: 'h23',
});
const offsetFormat = new Intl.DateTimeFormat('en-US', { timeZone: toronto, timeZoneName: 'longOffset' });
const dateFormat = new Intl.DateTimeFormat('fr-CA', { timeZone: toronto, dateStyle: 'full' });
const timeFormat = new Intl.DateTimeFormat('fr-CA', { timeZone: toronto, hour: 'numeric', minute: '2-digit' });

export function civilDate(instant: Date | string): string {
  return civilMinute(instant).slice(0, 10);
}

function civilMinute(instant: Date | string): string {
  return civilFormat.format(typeof instant === 'string' ? new Date(instant) : instant).replace(' ', 'T');
}

export function hikeDate(value: string): string { return dateFormat.format(new Date(value)); }
export function hikeTime(value: string): string { return timeFormat.format(new Date(value)); }

export function durationLabel(value: string): string {
  const groups = /^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?)?$/.exec(value);
  if (!groups) return value;
  const hours = Number(groups[1] ?? 0) * 24 + Number(groups[2] ?? 0);
  const minutes = Number(groups[3] ?? 0);
  const seconds = Number(groups[4] ?? 0);
  return [hours && `${hours} h`, minutes && `${minutes} min`, seconds && `${seconds} s`].filter(Boolean).join(' ') || '0 min';
}

export function torontoOffsetDateTime(value: string): string {
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(value)) throw new Error('Indiquez une date et une heure valides.');
  const civilAsUtc = Date.parse(`${value}:00Z`);
  if (!Number.isFinite(civilAsUtc)) throw new Error('Indiquez une date et une heure valides.');
  const offsets = new Set([-1, 0, 1].map(day => offsetFormat.formatToParts(new Date(civilAsUtc + day * 86_400_000))
    .find(part => part.type === 'timeZoneName')?.value.replace('GMT', '')));
  const candidates = [...offsets]
    .filter(offset => offset && /^[+-]\d{2}:\d{2}$/.test(offset))
    .map(offset => `${value}:00${offset}`)
    .filter(candidate => civilMinute(candidate) === value);
  if (candidates.length !== 1) {
    throw new Error('Cette heure locale est ambiguë ou inexistante à Toronto. Choisissez une autre heure.');
  }
  return candidates[0]!;
}
