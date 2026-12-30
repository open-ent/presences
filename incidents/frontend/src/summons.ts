/** Convocations d'élèves : libellés, formulaire, états, adresse préremplie (fonctions pures, testables). */

export type SummonsState = 'PLANNED' | 'HONORED' | 'NOT_HONORED' | 'CANCELLED';
export type SummonsOrigin = 'ABSENCE' | 'PUNISHMENT' | 'SANCTION' | 'RECORD' | 'LIST';

export const STATES: SummonsState[] = ['PLANNED', 'HONORED', 'NOT_HONORED', 'CANCELLED'];
export const ORIGINS: SummonsOrigin[] = ['ABSENCE', 'PUNISHMENT', 'SANCTION', 'RECORD', 'LIST'];

/** Textes français, repris dans i18n/fr.json et i18n/en.json sous « incidents.summons.<clé> » (vérifié par un test). */
export const LABELS = {
  title: 'Convocations',
  intro: "Convoquez un ou plusieurs élèves à un rendez-vous dans l'établissement. L'élève et ses responsables qui ont accès au suivi de leur enfant (absences, incidents) sont avertis dans l'espace numérique de travail à la création, si la date ou le lieu change, et en cas d'annulation. Aucun courriel n'est envoyé.",
  new: 'Nouvelle convocation',
  edit: 'Modifier la convocation',
  summon: 'Convoquer',
  students: 'Élèves à convoquer',
  'students.help': "Saisissez au moins deux lettres du nom, puis choisissez l'élève. Chaque élève reçoit sa propre convocation. Exemple : trois élèves choisis donnent trois convocations à la même heure.",
  student: 'Élève',
  date: 'Date',
  time: 'Heure',
  'date.help': "Jour et heure auxquels l'élève doit se présenter, à l'heure de l'établissement. Exemple : le 12 janvier 2027 à 14:30.",
  place: 'Lieu',
  'place.help': "Endroit précis où l'élève est attendu. Exemple : bureau de la vie scolaire, rez-de-chaussée du bâtiment A.",
  reason: 'Motif',
  'reason.help': "Ce motif est lu par l'élève et ses responsables : restez factuel. Exemple : faire le point sur les quatre retards du mois de décembre.",
  'edit.help': "Si la date ou le lieu change, la famille est avertie de nouveau et doit confirmer qu'elle en a pris connaissance.",
  origin: 'Origine',
  'origin.ABSENCE': 'Absence',
  'origin.PUNISHMENT': 'Punition',
  'origin.SANCTION': 'Sanction',
  'origin.RECORD': "Dossier de l'élève",
  'origin.LIST': "Liste d'élèves",
  state: 'État',
  'state.all': 'Tous les états',
  'state.PLANNED': 'Prévue',
  'state.HONORED': 'Honorée',
  'state.NOT_HONORED': 'Non honorée',
  'state.CANCELLED': 'Annulée',
  'action.PLANNED': 'Remettre à « prévue »',
  'action.HONORED': "L'élève est venu",
  'action.NOT_HONORED': "L'élève n'est pas venu",
  'action.CANCELLED': 'Annuler la convocation',
  'cancel.confirm': 'Annuler cette convocation ? La famille sera avertie et cette annulation est définitive.',
  convener: 'Convoqué par',
  read: 'Prise de connaissance',
  'read.student': 'Élève :',
  'read.family': 'Responsables :',
  'read.none': 'pas encore',
  from: 'Du',
  to: 'Au',
  'filter.student': 'Rechercher un élève',
  actions: 'Actions',
  change: 'Modifier',
  save: 'Enregistrer',
  close: 'Fermer sans enregistrer',
  loading: 'Chargement…',
  empty: 'Aucune convocation ne correspond à ces critères.',
  created: 'La convocation est enregistrée. La famille en est avertie.',
  updated: 'La convocation est modifiée.',
  saved: 'La convocation est enregistrée.',
  'without.guardian': "Aucun responsable n'a pu être averti pour :",
  'without.guardian.help': "L'élève, lui, est averti. Prévenez la famille par un autre moyen, par exemple par téléphone. Causes possibles : aucun responsable n'est rattaché à l'élève, ou son compte n'a pas accès au suivi de l'enfant.",
  failed: "L'opération a échoué. Réessayez dans un instant.",
  'no.right': "Votre compte ne permet pas de convoquer des élèves. Il faut pouvoir saisir une punition ou une sanction dans cet établissement.",
  'error.students': 'Choisissez au moins un élève.',
  'error.single': "Une punition ou une sanction ne concerne qu'un élève : gardez un seul élève.",
  'error.date': "Indiquez la date et l'heure de la convocation.",
  'error.past': 'La date de la convocation est déjà passée.',
  'error.place': 'Indiquez le lieu de la convocation.',
  'error.reason': 'Indiquez le motif de la convocation.',
  'family.title': 'Mes convocations',
  'family.intro': "Vous trouvez ici les convocations dans l'établissement. Confirmez que vous en avez pris connaissance : l'établissement voit la date de votre confirmation. Exemple : un parent et l'élève confirment chacun de leur côté.",
  'family.empty': 'Aucune convocation.',
  'family.confirm': "J'ai pris connaissance",
  'family.confirmed': 'Pris connaissance le',
} as const;

