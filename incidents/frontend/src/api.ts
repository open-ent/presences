// Client REST du module Incidents (incidents) — session ENT, même origine.
// Migration AngularJS -> React (CCTP 51C) : lecture des incidents et des punitions/sanctions.

import { partenaireLabel, protagonistesLabel } from './utils';
import { AbsenceInfo, Acknowledgement, Attachment, acknowledgementOf, AudienceHit, PunishmentForm, RawPunishment, attachmentsOf, createBody, studentLabel, fieldsSummary, processBody, updateBody } from './punishments';
import { Summons, SummonsForm, SummonsNotice, SummonsPage, SummonsState, summonsBody } from './summons';

function xsrfHeader(): Record<string, string> {
  const m = typeof document !== 'undefined' ? document.cookie.match(/XSRF-TOKEN=([^;]+)/) : null;
  return m ? { 'X-XSRF-TOKEN': decodeURIComponent(m[1]) } : {};
}

async function json<T>(res: Response): Promise<T> {
  if (!res.ok) throw new Error(String(res.status));
  const text = await res.text();
  return (text ? JSON.parse(text) : null) as T;
}

const base = { credentials: 'include' as const };
const mutHeaders = () => ({ 'Content-Type': 'application/json', ...xsrfHeader() });

// ── Incidents ────────────────────────────────────────────────────────────────────
/** Un incident aplati (libellés résolus en clair) + champs bruts nécessaires au PUT complet. */
export interface Incident {
  id: number;
  date: string;
  description: string;
  processed: boolean;
  typeLabel: string;
  placeLabel: string;
  partnerLabel: string;
  seriousnessLabel: string;
  protagonistes: string;
  /** Incident brut tel que renvoyé par l'API (le PUT valide un body complet). */
  raw: RawIncident;
}

/** Incident brut (sous-ensemble utile de GET /incidents/incidents). */
export interface RawIncident {
  id: number;
  owner?: { id: string };
  structure_id?: string;
  date?: string;
  selected_hour?: boolean;
  description?: string;
  created?: string;
  processed?: boolean;
  place_id?: number;
  partner_id?: number;
  type_id?: number;
  seriousness_id?: number;
  incident_type?: { label?: string } | null;
  place?: { label?: string } | null;
  partner?: { label?: string } | null;
  seriousness?: { label?: string } | null;
  protagonists?: Array<{ user_id?: string; type_id?: number; student?: { displayName?: string }; type?: { label?: string } }>;
}

/** Structure renvoyée par GET /incidents/incidents. */
interface IncidentsResponse {
  all?: RawIncident[];
}

/** Incidents de la structure, aplatis (GET /incidents/incidents). */
/** Une page de résultats : le serveur en sert 20 à la fois. */
export interface Paged<T> {
  items: T[];
  page: number;
  /** Une page suivante existe (la page courante est pleine). */
  hasNext: boolean;
}

export const PAGE_SIZE = 20;

export const getIncidents = async (structureId: string, startDate: string, endDate: string, page = 0): Promise<Paged<Incident>> => {
  const url = `/incidents/incidents?structureId=${structureId}&startDate=${startDate}&endDate=${endDate}&page=${page}`;
  const data = await json<IncidentsResponse>(await fetch(url, base));
  const items = (data.all ?? []).map((i) => ({
    id: i.id,
    date: i.date ?? '',
    description: i.description ?? '',
    processed: Boolean(i.processed),
    typeLabel: i.incident_type?.label ?? '',
    placeLabel: i.place?.label ?? '',
    partnerLabel: partenaireLabel(i.partner?.label),
    seriousnessLabel: i.seriousness?.label ?? '',
    protagonistes: protagonistesLabel(i.protagonists ?? []),
    raw: i,
  }));
  return { items, page, hasNext: (data.all ?? []).length >= PAGE_SIZE };
};

/** URL de l'export CSV des incidents (GET /incidents/incidents/export — téléchargement direct). */
export const incidentsExportUrl = (structureId: string, startDate: string, endDate: string): string =>
  `/incidents/incidents/export?structureId=${structureId}&startDate=${startDate}&endDate=${endDate}`;

