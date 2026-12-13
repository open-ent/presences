import { describe, expect, it } from 'vitest';
import { flattenEvents } from './api';

// Forme de GET /presences/events : une ligne par élève et par jour, `day_history` = un objet par créneau de la grille,
// chaque événement recopié dans tous les créneaux qu'il chevauche (cas réel : grille à l'heure de Pontivy, 1D).
const ev = (id: number, start: string, end: string, extra: Record<string, unknown> = {}) => ({ id, type_id: 1, type: 'event', start_date: start, end_date: end, reason_id: null, counsellor_regularisation: false, ...extra });
const slot = (...events: Array<Record<string, unknown>>) => ({ events });

describe('flattenEvents', () => {
  it("donne une ligne par absence, même si elle couvre plusieurs créneaux de la grille", () => {
    const matin = ev(100, '2026-12-10T08:30:00', '2026-12-10T12:00:00');
    const apresMidi = ev(99, '2026-12-08T13:30:00', '2026-12-08T16:30:00', { reason_id: 7 });
    const data = {
      all: [
        { date: '2026-12-10', student: { id: 'oskar', displayName: 'AZHAN001 Oskar', classeName: 'CE2', day_history: [slot(), slot(matin), slot(matin), slot(matin), slot(matin), slot()] } },
        { date: '2026-12-08', student: { id: 'oskar', displayName: 'AZHAN001 Oskar', classeName: 'CE2', day_history: [slot(), slot(apresMidi), slot(apresMidi), slot(apresMidi), slot()] } },
      ],
    };
    const items = flattenEvents(data, [1]);
    expect(items.map((x) => x.id)).toEqual([100, 99]);
    expect(items[1]).toMatchObject({ date: '2026-12-08', reason_id: 7, start_date: '2026-12-08T13:30:00', end_date: '2026-12-08T16:30:00' });
  });

  it("garde les absences distinctes d'une même journée (une par cours, cas du 2D)", () => {
    const m1 = ev(1, '2026-12-10T08:00:00', '2026-12-10T09:00:00');
    const m2 = ev(2, '2026-12-10T09:00:00', '2026-12-10T11:00:00');
    const data = { all: [{ date: '2026-12-10', student: { id: 's', displayName: 'S', day_history: [slot(m1), slot(m2), slot(m2)] } }] };
    expect(flattenEvents(data, [1]).map((x) => x.id)).toEqual([1, 2]);
  });

  it('ignore les absences prévisionnelles fusionnées dans la frise et les types non demandés', () => {
    const retard = { ...ev(5, '2026-12-10T08:30:00', '2026-12-10T08:40:00'), type_id: 2 };
    const prevue = { id: 5, type: 'absence', start_date: '2026-12-10T08:00:00', end_date: '2026-12-10T17:00:00' };
    const data = { all: [{ date: '2026-12-10', student: { id: 's', displayName: 'S', day_history: [slot(prevue, retard), slot(prevue)] } }] };
    expect(flattenEvents(data, [1])).toEqual([]);
    expect(flattenEvents(data, [2]).map((x) => x.id)).toEqual([5]);
  });
});