export type LabelKey = keyof typeof LABELS;

/** Convocation renvoyée par le serveur. Dates à l'heure de l'établissement, sans fuseau : « 2027-01-12T14:30:00 ». */
export interface Summons {
  id: number;
  structure_id: string;
  student_id: string;
  student_name: string;
  class_name: string;
  date: string;
  place: string;
  reason: string;
  convener_id: string;
  convener_name: string;
  origin_type: SummonsOrigin | null;
  origin_id: string | null;
  state: SummonsState;
  student_read_at: string | null;
  family_read_at: string | null;
}

export interface SummonsPage { page: number; page_count: number; total: number; all: Summons[] }

/** Réponse à une création, une modification ou une annulation : noms des élèves dont aucun responsable n'a pu être averti. */
export interface SummonsNotice { without_guardian?: string[] }

export interface PickedName { id: string; name: string }

export interface SummonsForm {
  students: PickedName[];
  date: string;
  time: string;
  place: string;
  reason: string;
  origin: SummonsOrigin | null;
  originId: string | null;
  /** Convocation en cours de modification (élève et origine figés). */
  editing?: Summons;
}

export const emptySummons = (): SummonsForm => ({ students: [], date: '', time: '', place: '', reason: '', origin: null, originId: null });

export const formFromSummons = (s: Summons): SummonsForm => ({
  students: [{ id: s.student_id, name: s.student_name }],
  date: s.date.slice(0, 10),
  time: s.date.slice(11, 16),
  place: s.place,
  reason: s.reason,
  origin: s.origin_type,
  originId: s.origin_id,
  editing: s,
});

/** Heure de l'établissement (métropole), quel que soit le réglage du navigateur. Exemple : 13:30 UTC en janvier → « 2027-01-12T14:30 ». */
export function schoolNow(ref: Date = new Date()): string {
  const parts = new Intl.DateTimeFormat('en-GB', { timeZone: 'Europe/Paris', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).formatToParts(ref);
  const v = (type: string) => parts.find((p) => p.type === type)?.value ?? '';
  return `${v('year')}-${v('month')}-${v('day')}T${v('hour')}:${v('minute')}`;
}

/** Première erreur de saisie, null si le formulaire est complet. Le serveur refait les mêmes contrôles. */
export function summonsError(f: SummonsForm, now: string = schoolNow()): 'students' | 'single' | 'date' | 'past' | 'place' | 'reason' | null {
  if (f.students.length === 0) return 'students';
  if (!f.editing && f.originId && (f.origin === 'PUNISHMENT' || f.origin === 'SANCTION') && f.students.length > 1) return 'single';
  if (!f.date || !f.time) return 'date';
  // Corriger le motif d'une convocation déjà passée reste possible tant que sa date ne change pas.
  const moved = !f.editing || f.editing.date.slice(0, 16) !== `${f.date}T${f.time}`;
  if (moved && f.date < now.slice(0, 10)) return 'past';
  if (!f.place.trim()) return 'place';
  if (!f.reason.trim()) return 'reason';
  return null;
}

/** Corps envoyé : les élèves et l'origine ne figurent qu'à la création. */
export function summonsBody(f: SummonsForm): Record<string, unknown> {
  const body: Record<string, unknown> = { date: `${f.date}T${f.time}`, place: f.place.trim(), reason: f.reason.trim() };
  if (f.editing) return body;
  body.student_ids = f.students.map((s) => s.id);
  if (f.origin) body.origin_type = f.origin;
  if (f.origin && f.originId) body.origin_id = f.originId;
  return body;
}

/** États proposés depuis l'état actuel. « Non honorée » n'apparaît qu'une fois l'heure passée ; une annulation est définitive. */
export function nextStates(s: Pick<Summons, 'state' | 'date'>, now: string = schoolNow()): SummonsState[] {
  const past = s.date.slice(0, 16) <= now;
  switch (s.state) {
    case 'PLANNED':
      return past ? ['HONORED', 'NOT_HONORED', 'CANCELLED'] : ['HONORED', 'CANCELLED'];
    case 'HONORED':
      return past ? ['NOT_HONORED', 'PLANNED'] : ['PLANNED'];
    case 'NOT_HONORED':
      return ['HONORED', 'PLANNED'];
    default:
      return [];
  }
}

/** « 2027-01-12T14:30:00 » → « 12/01/2027 à 14:30 » ; vide si absent. */
export function dateTimeFr(value: string | null | undefined): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}:\d{2})/.exec(value ?? '');
  return m ? `${m[3]}/${m[2]}/${m[1]} à ${m[4]}` : '';
}

