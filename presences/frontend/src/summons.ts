/** Écran d'où part la convocation ; le module Incidents l'affiche dans la colonne « Origine ». */
export type SummonsOrigin = 'ABSENCE' | 'RECORD' | 'LIST';

interface Student { id: string; name: string }

/** Élèves distincts, dans l'ordre. Ex. trois absences cochées, dont deux de Léa → Léa et Tom. */
export function distinctStudents(rows: Array<{ studentId: string; studentName: string }>): Student[] {
  const seen = new Map<string, string>();
  for (const r of rows) if (r.studentId && !seen.has(r.studentId)) seen.set(r.studentId, r.studentName);
  return [...seen].map(([id, name]) => ({ id, name }));
}

/**
 * Formulaire de convocation du module Incidents, déjà rempli ; adresse relue par `summonsPrefill` de ce module.
 * Le nom est encodé une première fois : il peut contenir une virgule ou un « ~ », qui séparent les élèves.
 */
export function summonsLink(p: { students: Student[]; origin: SummonsOrigin; originId?: string; structureId: string }): string {
  const q = new URLSearchParams({ students: p.students.map((s) => `${s.id}~${encodeURIComponent(s.name)}`).join(','), origin: p.origin });
  if (p.originId) q.set('origin_id', p.originId);
  q.set('structure', p.structureId);
  return `/incidents?ui=react#/convocations?${q.toString()}`;
}
