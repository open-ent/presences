/** Punitions et sanctions : catégories, formulaire de création, corps des requêtes (fonctions pures, testables). */

export type CategoryId = 1 | 2 | 3 | 4;
/** 1 travail supplémentaire, 2 retenue, 3 blâme, 4 exclusion. */
export const CATEGORY_LABEL: Record<CategoryId, string> = { 1: 'Travail supplémentaire', 2: 'Retenue', 3: 'Blâme', 4: 'Exclusion' };

/** Fichier joint au travail à faire (déjà déposé sur le serveur). Exemple : { id: '5f3a', name: 'exercices.pdf', contentType: 'application/pdf', size: 204800 }. */
export interface Attachment { id: string; name: string; contentType: string; size: number }

/** Limites contrôlées aussi par le serveur : 3 fichiers par punition, 10 Mo par fichier. */
export const MAX_ATTACHMENTS = 3;
export const MAX_ATTACHMENT_BYTES = 10 * 1024 * 1024;

/** Taille lisible. Exemples : 512 → « 512 octets » ; 204800 → « 200 Ko » ; 5 242 880 → « 5 Mo » ; 1 572 864 → « 1,5 Mo ». */
export function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} octet${bytes > 1 ? 's' : ''}`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} Ko`;
  return `${(Math.round((bytes / (1024 * 1024)) * 10) / 10).toString().replace('.', ',')} Mo`;
}

/** Adresse d'ouverture d'un fichier joint (réservée à l'élève, ses responsables et au personnel). */
export const attachmentUrl = (punishmentId: string, fileId: string): string => `/incidents/punishments/${punishmentId}/attachments/${fileId}`;

/** Fichiers joints d'un champ « fields » de punition (format serveur → format écran), liste vide s'il n'y en a pas. */
export function attachmentsOf(fields: unknown): Attachment[] {
  const raw = (fields as { attachments?: unknown } | null | undefined)?.attachments;
  if (!Array.isArray(raw)) return [];
  return raw
    .filter((a): a is { id: string; name?: string; content_type?: string; size?: number } => typeof a?.id === 'string')
    .map((a) => ({ id: a.id, name: a.name ?? 'fichier', contentType: a.content_type ?? '', size: Number(a.size ?? 0) }));
}

export interface Slot { date: string; startTime: string; endTime: string; place: string; /** Identifiant de la retenue existante (édition). */ id?: string }

/** Absence déclarée en même temps qu'une exclusion. */
export interface AbsenceChoice { enabled: boolean; reasonId: number | null; followed: boolean }

/** Punition en cours d'édition : l'élève, le type et l'auteur ne changent pas. */
export interface Editing { id: string; groupedId?: string; ownerId: string; studentId: string; studentName: string; processed: boolean }

export interface PunishmentForm {
  typeId: number | null;
  categoryId: CategoryId | null;
  /** Libellé du type choisi (sert à reconnaître l'exclusion définitive, qui n'admet pas de sursis). */
  typeLabel: string;
  structureId: string;
  studentIds: string[];
  description: string;
  /** Travail supplémentaire : date de remise (YYYY-MM-DD) et consigne. */
  delayDate: string;
  instruction: string;
  /** Travail supplémentaire : fichiers joints au travail à faire (3 au plus). */
  attachments: Attachment[];
  /** Retenue : créneaux. */
  slots: Slot[];
  /** Exclusion : début/fin (YYYY-MM-DD) et présence obligatoire. */
  excludeStart: string;
  excludeEnd: string;
  mandatoryPresence: boolean;
  /** Exclusion avec sursis et durée du sursis en jours (texte saisi ; ex. « 3 »). */
  suspended: boolean;
  suspendedDays: string;
  absence: AbsenceChoice;
  editing?: Editing;
  /** Incident auquel la punition est rattachée (création depuis un incident). */
  incidentId?: number;
}

export const emptySlot = (): Slot => ({ date: '', startTime: '', endTime: '', place: '' });