/** Critères de la liste. Exemple : start=2026-09-01&end=2027-08-31&state=PLANNED&student_id=e1&page=0. */
export function summonsParams(c: { start: string; end: string; state: SummonsState | ''; studentIds: string[]; page: number }): string {
  const p = new URLSearchParams();
  if (c.start) p.set('start', c.start);
  if (c.end) p.set('end', c.end);
  if (c.state) p.set('state', c.state);
  c.studentIds.forEach((id) => p.append('student_id', id));
  p.set('page', String(c.page));
  return p.toString();
}

export interface SummonsPrefill { students: PickedName[]; origin: SummonsOrigin | null; originId: string | null; structureId: string | null }

const decode = (v: string) => {
  try {
    return decodeURIComponent(v);
  } catch {
    return v;
  }
};

/**
 * Lecture de l'adresse préremplie `#/convocations?students=id~nom,id~nom&origin=ABSENCE&origin_id=12&structure=…`.
 * Seul `students` est obligatoire ; un identifiant sans nom reste utilisable ; une origine inconnue est ignorée.
 */
export function summonsPrefill(params: URLSearchParams): SummonsPrefill | null {
  const students = (params.get('students') ?? '').split(',').filter(Boolean).map((entry) => {
    const [id, ...rest] = entry.split('~');
    return { id, name: rest.length > 0 ? decode(rest.join('~')) : id };
  }).filter((s, i, all) => s.id && all.findIndex((x) => x.id === s.id) === i);
  if (students.length === 0) return null;
  const origin = ORIGINS.find((o) => o === params.get('origin')) ?? null;
  return { students, origin, originId: origin ? params.get('origin_id') || null : null, structureId: params.get('structure') || null };
}

/** Adresse d'ouverture du formulaire prérempli (chemin interne au module), relue par `summonsPrefill`. */
export function summonsLink(p: { students: PickedName[]; origin?: SummonsOrigin; originId?: string; structureId?: string }): string {
  // Le nom est encodé une première fois : il peut contenir une virgule ou un « ~ », qui séparent les élèves.
  const q = new URLSearchParams({ students: p.students.map((s) => `${s.id}~${encodeURIComponent(s.name)}`).join(',') });
  if (p.origin) q.set('origin', p.origin);
  if (p.origin && p.originId) q.set('origin_id', p.originId);
  if (p.structureId) q.set('structure', p.structureId);
  return `/convocations?${q.toString()}`;
}

/** Compte de la famille : l'élève ou un responsable. */
export const isFamilyType = (type: string | undefined): boolean => type === 'ELEVE' || type === 'PERSRELELEVE';

/** Date de confirmation du côté de l'utilisateur : celle de l'élève pour un élève, celle des responsables sinon. */
export const ownReadAt = (s: Pick<Summons, 'student_read_at' | 'family_read_at'>, type: string | undefined): string | null =>
  (type === 'ELEVE' ? s.student_read_at : s.family_read_at) ?? null;