// ── Référentiels (types, lieux, partenaires, gravités, types de protagoniste) ─────
/** Entrée de référentiel incidents (label + drapeau caché). */
export interface RefItem {
  id: number;
  label: string;
  hidden?: boolean;
}

const refList = async (url: string): Promise<RefItem[]> =>
  json<RefItem[]>(await fetch(url, base)).then((l) => (l ?? []).filter((x) => !x.hidden));

export const getIncidentTypes = (structureId: string) => refList(`/incidents/types?structureId=${structureId}`);
export const getPlaces = (structureId: string) => refList(`/incidents/places?structureId=${structureId}`);
export const getPartners = (structureId: string) => refList(`/incidents/partners?structureId=${structureId}`);
export const getSeriousnesses = (structureId: string) => refList(`/incidents/seriousnesses?structureId=${structureId}`);
export const getProtagonistTypes = (structureId: string) => refList(`/incidents/protagonists/type?structureId=${structureId}`);

// ── Annuaire élèves (recherche de protagonistes) ──────────────────────────────────
/** Élève de la structure (annuaire). */
export interface Student {
  id: string;
  displayName: string;
  classe?: string;
}

/** Élève trouvé par la recherche : nom d'affichage et première classe. */
export interface StudentHit { id: string; displayName: string; classe?: string }

/** Recherche d'élèves côté serveur (GET /presences/search/students), restreinte aux élèves visibles par le compte. */
export const searchStudents = async (structureId: string, q: string): Promise<StudentHit[]> =>
  json<Array<{ id: string; displayName?: string; firstName?: string; lastName?: string; classesNames?: string[] }>>(
    await fetch(`/presences/search/students?structureId=${structureId}&q=${encodeURIComponent(q.trim())}&field=firstName&field=lastName`, base),
  ).then((arr) => (arr ?? []).map((u) => ({ id: u.id, displayName: u.displayName ?? `${u.lastName ?? ''} ${u.firstName ?? ''}`.trim(), classe: u.classesNames?.[0] })));

/** Crée un incident (POST /incidents/incidents — schéma complet requis). */
export const createIncident = async (data: {
  ownerId: string;
  structureId: string;
  date: string; // ISO local 'YYYY-MM-DDTHH:mm:ss'
  description: string;
  placeId: number;
  partnerId: number;
  typeId: number;
  seriousnessId: number;
  students: Array<{ user_id: string; type_id: number }>;
}): Promise<void> => {
  const body = {
    owner: { id: data.ownerId },
    structure_id: data.structureId,
    date: data.date,
    selected_hour: false,
    description: data.description,
    created: data.date,
    processed: false,
    place_id: data.placeId,
    partner_id: data.partnerId,
    type_id: data.typeId,
    seriousness_id: data.seriousnessId,
    students: data.students,
  };
  const res = await fetch('/incidents/incidents', { ...base, method: 'POST', headers: mutHeaders(), body: JSON.stringify(body) });
  if (!res.ok) throw new Error(String(res.status));
};

// ── Punitions / sanctions ────────────────────────────────────────────────────────
/** Une punition/sanction aplatie. */
export interface Punishment {
  id: string;
  studentName: string;
  typeLabel: string;
  description: string;
  createdAt: string;
  processed: boolean;
  /** Détail lisible (échéance, créneaux, période). */
  details: string;
  /** Fichiers joints au travail à faire (devoir supplémentaire). */
  attachments: Attachment[];
  /** Accusé de réception (null : personne n'a encore pris connaissance). */
  acknowledgement: Acknowledgement | null;
  /** Objet serveur complet, renvoyé tel quel lors d'une mise à jour. */
  raw: RawPunishment;
}

/** Punitions/sanctions de la structure (GET /incidents/punishments) ; `params` vient de `listParams`. */
export const getPunishments = async (params: string, page = 0): Promise<Paged<Punishment>> => {
  const data = await json<{ all?: RawPunishment[] }>(await fetch(`/incidents/punishments?${params}&page=${page}`, base));
  const items = (data.all ?? []).map((p) => ({
    id: p.id,
    studentName: studentLabel(p.student),
    typeLabel: p.type?.label ?? '',
    description: p.description ?? '',
    createdAt: p.created_at ?? '',
    processed: Boolean(p.processed),
    details: fieldsSummary(p.fields),
    attachments: attachmentsOf(p.fields),
    acknowledgement: acknowledgementOf(p),
    raw: p,
  }));
  return { items, page, hasNext: (data.all ?? []).length >= PAGE_SIZE };
};

