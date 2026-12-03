import { describe, expect, it } from 'vitest';
import { civilDate, durationLabel, torontoOffsetDateTime } from './time';

describe('calendrier du club', () => {
  it('conserve la date de Toronto et son décalage été/hiver', () => {
    expect(civilDate('2027-07-01T01:00:00Z')).toBe('2027-06-30');
    expect(torontoOffsetDateTime('2027-01-12T10:15')).toBe('2027-01-12T10:15:00-05:00');
    expect(torontoOffsetDateTime('2027-07-12T10:15')).toBe('2027-07-12T10:15:00-04:00');
  });

  it('écarte les heures inexistantes et les heures répétées par le changement d’heure', () => {
    expect(() => torontoOffsetDateTime('2027-03-14T02:30')).toThrow('ambiguë ou inexistante');
    expect(() => torontoOffsetDateTime('2027-11-07T01:30')).toThrow('ambiguë ou inexistante');
  });

  it('formate les durées ISO envoyées par Spring', () => {
    expect(durationLabel('PT2H30M')).toBe('2 h 30 min');
    expect(durationLabel('P1DT15M')).toBe('24 h 15 min');
  });
});