export const emptyForm = (structureId: string): PunishmentForm => ({
  typeId: null,
  categoryId: null,
  typeLabel: '',
  structureId,
  studentIds: [],
  description: '',
  delayDate: '',
  instruction: '',
  attachments: [],
  slots: [emptySlot()],
  excludeStart: '',
  excludeEnd: '',
  mandatoryPresence: false,
  suspended: false,
  suspendedDays: '',
  absence: { enabled: false, reasonId: null, followed: true },
});

/**
 * Exclusion définitive ? Aucun indicateur n'existe en base (l'identifiant du type diffère par établissement et le
 * libellé est modifiable) : on reconnaît le mot « définitive » dans le libellé, sans tenir compte des accents ni de la casse.
 * Exemples : « Exclusion définitive » → vrai ; « EXCLUSION DEFINITIVE » → vrai ; « Exclusion temporaire » → faux.
 */
export function isDefinitiveType(label: string | undefined): boolean {
  return (label ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().includes('definitive');
}

/**
 * Durée d'une exclusion en jours CALENDAIRES, début et fin inclus (dates « AAAA-MM-JJ »), 0 si une date manque ou est invalide.
 * Exemples : 02/11 → 06/11 = 5 jours ; 02/11 → 02/11 = 1 jour ; fin avant début = 0.
 */
export function exclusionDays(start: string, end: string): number {
  if (!/^\d{4}-\d{2}-\d{2}/.test(start) || !/^\d{4}-\d{2}-\d{2}/.test(end)) return 0;
  const d = (v: string) => Date.UTC(Number(v.slice(0, 4)), Number(v.slice(5, 7)) - 1, Number(v.slice(8, 10)));
  const n = Math.round((d(end) - d(start)) / 86400000) + 1;
  return n >= 1 ? n : 0;
}

const sec = (date: string, time: string) => `${date} ${time.length === 5 ? `${time}:00` : time}`;

/** Durée de sursis saisie → entier ≥ 1, sinon null. Exemples : « 3 » → 3 ; « 0 », « », « 2,5 » → null. */
export function suspendedDaysValue(v: string): number | null {
  return /^\d+$/.test(v.trim()) && Number(v) >= 1 ? Number(v) : null;
}

/** Message d'erreur du formulaire (clé d'affichage), `null` si la saisie est complète. */
export function formError(f: PunishmentForm): string | null {
  if (f.typeId === null || f.categoryId === null) return 'type';
  if (f.studentIds.length === 0) return 'students';
  if (f.categoryId === 1 && !f.delayDate) return 'delay';
  if (f.categoryId === 1 && f.attachments.length > MAX_ATTACHMENTS) return 'attachments-max';
  if (f.categoryId === 2) {
    if (f.slots.length === 0) return 'slots';
    for (const s of f.slots) {
      if (!s.date || !s.startTime || !s.endTime) return 'slots';
      if (s.endTime <= s.startTime) return 'slot-order';
    }
  }
  if (f.categoryId === 4) {
    if (!f.excludeStart || !f.excludeEnd) return 'period';
    if (f.excludeEnd < f.excludeStart) return 'period-order';
    if (f.suspended) {
      if (isDefinitiveType(f.typeLabel)) return 'suspension-definitive';
      const days = suspendedDaysValue(f.suspendedDays);
      if (days === null) return 'suspension';
      if (days > exclusionDays(f.excludeStart, f.excludeEnd)) return 'suspension-max';
    }
  }
  return null;
}

const absencePart = (f: PunishmentForm) => (f.absence.enabled ? { absence: { reason_id: f.absence.reasonId, followed: f.absence.followed } } : {});

/** Sursis : envoyé seulement s'il est coché, pour qu'une exclusion sans sursis garde le même corps qu'avant. */
const suspensionPart = (f: PunishmentForm) => (f.suspended ? { suspended: true, suspended_days: suspendedDaysValue(f.suspendedDays) } : {});

/** Fichiers joints au format serveur, seulement s'il y en a. Exemple : [{ id: 'a', name: 'devoir.pdf' }] → { attachments: [{ id: 'a', name: 'devoir.pdf', content_type, size }] }. */
const attachmentsPart = (f: PunishmentForm) =>
  f.attachments.length > 0 ? { attachments: f.attachments.map((a) => ({ id: a.id, name: a.name, content_type: a.contentType, size: a.size })) } : {};

/** Corps de POST /incidents/punishments (« fields » : tableau pour la retenue, objet sinon). */
export function createBody(f: PunishmentForm): Record<string, unknown> {
  const base = { structure_id: f.structureId, type_id: f.typeId, student_ids: f.studentIds, description: f.description, ...(f.incidentId ? { incident_id: f.incidentId } : {}) };
  switch (f.categoryId) {
    case 1:
      // Sans fichier, le corps reste identique à celui d'avant (pas de champ « attachments »).
      return { ...base, fields: { delay_at: sec(f.delayDate, '00:00:00'), instruction: f.instruction, ...attachmentsPart(f) } };
    case 2:
      return { ...base, fields: f.slots.map((s) => ({ start_at: sec(s.date, s.startTime), end_at: sec(s.date, s.endTime), place: s.place })) };
    case 4:
      return {
        ...base,
        fields: { start_at: sec(f.excludeStart, '00:00:00'), end_at: sec(f.excludeEnd, '23:59:59'), mandatory_presence: f.mandatoryPresence, ...suspensionPart(f) },
        ...absencePart(f),
      };
    default:
      return { ...base, fields: {} };
  }
}

/** Une punition telle que renvoyée par GET /punishments (champs utiles). */
export interface RawPunishment {
  id: string;
  grouped_punishment_id?: string;
  structure_id?: string;
  description?: string;
  fields?: unknown;
  processed?: boolean;
  type?: { id?: number; label?: string; type?: string; punishment_category_id?: number };
  owner?: { id?: string; displayName?: string };
  student?: { id?: string; displayName?: string; name?: string; firstName?: string; lastName?: string; classeName?: string };
  created_at?: string;
  acknowledged_at?: string;
  acknowledged_by?: string;
  acknowledged_by_name?: string;
  acknowledged_on_behalf?: boolean;
}

/** Corps de PUT /incidents/punishments pour marquer une punition traitée / non traitée (renvoie l'objet complet). */
export function processBody(p: RawPunishment, processed: boolean): Record<string, unknown> {
  return {
    id: p.id,
    grouped_punishment_id: p.grouped_punishment_id,
    structure_id: p.structure_id,
    description: p.description,
    fields: p.fields,
    type_id: p.type?.id,
    type: p.type,
    owner_id: p.owner?.id,
    student_id: p.student?.id,
    processed,
  };
}

const fr = (d: string) => (/^(\d{4})-(\d{2})-(\d{2})/.exec(d) ? d.replace(/^(\d{4})-(\d{2})-(\d{2}).*/, '$3/$2/$1') : '');
const hm = (d: string) => /[T ](\d{2}:\d{2})/.exec(d)?.[1] ?? '';

/** Détail lisible des champs d'une punition : échéance, créneaux de retenue, période d'exclusion. */
export function fieldsSummary(fields: unknown): string {
  if (Array.isArray(fields)) {
    return fields
      .map((s: { start_at?: string; end_at?: string; place?: string }) => {
        const d = fr(s.start_at ?? '');
        return d ? `${d} ${hm(s.start_at ?? '')}–${hm(s.end_at ?? '')}${s.place ? ` (${s.place})` : ''}` : '';
      })
      .filter(Boolean)
      .join(' ; ');
  }
  const f = (fields ?? {}) as { delay_at?: string; instruction?: string; start_at?: string; end_at?: string; suspended?: boolean; suspended_days?: number };
  // Exemple : « 30/10/2026 — Exercices 3 à 5 — 2 fichiers joints » ; sans fichier, rien n'est ajouté.
  if (f.delay_at) {
    const n = attachmentsOf(fields).length;
    return `${fr(f.delay_at)}${f.instruction ? ` — ${f.instruction}` : ''}${n > 0 ? ` — ${n} fichier${n > 1 ? 's' : ''} joint${n > 1 ? 's' : ''}` : ''}`;
  }
  // Exemple : « 02/11/2026 → 06/11/2026 — avec sursis (3 jours) » ; sans sursis, rien n'est ajouté.
  if (f.start_at && f.end_at) {
    const period = `${fr(f.start_at)} → ${fr(f.end_at)}`;
    if (f.suspended !== true) return period;
    return `${period} — avec sursis${f.suspended_days ? ` (${f.suspended_days} jour${f.suspended_days > 1 ? 's' : ''})` : ''}`;
  }
  return '';
}

export type ProcessFilter = 'all' | 'processed' | 'not';

/** Paramètres de filtre communs à la liste et à l'export. */
export function listParams(structureId: string, start: string, end: string, process: ProcessFilter, typeIds: number[], studentIds: string[] = [], groupIds: string[] = []): string {
  let p = `structure_id=${structureId}&start_at=${start}&end_at=${end}`;
  for (const id of typeIds) p += `&type_id=${id}`;
  for (const id of studentIds) p += `&student_id=${id}`;
  for (const id of groupIds) p += `&group_id=${id}`;
  if (process === 'processed') p += '&process=PROCESSED';
  if (process === 'not') p += '&process=NOT_PROCESSED';
  return p;
}

/** Remplit le formulaire d'édition à partir d'une punition (et, pour une retenue, de toutes celles de son groupe). */
export function formFromPunishment(p: RawPunishment, group: RawPunishment[] = []): PunishmentForm {
  const f = emptyForm(p.structure_id ?? '');
  const cat = (p.type?.punishment_category_id ?? null) as CategoryId | null;
  const out: PunishmentForm = {
    ...f,
    typeId: p.type?.id ?? null,
    categoryId: cat,
    typeLabel: p.type?.label ?? '',
    studentIds: p.student?.id ? [p.student.id] : [],
    description: p.description ?? '',
    editing: { id: p.id, groupedId: p.grouped_punishment_id, ownerId: p.owner?.id ?? '', studentId: p.student?.id ?? '', studentName: p.student?.displayName ?? '', processed: Boolean(p.processed) },
  };
  const fields = (p.fields ?? {}) as { delay_at?: string; instruction?: string; start_at?: string; end_at?: string; mandatory_presence?: boolean; suspended?: boolean; suspended_days?: number };
  if (cat === 1) {
    out.delayDate = (fields.delay_at ?? '').slice(0, 10);
    out.instruction = fields.instruction ?? '';
    out.attachments = attachmentsOf(p.fields);
  } else if (cat === 2) {
    const all = group.length > 0 ? group : [p];
    out.slots = all
      .map((g) => {
        const sf = (g.fields ?? {}) as { start_at?: string; end_at?: string; place?: string };
        return { id: g.id, date: (sf.start_at ?? '').slice(0, 10), startTime: hm(sf.start_at ?? ''), endTime: hm(sf.end_at ?? ''), place: sf.place ?? '' };
      })
      .sort((a, b) => `${a.date} ${a.startTime}`.localeCompare(`${b.date} ${b.startTime}`));
  } else if (cat === 4) {
    out.excludeStart = (fields.start_at ?? '').slice(0, 10);
    out.excludeEnd = (fields.end_at ?? '').slice(0, 10);
    out.mandatoryPresence = Boolean(fields.mandatory_presence);
    out.suspended = fields.suspended === true;
    out.suspendedDays = out.suspended && fields.suspended_days != null ? String(fields.suspended_days) : '';
  }
  return out;
}

/** Corps de PUT /incidents/punishments pour une modification (les créneaux existants gardent leur identifiant). */
export function updateBody(f: PunishmentForm): Record<string, unknown> {
  const e = f.editing as Editing;
  const created = createBody(f);
  const fields = Array.isArray(created.fields) ? (created.fields as Array<Record<string, unknown>>).map((x, i) => (f.slots[i]?.id ? { ...x, id: f.slots[i].id } : x)) : created.fields;
  const body: Record<string, unknown> = {
    id: e.id,
    grouped_punishment_id: e.groupedId,
    structure_id: f.structureId,
    description: f.description,
    fields,
    type_id: f.typeId,
    owner_id: e.ownerId,
    student_id: e.studentId,
    processed: e.processed,
  };
  if (created.absence) body.absence = created.absence;
  return body;
}

/** Une absence d'élève (extrait des champs utiles). */
export interface AbsenceInfo { id?: number; start_date: string; end_date: string; reason_id?: number | null; followed?: boolean }

const sameInstant = (a: string, b: string) => a.replace('T', ' ').slice(0, 19) === b.replace('T', ' ').slice(0, 19);

/**
 * Situation d'un élève vis-à-vis des absences de la période d'exclusion :
 * `none` (rien, on peut en déclarer une), `matching` (une absence exactement sur la période, déjà liée),
 * `anomaly` (plusieurs absences ou une absence qui ne correspond pas : aucune déclaration automatique).
 */
export function absenceStatus(absences: AbsenceInfo[], start: string, end: string): 'none' | 'matching' | 'anomaly' {
  if (absences.length === 0) return 'none';
  if (absences.length === 1 && sameInstant(absences[0].start_date, start) && sameInstant(absences[0].end_date, end)) return 'matching';
  return 'anomaly';
}

/** Élèves qui ont déjà au moins une absence sur la période (pas de nouvelle absence pour eux). */
export const anomalyStudents = (byStudent: Record<string, AbsenceInfo[]>): string[] => Object.keys(byStudent).filter((id) => (byStudent[id] ?? []).length > 0);

/** Un résultat de recherche d'audience : une classe ou un groupe, ou un regroupement (avec les classes qui le composent). */
export interface AudienceHit { id: string; name: string; members?: Array<{ id: string; name: string }> }

/** Un regroupement choisi est remplacé par ses classes (comme l'AngularJS) ; une classe ou un groupe reste tel quel. */
export function audienceSelection(hit: AudienceHit): Array<{ id: string; name: string }> {
  return hit.members && hit.members.length > 0 ? hit.members.map((m) => ({ id: m.id, name: m.name })) : [{ id: hit.id, name: hit.name }];
}

/** Accusé de réception d'une punition : date, auteur, et si le personnel l'a saisi au nom de la famille. */
export interface Acknowledgement { at: string; byName: string; onBehalf: boolean }

/** Accusé lu sur la punition renvoyée par le serveur, null tant que personne n'a pris connaissance. */
export function acknowledgementOf(p: Pick<RawPunishment, 'acknowledged_at' | 'acknowledged_by_name' | 'acknowledged_on_behalf'>): Acknowledgement | null {
  if (!p.acknowledged_at) return null;
  return { at: p.acknowledged_at, byName: p.acknowledged_by_name ?? '', onBehalf: p.acknowledged_on_behalf === true };
}

/**
 * Texte de la colonne « Accusé de réception » (date au format jj/mm/aaaa).
 * Exemples : « Pris connaissance le 12/03/2026 » (par la famille) ; « Saisi par Claire Martin le 12/03/2026 (au nom de la famille) » ; null si rien.
 */
export function acknowledgementLabel(a: Acknowledgement | null, fr: (d?: string) => string): string | null {
  if (!a) return null;
  if (!a.onBehalf) return `Pris connaissance le ${fr(a.at)}`;
  return `Saisi${a.byName ? ` par ${a.byName}` : ''} le ${fr(a.at)} (au nom de la famille)`;
}

/**
 * Nom d'élève affiché dans la liste. Le serveur renvoie `name` (« Nom Prénom »), `lastName` et `firstName`, pas `displayName`.
 * Exemple : { name: 'Robin Mattéo' } → « Robin Mattéo » ; { lastName: 'Robin', firstName: 'Mattéo' } → « Robin Mattéo » ; absent → « ».
 */
export function studentLabel(student: RawPunishment['student']): string {
  if (!student) return '';
  return student.displayName ?? student.name ?? `${student.lastName ?? ''} ${student.firstName ?? ''}`.trim();
}