/** Export CSV des punitions (GET /incidents/punishments/export, mêmes critères que la liste). */
export const punishmentsExportUrl = (params: string): string => `/incidents/punishments/export?${params}`;

/** Refus d'une règle métier (HTTP 400) : le serveur renvoie { error: « message en français » }, repris tel quel à l'écran. */
async function rejection(res: Response): Promise<Error> {
  const body = res.status === 400 ? ((await res.json().catch(() => null)) as { error?: string } | null) : null;
  const err = new Error(body?.error ?? String(res.status));
  if (body?.error) err.name = 'PunishmentRejected';
  return err;
}

/**
 * Dépose un fichier (POST /incidents/punishments/attachments) et renvoie sa description. Le serveur ne l'accepte dans une
 * punition que s'il a été déposé ici. Exemple : exercices.pdf de 200 Ko → { id, name: 'exercices.pdf', size: 204800, … }.
 */
export const uploadAttachment = async (file: File): Promise<Attachment> => {
  const data = new FormData();
  data.append('file', file);
  const res = await fetch('/incidents/punishments/attachments', { ...base, method: 'POST', headers: xsrfHeader(), body: data });
  if (!res.ok) {
    const err = new Error(`Le fichier « ${file.name} » n'a pas pu être enregistré (10 Mo au plus par fichier).`);
    err.name = 'PunishmentRejected';
    throw err;
  }
  const saved = await json<{ id: string; name?: string; content_type?: string; size?: number }>(res);
  return { id: saved.id, name: saved.name ?? file.name, contentType: saved.content_type ?? file.type, size: Number(saved.size ?? file.size) };
};

/** Crée des punitions (une par élève) : POST /incidents/punishments. */
export const createPunishment = async (form: PunishmentForm): Promise<void> => {
  const res = await fetch('/incidents/punishments', { ...base, method: 'POST', headers: mutHeaders(), body: JSON.stringify(createBody(form)) });
  if (!res.ok) throw await rejection(res);
};

/** Marque une punition traitée / non traitée : PUT /incidents/punishments. */
export const setPunishmentProcessed = async (p: RawPunishment, processed: boolean): Promise<void> => {
  const res = await fetch('/incidents/punishments', { ...base, method: 'PUT', headers: mutHeaders(), body: JSON.stringify(processBody(p, processed)) });
  if (!res.ok) throw new Error(String(res.status));
};

/**
 * Saisie, par le personnel, de l'accusé de réception au nom de la famille : PUT /incidents/punishments/:id/acknowledge/staff.
 * Si un accusé existe déjà, il est conservé (le serveur répond already = true).
 */
export const acknowledgePunishmentOnBehalf = async (punishmentId: string): Promise<{ already: boolean }> => {
  const res = await fetch(`/incidents/punishments/${encodeURIComponent(punishmentId)}/acknowledge/staff`, { ...base, method: 'PUT', headers: mutHeaders() });
  if (!res.ok) throw new Error(String(res.status));
  const body = (await res.json().catch(() => ({}))) as { already?: boolean };
  return { already: body.already === true };
};

/** Modifie une punition : PUT /incidents/punishments (corps complet). */
export const updatePunishment = async (form: PunishmentForm): Promise<void> => {
  const res = await fetch('/incidents/punishments', { ...base, method: 'PUT', headers: mutHeaders(), body: JSON.stringify(updateBody(form)) });
  if (!res.ok) throw await rejection(res);
};

/** Supprime une seule punition (DELETE ?id=). */
export const deletePunishment = async (p: RawPunishment): Promise<void> => {
  const res = await fetch(`/incidents/punishments?id=${p.id}&structureId=${p.structure_id ?? ''}`, { ...base, method: 'DELETE', headers: mutHeaders() });
  if (!res.ok) throw new Error(String(res.status));
};

