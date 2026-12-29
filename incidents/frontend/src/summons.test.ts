import { describe, expect, it } from 'vitest';
import enJson from '../../src/main/resources/i18n/en.json';
import frJson from '../../src/main/resources/i18n/fr.json';
import { LABELS, Summons, SummonsForm, dateTimeFr, emptySummons, formFromSummons, isFamilyType, nextStates, ownReadAt, schoolNow, summonsBody, summonsError, summonsLink, summonsParams, summonsPrefill } from './summons';

const NOW = '2027-01-12T16:00';
const form = (over: Partial<SummonsForm> = {}): SummonsForm => ({ ...emptySummons(), students: [{ id: 'e1', name: 'Robin Mattéo' }], date: '2027-01-13', time: '14:30', place: 'Bureau 3', reason: 'Retards', ...over });
const summons = (over: Partial<Summons> = {}): Summons => ({
  id: 7, structure_id: 'A', student_id: 'e1', student_name: 'Robin Mattéo', class_name: '4A', date: '2027-01-11T14:30:00', place: 'Bureau 3', reason: 'Retards',
  convener_id: 'c', convener_name: 'Martin Claire', origin_type: 'PUNISHMENT', origin_id: 'p1', state: 'PLANNED', student_read_at: null, family_read_at: null, ...over,
});

describe('convocations', () => {
  it('signale la première saisie manquante', () => {
    expect(summonsError(form(), NOW)).toBeNull();
    expect(summonsError(form({ students: [] }), NOW)).toBe('students');
    expect(summonsError(form({ time: '' }), NOW)).toBe('date');
    expect(summonsError(form({ date: '2027-01-11' }), NOW)).toBe('past');
    expect(summonsError(form({ date: '2027-01-12', time: '08:00' }), NOW)).toBeNull();
    expect(summonsError(form({ place: '  ' }), NOW)).toBe('place');
    expect(summonsError(form({ reason: '' }), NOW)).toBe('reason');
  });
  it('refuse plusieurs élèves pour une punition d’origine, pas pour une liste', () => {
    const students = [{ id: 'e1', name: 'A' }, { id: 'e2', name: 'B' }];
    expect(summonsError(form({ students, origin: 'SANCTION', originId: 'p1' }), NOW)).toBe('single');
    expect(summonsError(form({ students, origin: 'LIST' }), NOW)).toBeNull();
  });
  it('laisse corriger le motif d’une convocation passée, pas la déplacer dans le passé', () => {
    const edited = formFromSummons(summons());
    expect(edited).toMatchObject({ date: '2027-01-11', time: '14:30', place: 'Bureau 3' });
    expect(summonsError({ ...edited, reason: 'Autre' }, NOW)).toBeNull();
    expect(summonsError({ ...edited, time: '15:00' }, NOW)).toBe('past');
  });
  it('construit le corps de création et de modification', () => {
    expect(summonsBody(form({ origin: 'ABSENCE', originId: '12', place: ' Bureau 3 ' }))).toEqual({ student_ids: ['e1'], date: '2027-01-13T14:30', place: 'Bureau 3', reason: 'Retards', origin_type: 'ABSENCE', origin_id: '12' });
    expect(summonsBody(form())).not.toHaveProperty('origin_type');
    expect(summonsBody(formFromSummons(summons()))).toEqual({ date: '2027-01-11T14:30', place: 'Bureau 3', reason: 'Retards' });
  });
  it('propose les états possibles', () => {
    expect(nextStates(summons(), NOW)).toEqual(['HONORED', 'NOT_HONORED', 'CANCELLED']);
    expect(nextStates(summons({ date: '2027-01-13T14:30:00' }), NOW)).toEqual(['HONORED', 'CANCELLED']);
    expect(nextStates(summons({ state: 'HONORED' }), NOW)).toEqual(['NOT_HONORED', 'PLANNED']);
    expect(nextStates(summons({ state: 'CANCELLED' }), NOW)).toEqual([]);
  });
  it('donne l’heure de l’établissement en hiver et en été', () => {
    expect(schoolNow(new Date('2027-01-12T13:30:00Z'))).toBe('2027-01-12T14:30');
    expect(schoolNow(new Date('2027-06-30T22:30:00Z'))).toBe('2027-07-01T00:30');
  });
  it('formate les dates', () => {
    expect(dateTimeFr('2027-01-12T14:30:00')).toBe('12/01/2027 à 14:30');
    expect(dateTimeFr(null)).toBe('');
  });
  it('construit les critères de liste', () => {
    expect(summonsParams({ start: '2026-09-01', end: '', state: 'PLANNED', studentIds: ['e1', 'e2'], page: 1 })).toBe('start=2026-09-01&state=PLANNED&student_id=e1&student_id=e2&page=1');
  });
  it('relit l’adresse préremplie qu’il a construite', () => {
    const students = [{ id: 'e1', name: 'Du Pont, Zoé ~ 100 %' }, { id: 'e2', name: 'Robin' }];
    const link = summonsLink({ students, origin: 'ABSENCE', originId: '12', structureId: 'A' });
    expect(summonsPrefill(new URLSearchParams(link.split('?')[1]))).toEqual({ students, origin: 'ABSENCE', originId: '12', structureId: 'A' });
  });
  it('tolère une adresse préremplie incomplète', () => {
    expect(summonsPrefill(new URLSearchParams(''))).toBeNull();
    expect(summonsPrefill(new URLSearchParams('students=e1,e1,~x&origin=AUTRE&origin_id=9'))).toEqual({ students: [{ id: 'e1', name: 'e1' }], origin: null, originId: null, structureId: null });
    expect(summonsPrefill(new URLSearchParams([['students', 'e1~100%']]))?.students).toEqual([{ id: 'e1', name: '100%' }]);
  });
  it('choisit l’accusé du bon côté', () => {
    const s = { student_read_at: 'x', family_read_at: null };
    expect(ownReadAt(s, 'ELEVE')).toBe('x');
    expect(ownReadAt(s, 'PERSRELELEVE')).toBeNull();
    expect(isFamilyType('ELEVE')).toBe(true);
    expect(isFamilyType('ENSEIGNANT')).toBe(false);
  });
  it('a tous ses libellés dans les fichiers de langue', () => {
    const fr = frJson as Record<string, string>;
    const en = enJson as Record<string, string>;
    for (const [key, text] of Object.entries(LABELS)) {
      expect(fr[`incidents.summons.${key}`]).toBe(text);
      expect(en[`incidents.summons.${key}`], key).toBeTruthy();
    }
  });
});
