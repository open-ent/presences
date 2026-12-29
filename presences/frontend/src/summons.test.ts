import { describe, expect, it } from 'vitest';

import { distinctStudents, summonsLink } from './summons';

describe('convocations', () => {
  it('ouvre le formulaire du module Incidents avec l’élève et l’absence d’origine', () => {
    expect(summonsLink({ students: [{ id: 'e1', name: 'DUPONT Léa' }], origin: 'ABSENCE', originId: '12', structureId: 's1' }))
      .toBe('/incidents?ui=react#/convocations?students=e1%7EDUPONT%2520L%25C3%25A9a&origin=ABSENCE&origin_id=12&structure=s1');
  });
  it('garde séparés deux élèves dont le nom contient une virgule', () => {
    const q = new URLSearchParams(summonsLink({ students: [{ id: 'e1', name: 'A, b' }, { id: 'e2', name: 'C' }], origin: 'LIST', structureId: 's1' }).split('/convocations?')[1]);
    expect(q.get('students')).toBe('e1~A%2C%20b,e2~C');
    expect(q.get('origin_id')).toBeNull();
  });
  it('ne convoque qu’une fois un élève coché sur plusieurs lignes', () => {
    const row = (studentId: string, studentName: string) => ({ studentId, studentName });
    expect(distinctStudents([row('e1', 'Léa'), row('e2', 'Tom'), row('e1', 'Léa'), row('', 'Inconnu')])).toEqual([{ id: 'e1', name: 'Léa' }, { id: 'e2', name: 'Tom' }]);
  });
});