/** Supprime toutes les retenues d'un même groupe (DELETE ?grouped_punishment_id=). */
export const deletePunishmentGroup = async (p: RawPunishment): Promise<void> => {
  const res = await fetch(`/incidents/punishments?grouped_punishment_id=${p.grouped_punishment_id}&structureId=${p.structure_id ?? ''}`, { ...base, method: 'DELETE', headers: mutHeaders() });
  if (!res.ok) throw new Error(String(res.status));
};

/** Les retenues d'un même groupe (GET ?grouped_punishment_id=). */
export const getPunishmentGroup = async (structureId: string, groupedId: string): Promise<RawPunishment[]> => {
  const data = await json<{ all?: RawPunishment[] }>(await fetch(`/incidents/punishments?structure_id=${structureId}&grouped_punishment_id=${groupedId}`, base));
  return data.all ?? [];
};

/** Absences des élèves sur une période (POST /incidents/punishments/students/absences). */
export const getStudentsAbsences = async (studentIds: string[], startAt: string, endAt: string): Promise<Record<string, AbsenceInfo[]>> => {
  const res = await fetch('/incidents/punishments/students/absences', { ...base, method: 'POST', headers: mutHeaders(), body: JSON.stringify({ studentIds, startAt, endAt }) });
  const data = await json<{ all?: Record<string, AbsenceInfo[]> }>(res);
  return data.all ?? {};
};

/** Motifs d'absence de la structure (pour déclarer l'absence liée à une exclusion). */
export const getAbsenceReasons = async (structureId: string): Promise<Array<{ id: number; label: string }>> =>
  json<Array<{ id: number; label: string; hidden?: boolean }>>(await fetch(`/incidents/structures/${structureId}/reasons`, base)).then((a) => (a ?? []).filter((r) => !r.hidden));

/** Classes, groupes et regroupements dont le nom correspond (repli sur les classes sans droit de recherche de groupes). */
export const searchAudiences = async (structureId: string, q: string): Promise<AudienceHit[]> => {
  const term = q.trim();
  let hits: AudienceHit[];
  const res = await fetch(`/presences/search/groups?structureId=${structureId}&q=${encodeURIComponent(term)}&field=name`, base);
  if (res.ok) {
    hits = ((await res.json().catch(() => [])) as Array<{ id: string; name: string }>).map((g) => ({ id: g.id, name: g.name }));
  } else {
    const lower = term.toLowerCase();
    hits = (await getClasses(structureId)).filter((c) => c.name.toLowerCase().includes(lower));
  }
  const gr = await fetch(`/presences/grouping/structure/${structureId}/list?searchValue=${encodeURIComponent(term.replace(/\s/g, '').toLowerCase())}`, base);
  if (gr.ok) {
    const groupings = (await gr.json().catch(() => [])) as Array<{ id: string; name: string; student_divisions?: Array<{ id: string; name: string }> }>;
    hits.push(...groupings.map((g) => ({ id: g.id, name: g.name, members: (g.student_divisions ?? []).map((d) => ({ id: d.id, name: d.name })) })));
  }
  return hits;
};

/** Classes de la structure (repli de la recherche). */
export const getClasses = async (structureId: string): Promise<Array<{ id: string; name: string }>> =>
  json<Array<{ id: string; name: string }>>(await fetch(`/viescolaire/classes?idEtablissement=${structureId}`, base)).then((a) => (a ?? []).map((c) => ({ id: c.id, name: c.name })));

// ── Types de sanction (référentiel, pour information) ─────────────────────────────
/** Un type de sanction/punition. */
export interface PunishmentType {
  id: number;
  label: string;
  /** « PUNISHMENT » ou « SANCTION ». */
  type?: string;
  /** 1 travail, 2 retenue, 3 blâme, 4 exclusion. */
  punishment_category_id?: number;
  hidden?: boolean;
}

/** Types de punition/sanction de la structure (GET /incidents/punishments/type). */
export const getPunishmentTypes = async (structureId: string): Promise<PunishmentType[]> =>
  json<PunishmentType[]>(await fetch(`/incidents/punishments/type?structure_id=${structureId}`, base));

