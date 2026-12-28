import { describe, expect, it } from 'vitest';

import { formatDuration, missedShare, normalizeMissedHours } from './missedHours';

describe('formatDuration', () => {
  it('affiche heures et minutes', () => {
    expect(formatDuration(90)).toBe('1 h 30');
    expect(formatDuration(125)).toBe('2 h 05');
  });
  it('omet les minutes nulles', () => {
    expect(formatDuration(120)).toBe('2 h');
    expect(formatDuration(0)).toBe('0 h');
  });
  it('ramène une valeur négative ou absente à zéro', () => {
    expect(formatDuration(-5)).toBe('0 h');
    expect(formatDuration(undefined as unknown as number)).toBe('0 h');
  });
});

describe('missedShare', () => {
  it('calcule le pourcentage entier', () => {
    expect(missedShare(90, 480)).toBe(19);
  });
  it('vaut 0 sans heures de classe', () => {
    expect(missedShare(0, 0)).toBe(0);
  });
});

describe('normalizeMissedHours', () => {
  it('complète une réponse vide', () => {
    expect(normalizeMissedHours(undefined)).toEqual({ subjects: [], total: { class_minutes: 0, missed_minutes: 0 } });
  });
  it('conserve une matière sans identifiant', () => {
    const r = normalizeMissedHours({ subjects: [{ subject_id: null, name: '', class_minutes: 60, missed_minutes: 0 }], total: { class_minutes: 60, missed_minutes: 0 } });
    expect(r.subjects[0].subject_id).toBeNull();
    expect(r.total.class_minutes).toBe(60);
  });
});