/** Marque un incident comme traité / non traité (PUT /incidents/incidents/:id).
 *  Le backend valide le body contre le schéma COMPLET : renvoyer l'incident entier,
 *  protagonistes compris, avec seulement `processed` modifié. */
export const setIncidentProcessed = async (raw: RawIncident, processed: boolean): Promise<void> => {
  const body = {
    owner: { id: raw.owner?.id ?? '' },
    structure_id: raw.structure_id ?? '',
    date: raw.date ?? '',
    selected_hour: Boolean(raw.selected_hour),
    description: raw.description ?? '',
    created: raw.created ?? raw.date ?? '',
    processed,
    place_id: raw.place_id ?? 0,
    partner_id: raw.partner_id ?? 0,
    type_id: raw.type_id ?? 0,
    seriousness_id: raw.seriousness_id ?? 0,
    students: (raw.protagonists ?? []).map((p) => ({ user_id: p.user_id ?? '', type_id: p.type_id ?? 0 })),
  };
  const res = await fetch(`/incidents/incidents/${raw.id}`, { ...base, method: 'PUT', headers: mutHeaders(), body: JSON.stringify(body) });
  if (!res.ok) throw new Error(String(res.status));
};

// ── Convocations ─────────────────────────────────────────────────────────────────
/** Demande refusée (400 : saisie invalide ; 403 : élève hors périmètre) : le message en français du serveur est repris à l'écran. */
async function summonsResult<T>(res: Response): Promise<T> {
  if (res.status === 400 || res.status === 403) {
    const body = (await res.json().catch(() => null)) as { error?: string } | null;
    if (body?.error) {
      const err = new Error(body.error);
      err.name = 'SummonsRejected';
      throw err;
    }
  }
  return json<T>(res);
}

/** Convocations de l'établissement ; `params` vient de `summonsParams`. */
export const getSummons = async (structureId: string, params: string): Promise<SummonsPage> =>
  summonsResult(await fetch(`/incidents/structures/${encodeURIComponent(structureId)}/summons?${params}`, base));

/** Crée (une convocation par élève) ou modifie une convocation. */
export const saveSummons = async (structureId: string, form: SummonsForm): Promise<SummonsNotice> => {
  const url = form.editing ? `/incidents/summons/${form.editing.id}` : `/incidents/structures/${encodeURIComponent(structureId)}/summons`;
  return summonsResult(await fetch(url, { ...base, method: form.editing ? 'PUT' : 'POST', headers: mutHeaders(), body: JSON.stringify(summonsBody(form)) }));
};

export const setSummonsState = async (id: number, state: SummonsState): Promise<Summons & SummonsNotice> =>
  summonsResult(await fetch(`/incidents/summons/${id}/state`, { ...base, method: 'PUT', headers: mutHeaders(), body: JSON.stringify({ state }) }));

/** Convocations de l'élève connecté, ou des enfants du responsable connecté. */
export const getMySummons = async (page: number): Promise<SummonsPage> => summonsResult(await fetch(`/incidents/summons/mine?page=${page}`, base));

/** Confirme la prise de connaissance (requête sans corps). */
export const readSummons = async (id: number): Promise<Summons> =>
  summonsResult(await fetch(`/incidents/summons/${id}/read`, { ...base, method: 'PUT', headers: xsrfHeader() }));

export const api = {
  getSummons,
  saveSummons,
  setSummonsState,
  getMySummons,
  readSummons,
  getIncidents,
  getPunishments,
  punishmentsExportUrl,
  createPunishment,
  uploadAttachment,
  setPunishmentProcessed,
  acknowledgePunishmentOnBehalf,
  updatePunishment,
  deletePunishment,
  deletePunishmentGroup,
  getPunishmentGroup,
  getStudentsAbsences,
  getAbsenceReasons,
  getClasses,
  searchAudiences,
  getPunishmentTypes,
  setIncidentProcessed,
  getIncidentTypes,
  getPlaces,
  getPartners,
  getSeriousnesses,
  getProtagonistTypes,
  searchStudents,
  createIncident,
  incidentsExportUrl,
};
