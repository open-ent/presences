import { useEdificeClient } from '@open-ent/react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useMemo, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';

import { api } from '../api';
import { QueryErrors } from '../components/QueryErrors';
import { StudentSearch } from '../components/StudentSearch';
import { Pager } from '../components/Pager';
import { Attachment, acknowledgementLabel, audienceSelection, attachmentUrl, formatSize, MAX_ATTACHMENTS, MAX_ATTACHMENT_BYTES, CATEGORY_LABEL, CategoryId, PunishmentForm, ProcessFilter, absenceStatus, anomalyStudents, emptyForm, emptySlot, exclusionDays, isDefinitiveType, formError, formFromPunishment, listParams } from '../punishments';
import { canCreateType, useRights } from '../rights';
import { useStructure } from '../structure';
import { useSummonsLabel } from '../components/useSummonsLabel';
import { summonsLink } from '../summons';
import { dateFr, schoolYear } from '../utils';

const FORM_ERRORS: Record<string, string> = {
  type: 'Choisissez un type de punition ou de sanction.',
  students: 'Choisissez au moins un élève.',
  delay: 'Indiquez la date de remise.',
  slots: 'Renseignez la date et les horaires de chaque créneau.',
  'slot-order': "L'heure de fin doit suivre l'heure de début.",
  period: "Indiquez les dates de début et de fin de l'exclusion.",
  'period-order': 'La fin ne peut pas précéder le début.',
  suspension: "Indiquez une durée de sursis d'au moins 1 jour.",
  'suspension-definitive': "Une exclusion définitive ne peut pas être assortie d'un sursis.",
  'attachments-max': 'Une punition accepte au plus 3 fichiers joints.',
  'suspension-max': "Le sursis ne peut pas dépasser la durée de l'exclusion.",
};

/**
 * Punitions / sanctions — parité IHM AngularJS (CCTP 51C) : liste filtrée (période, type, traitement), création
 * (travail supplémentaire, retenue, blâme, exclusion), marquage « traité », suppression, export.
 */
export function Punitions() {
  const { t } = useTranslation(['incidents', 'common']);
  const { init } = useEdificeClient();
  const qc = useQueryClient();
  const { structureId } = useStructure();
  const rights = useRights();
  const summonsLabel = useSummonsLabel();
  const location = useLocation();
  const [searchParams, setSearchParams] = useSearchParams();
  // Noms des élèves choisis (la recherche serveur ne rend que les résultats du moment).
  const [names, setNames] = useState<Record<string, string>>({});
  const [classNames, setClassNames] = useState<Record<string, string>>({});

  const [start, setStart] = useState(schoolYear().start);
  const [end, setEnd] = useState(schoolYear().end);
  const [process, setProcess] = useState<ProcessFilter>('all');
  const [typeIds, setTypeIds] = useState<number[]>([]);
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const [form, setForm] = useState<PunishmentForm>(emptyForm(''));
  const [submitted, setSubmitted] = useState(false);
  const [saved, setSaved] = useState<'created' | 'updated' | null>(null);
  const [studentIdsFilter, setStudentIdsFilter] = useState<string[]>([]);
  const [classSearch, setClassSearch] = useState('');
  const [groupIds, setGroupIds] = useState<string[]>([]);
  /** Période d'exclusion d'origine d'une punition en cours de modification (pour retrouver l'absence liée). */
  const [oldPeriod, setOldPeriod] = useState<{ start: string; end: string } | null>(null);

  const params = listParams(structureId, start, end, process, typeIds, studentIdsFilter, groupIds);
  const punishmentsQuery = useQuery({ queryKey: ['incidents', 'punishments', params, page], queryFn: () => api.getPunishments(params, page), enabled: !!structureId });
  const typesQuery = useQuery({ queryKey: ['incidents', 'punishment-types', structureId], queryFn: () => api.getPunishmentTypes(structureId), enabled: !!structureId });
  const placesQuery = useQuery({ queryKey: ['incidents', 'places', structureId], queryFn: () => api.getPlaces(structureId), enabled: !!structureId && creating });
  const audienceTerm = classSearch.trim();
  const classesQuery = useQuery({ queryKey: ['incidents', 'audiences', structureId, audienceTerm], queryFn: () => api.searchAudiences(structureId, audienceTerm), enabled: !!structureId && audienceTerm.length >= 1 });
  const editing = form.editing;
  const isExclusion = creating && form.categoryId === 4;
  // Absences existantes de l'élève sur la période : en modification, celle de la période d'origine.
  const absStart = editing && oldPeriod ? `${oldPeriod.start} 00:00:00` : form.excludeStart ? `${form.excludeStart} 00:00:00` : '';
  const absEnd = editing && oldPeriod ? `${oldPeriod.end} 23:59:59` : form.excludeEnd ? `${form.excludeEnd} 23:59:59` : '';
  const absencesQuery = useQuery({
    queryKey: ['incidents', 'student-absences', form.studentIds.join(','), absStart, absEnd],
    queryFn: () => api.getStudentsAbsences(form.studentIds, absStart, absEnd),
    enabled: isExclusion && form.studentIds.length > 0 && !!absStart && !!absEnd,
  });
  const reasonsQuery = useQuery({ queryKey: ['incidents', 'absence-reasons', structureId], queryFn: () => api.getAbsenceReasons(structureId), enabled: !!structureId && isExclusion && form.absence.enabled });
  const absences = absencesQuery.data ?? {};
  const editStatus = editing ? absenceStatus(absences[editing.studentId] ?? [], absStart, absEnd) : null;
  const anomalies = anomalyStudents(absences);
  // Une absence déjà liée à l'exclusion : l'interrupteur est coché d'office avec son motif.
  const linked = editing ? (absences[editing.studentId] ?? [])[0] : undefined;
  useEffect(() => {
    if (editStatus === 'matching' && linked && !form.absence.enabled) setForm((f) => ({ ...f, absence: { enabled: true, reasonId: linked.reason_id ?? null, followed: linked.followed ?? true } }));
  }, [editStatus, linked, form.absence.enabled]);

  const punishments = punishmentsQuery.data?.items ?? [];
  const allTypes = (typesQuery.data ?? []).filter((ty) => !ty.hidden);
  const creatable = allTypes.filter((ty) => canCreateType(rights, ty.type));
  const canManage = rights.createPunishment || rights.createSanction;
  const places = placesQuery.data ?? [];

  const invalidate = () => qc.invalidateQueries({ queryKey: ['incidents', 'punishments'] });
  const processMut = useMutation({ mutationFn: (v: { p: (typeof punishments)[number]; value: boolean }) => api.setPunishmentProcessed(v.p.raw, v.value), onSuccess: invalidate });
  const acknowledgeMut = useMutation({ mutationFn: (v: { id: string }) => api.acknowledgePunishmentOnBehalf(v.id), onSuccess: invalidate });
  const deleteMut = useMutation({ mutationFn: (v: { p: (typeof punishments)[number]; all: boolean }) => (v.all ? api.deletePunishmentGroup(v.p.raw) : api.deletePunishment(v.p.raw)), onSuccess: invalidate });
  const createMut = useMutation({
    mutationFn: () => (form.editing ? api.updatePunishment(form) : api.createPunishment(form)),
    onSuccess: () => { setSaved(form.editing ? 'updated' : 'created'); setCreating(false); setSubmitted(false); invalidate(); },
  });

  const nameOf = (id: string) => names[id] ?? id;
  const remember = (s: { id: string; name: string }) => setNames((n) => ({ ...n, [s.id]: s.name }));
  const classResults = (classesQuery.data ?? []).filter((c) => !!c.members || !groupIds.includes(c.id)).slice(0, 10);

  const err = formError(form);
  const set = (patch: Partial<PunishmentForm>) => setForm((f) => ({ ...f, ...patch }));
  // Dépôt des fichiers du travail à faire : un message d'erreur en français (ex. « exercices.pdf dépasse 10 Mo ») ou rien.
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState('');
  const addFiles = async (files: FileList | null) => {
    const picked = Array.from(files ?? []);
    if (picked.length === 0) return;
    setUploadError('');
    if (form.attachments.length + picked.length > MAX_ATTACHMENTS) {
      setUploadError(`Une punition accepte au plus ${MAX_ATTACHMENTS} fichiers joints.`);
      return;
    }
    const tooBig = picked.find((f) => f.size > MAX_ATTACHMENT_BYTES);
    if (tooBig) {
      setUploadError(`Le fichier « ${tooBig.name} » dépasse ${formatSize(MAX_ATTACHMENT_BYTES)}.`);
      return;
    }
    setUploading(true);
    try {
      const saved: Attachment[] = [];
      for (const f of picked) saved.push(await api.uploadAttachment(f));
      setForm((cur) => ({ ...cur, attachments: [...cur.attachments, ...saved] }));
    } catch (e) {
      setUploadError(e instanceof Error && e.name === 'PunishmentRejected' ? e.message : "Le dépôt du fichier a échoué.");
    } finally {
      setUploading(false);
    }
  };
  const setSlot = (i: number, patch: Partial<PunishmentForm['slots'][number]>) => set({ slots: form.slots.map((s, j) => (j === i ? { ...s, ...patch } : s)) });
  const openForm = () => { setForm(emptyForm(structureId)); setOldPeriod(null); setSubmitted(false); setSaved(null); setCreating(true); };
  const openEdit = async (p: (typeof punishments)[number]) => {
    const group = p.raw.grouped_punishment_id && p.raw.type?.punishment_category_id === 2 ? await api.getPunishmentGroup(structureId, p.raw.grouped_punishment_id).catch(() => []) : [];
    const f = formFromPunishment({ ...p.raw, structure_id: p.raw.structure_id ?? structureId }, group);
    setOldPeriod(f.categoryId === 4 ? { start: f.excludeStart, end: f.excludeEnd } : null);
    setForm(f);
    setSubmitted(false);
    setSaved(null);
    setCreating(true);
  };
  // Arrivée depuis un incident (bouton « Punir / sanctionner ») : formulaire ouvert, protagonistes présélectionnés.
  useEffect(() => {
    const incident = (location.state as { incident?: { id: number; students: Array<{ id: string; displayName: string }> } } | null)?.incident;
    if (!incident || !structureId || !rights.ready) return;
    setNames((n) => ({ ...n, ...Object.fromEntries(incident.students.map((x) => [x.id, x.displayName])) }));
    setForm({ ...emptyForm(structureId), studentIds: incident.students.map((x) => x.id), incidentId: incident.id });
    setOldPeriod(null);
    setSaved(null);
    setCreating(true);
    window.history.replaceState({}, '');
  }, [location.state, structureId, rights.ready]);

  // Arrivée depuis les alertes (`#/punitions?students=id1,id2`) : formulaire ouvert, élèves présélectionnés.
  const linkedStudents = searchParams.get('students');
  useEffect(() => {
    if (!linkedStudents || !structureId || !rights.ready) return;
    // `id~nom` (nom encodé) ; un identifiant seul reste utilisable.
    const entries = linkedStudents.split(',').filter(Boolean).map((e) => { const [id, ...rest] = e.split('~'); return { id, name: rest.length > 0 ? decodeURIComponent(rest.join('~')) : id }; });
    const ids = entries.map((e) => e.id);
    if (ids.length === 0) return;
    setNames((n) => ({ ...n, ...Object.fromEntries(entries.map((e) => [e.id, e.name])) }));
    setForm({ ...emptyForm(structureId), studentIds: ids });
    setOldPeriod(null);
    setSaved(null);
    setCreating(true);
    setSearchParams({}, { replace: true });
  }, [linkedStudents, structureId, rights.ready, setSearchParams]);

  const onType = (value: string) => {
    const ty = allTypes.find((x) => x.id === Number(value));
    set({ typeId: ty ? ty.id : null, typeLabel: ty?.label ?? '', suspended: false, suspendedDays: '', categoryId: ty && ty.punishment_category_id ? (ty.punishment_category_id as CategoryId) : null });
  };

  if (init && !structureId) {
    return (
      <div>
        <h1>{t('incidents.punishments.title', { defaultValue: 'Punitions' })}</h1>
        <div className="alert alert-info" role="alert">{t('incidents.no.structure', { defaultValue: 'Aucun établissement associé à votre compte.' })}</div>
      </div>
    );
  }

  return (
    <div>
      <h1 className="mb-16">
        {t('incidents.punishments.title', { defaultValue: 'Punitions' })} <span className="text-muted" style={{ fontSize: 14 }}>({punishments.length})</span>
      </h1>
      <QueryErrors queries={[punishmentsQuery, typesQuery]} />

      <div className="d-flex gap-12 align-items-end flex-wrap mb-16">
        <div>
          <label htmlFor="pun-start" className="form-label">{t('incidents.from', { defaultValue: 'Du' })}</label>
          <input id="pun-start" type="date" className="form-control" value={start} onChange={(e) => { setStart(e.target.value); setPage(0); }} />
        </div>
        <div>
          <label htmlFor="pun-end" className="form-label">{t('incidents.to', { defaultValue: 'Au' })}</label>
          <input id="pun-end" type="date" className="form-control" value={end} onChange={(e) => { setEnd(e.target.value); setPage(0); }} />
        </div>
        <div>
          <label htmlFor="pun-process" className="form-label">{t('incidents.punishment.state', { defaultValue: 'Traitement' })}</label>
          <select id="pun-process" className="form-control" value={process} onChange={(e) => { setProcess(e.target.value as ProcessFilter); setPage(0); }}>
            <option value="all">{t('incidents.state.all', { defaultValue: 'Tous' })}</option>
            <option value="not">{t('incidents.state.not.processed', { defaultValue: 'Non traités' })}</option>
            <option value="processed">{t('incidents.state.processed', { defaultValue: 'Traités' })}</option>
          </select>
        </div>
        <div>
          <StudentSearch
            id="pun-filter-student" label={t('incidents.student', { defaultValue: 'Élève' })} structureId={structureId}
            selected={studentIdsFilter.map((id) => ({ id, name: nameOf(id) }))} pickAttr="data-filter-student" chipsAttr="data-filter-students" resultsAttr="data-filter-results"
            onAdd={(st) => { remember(st); setStudentIdsFilter([...studentIdsFilter, st.id]); setPage(0); }}
            onRemove={(st) => { setStudentIdsFilter(studentIdsFilter.filter((x) => x !== st.id)); setPage(0); }}
          />
        </div>
        <div data-class-filter>
          <label htmlFor="pun-filter-class" className="form-label">{t('incidents.class', { defaultValue: 'Classe' })}</label>
          <input id="pun-filter-class" className="form-control" value={classSearch} onChange={(e) => setClassSearch(e.target.value)} autoComplete="off" />
          {classResults.length > 0 && (
            <ul className="list-unstyled border mb-0" data-class-results>
              {classResults.map((c) => (
                <li key={c.id}>
                  <button type="button" className="btn btn-link" data-pick-class={c.id} onClick={() => {
                    const picked = audienceSelection(c);
                    setClassNames((n) => ({ ...n, ...Object.fromEntries(picked.map((x) => [x.id, x.name])) }));
                    setGroupIds([...groupIds, ...picked.map((x) => x.id).filter((id) => !groupIds.includes(id))]);
                    setClassSearch('');
                    setPage(0);
                  }}>{c.name}{c.members ? ' (regroupement)' : ''}</button>
                </li>
              ))}
            </ul>
          )}
          <div className="d-flex gap-8 flex-wrap mt-8" data-chosen-classes>
            {groupIds.map((id) => (
              <span key={id} className="badge bg-secondary">{classNames[id] ?? id} <button type="button" className="btn btn-link p-0" aria-label={`Retirer ${classNames[id] ?? id}`} onClick={() => { setGroupIds(groupIds.filter((x) => x !== id)); setPage(0); }}>×</button></span>
            ))}
          </div>
        </div>
        <details data-type-filter>
          <summary>{t('incidents.type', { defaultValue: 'Type' })}{typeIds.length > 0 ? ` (${typeIds.length})` : ''}</summary>
          {allTypes.map((ty) => (
            <label key={ty.id} className="d-block">
              <input type="checkbox" data-type={ty.id} checked={typeIds.includes(ty.id)} onChange={() => { setTypeIds(typeIds.includes(ty.id) ? typeIds.filter((x) => x !== ty.id) : [...typeIds, ty.id]); setPage(0); }} /> {ty.label}
            </label>
          ))}
        </details>
        <span className="ms-auto">
          <a className="btn btn-outline-primary me-8" data-export href={api.punishmentsExportUrl(params)}>{t('incidents.export', { defaultValue: 'Exporter (CSV)' })}</a>
          {canManage && !creating && (
            <button type="button" className="btn btn-primary" data-new-punishment disabled={creatable.length === 0} onClick={openForm}>
              {t('incidents.punishment.new', { defaultValue: 'Nouvelle punition / sanction' })}
            </button>
          )}
        </span>
      </div>

      {saved && <div className="alert alert-success" role="status" data-created>{saved === 'updated' ? t('incidents.punishment.updated', { defaultValue: 'Punition modifiée.' }) : t('incidents.punishment.created', { defaultValue: 'Punition enregistrée.' })}</div>}

      {creating && (
        <form
          noValidate
          className="border rounded p-16 mb-24"
          data-punishment-form
          onSubmit={(e) => { e.preventDefault(); setSubmitted(true); if (!err) createMut.mutate(); }}
        >
          {form.incidentId && <p className="text-muted" data-from-incident>{t('incidents.punishment.from.incident.info', { defaultValue: "Punition rattachée à l'incident n° [[id]]", id: form.incidentId })}</p>}
          <h2 style={{ fontSize: 18 }} className="mb-12">{editing ? t('incidents.punishment.edit', { defaultValue: 'Modifier la punition / sanction' }) : t('incidents.punishment.new', { defaultValue: 'Nouvelle punition / sanction' })}</h2>
          <div className="mb-12">
            <label htmlFor="pun-type" className="form-label">{t('incidents.type', { defaultValue: 'Type' })}</label>
            <select id="pun-type" className="form-control" value={form.typeId ?? ''} disabled={!!editing} onChange={(e) => onType(e.target.value)}>
              <option value="">—</option>
              {(editing ? allTypes : creatable).map((ty) => <option key={ty.id} value={ty.id}>{ty.label}</option>)}
            </select>
          </div>
          <div className="mb-12">
            {editing ? (
              <>
                <div className="form-label">{t('incidents.student', { defaultValue: 'Élève' })}</div>
                <p data-fixed-student>{editing.studentName}</p>
              </>
            ) : (
              <StudentSearch
                id="pun-student" label={t('incidents.student', { defaultValue: 'Élève' })} structureId={structureId}
                selected={form.studentIds.map((id) => ({ id, name: nameOf(id) }))} pickAttr="data-student" chipsAttr="data-chosen-students" resultsAttr="data-student-results"
                onAdd={(st) => { remember(st); set({ studentIds: [...form.studentIds, st.id] }); }}
                onRemove={(st) => set({ studentIds: form.studentIds.filter((x) => x !== st.id) })}
              />
            )}
          </div>

          {form.categoryId === 1 && (
            <>
              <div className="d-flex gap-12 flex-wrap mb-12">
                <div>
                  <label htmlFor="pun-delay" className="form-label">{t('incidents.punishment.delay', { defaultValue: 'À rendre le' })}</label>
                  <input id="pun-delay" type="date" className="form-control" value={form.delayDate} onChange={(e) => set({ delayDate: e.target.value })} />
                  <p className="text-muted m-0" data-delay-help>{t('incidents.punishment.delay.help', { defaultValue: "Jour où l'élève doit remettre son travail. Exemple : le vendredi 30 octobre." })}</p>
                </div>
                <div className="flex-grow-1">
                  <label htmlFor="pun-instruction" className="form-label">{t('incidents.punishment.instruction', { defaultValue: 'Consigne' })}</label>
                  <input id="pun-instruction" className="form-control" value={form.instruction} onChange={(e) => set({ instruction: e.target.value })} />
                  <p className="text-muted m-0" data-instruction-help>{t('incidents.punishment.instruction.help', { defaultValue: "Ce que l'élève doit faire. Exemple : refaire les exercices 3 à 5 page 42 et les rendre sur copie." })}</p>
                </div>
              </div>
              <div className="mb-12" data-attachments>
                <h3 style={{ fontSize: 15, fontWeight: 700 }} className="mb-8">{t('incidents.punishment.attachments', { defaultValue: 'Fichiers joints au travail à faire' })}</h3>
                <input
                  id="pun-attachments"
                  type="file"
                  multiple
                  className="form-control"
                  data-attachment-input
                  aria-label={t('incidents.punishment.attachments', { defaultValue: 'Fichiers joints au travail à faire' })}
                  disabled={uploading || form.attachments.length >= MAX_ATTACHMENTS}
                  onChange={(e) => { void addFiles(e.target.files); e.target.value = ''; }}
                />
                <p className="text-muted m-0" data-attachments-help>{t('incidents.punishment.attachments.help', { defaultValue: "Ajoutez le sujet ou les documents que l'élève doit utiliser : jusqu'à 3 fichiers de 10 Mo chacun. Exemple : la feuille d'exercices en PDF. Seuls l'élève, ses responsables et le personnel de l'établissement pourront les ouvrir ; ils sont supprimés avec la punition." })}</p>
                {uploading && <p className="text-muted m-0" role="status">{t('incidents.punishment.attachments.uploading', { defaultValue: 'Dépôt en cours…' })}</p>}
                {uploadError && <div className="alert alert-warning mt-8" role="alert" data-attachment-error>{uploadError}</div>}
                {form.attachments.length > 0 && (
                  <ul className="list-unstyled mt-8 mb-0" data-attachment-list>
                    {form.attachments.map((a) => (
                      <li key={a.id} className="d-flex gap-8 align-items-center mb-4" data-attachment={a.id}>
                        <span>{a.name} <span className="text-muted">({formatSize(a.size)})</span></span>
                        <button type="button" className="btn btn-outline-secondary btn-sm" aria-label={`Retirer le fichier ${a.name}`} data-attachment-remove={a.id} onClick={() => set({ attachments: form.attachments.filter((x) => x.id !== a.id) })}>
                          {t('incidents.punishment.attachments.remove', { defaultValue: 'Retirer' })}
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </>
          )}
          {form.categoryId === 2 && (
            <div className="mb-12" data-slots>
              {form.slots.map((s, i) => (
                <div key={i} className="d-flex gap-12 flex-wrap align-items-end mb-8" data-slot={i}>
                  <div>
                    <label htmlFor={`slot-date-${i}`} className="form-label">{t('incidents.date', { defaultValue: 'Date' })}</label>
                    <input id={`slot-date-${i}`} type="date" className="form-control" value={s.date} onChange={(e) => setSlot(i, { date: e.target.value })} />
                  </div>
                  <div>
                    <label htmlFor={`slot-start-${i}`} className="form-label">{t('incidents.start.time', { defaultValue: 'Début' })}</label>
                    <input id={`slot-start-${i}`} type="time" className="form-control" value={s.startTime} onChange={(e) => setSlot(i, { startTime: e.target.value })} />
                  </div>
                  <div>
                    <label htmlFor={`slot-end-${i}`} className="form-label">{t('incidents.end.time', { defaultValue: 'Fin' })}</label>
                    <input id={`slot-end-${i}`} type="time" className="form-control" value={s.endTime} onChange={(e) => setSlot(i, { endTime: e.target.value })} />
                  </div>
                  <div>
                    <label htmlFor={`slot-place-${i}`} className="form-label">{t('incidents.place', { defaultValue: 'Lieu' })}</label>
                    <select id={`slot-place-${i}`} className="form-control" value={s.place} onChange={(e) => setSlot(i, { place: e.target.value })}>
                      <option value="">—</option>
                      {places.map((p) => <option key={p.id} value={p.label}>{p.label}</option>)}
                    </select>
                  </div>
                  {form.slots.length > 1 && (
                    <button type="button" className="btn btn-outline-secondary" onClick={() => set({ slots: form.slots.filter((_, j) => j !== i) })}>
                      {t('incidents.slot.remove', { defaultValue: 'Retirer ce créneau' })}
                    </button>
                  )}
                </div>
              ))}
              <button type="button" className="btn btn-outline-primary" data-add-slot onClick={() => set({ slots: [...form.slots, emptySlot()] })}>
                {t('incidents.slot.add', { defaultValue: 'Ajouter un créneau' })}
              </button>
            </div>
          )}
          {form.categoryId === 4 && (
            <div className="d-flex gap-12 flex-wrap align-items-end mb-12">
              <div>
                <label htmlFor="pun-from" className="form-label">{t('incidents.exclusion.from', { defaultValue: "Début de l'exclusion" })}</label>
                <input id="pun-from" type="date" className="form-control" value={form.excludeStart} onChange={(e) => set({ excludeStart: e.target.value })} />
              </div>
              <div>
                <label htmlFor="pun-until" className="form-label">{t('incidents.exclusion.to', { defaultValue: "Fin de l'exclusion" })}</label>
                <input id="pun-until" type="date" className="form-control" value={form.excludeEnd} onChange={(e) => set({ excludeEnd: e.target.value })} />
              </div>
              <label>
                <input type="checkbox" checked={form.mandatoryPresence} onChange={(e) => set({ mandatoryPresence: e.target.checked })} /> {t('incidents.exclusion.presence', { defaultValue: "Présence obligatoire dans l'établissement" })}
              </label>
              {!isDefinitiveType(form.typeLabel) && (
              <label>
                <input type="checkbox" data-suspended checked={form.suspended} onChange={(e) => set({ suspended: e.target.checked, suspendedDays: e.target.checked ? form.suspendedDays : '' })} /> {t('incidents.exclusion.suspended', { defaultValue: 'Exclusion avec sursis' })}
              </label>
              )}
              {form.suspended && !isDefinitiveType(form.typeLabel) && (
                <div>
                  <label htmlFor="pun-suspended-days" className="form-label">{t('incidents.exclusion.suspended.days', { defaultValue: 'Durée du sursis (en jours)' })}</label>
                  <input id="pun-suspended-days" data-suspended-days type="number" min={1} step={1} max={exclusionDays(form.excludeStart, form.excludeEnd) || undefined} className="form-control" value={form.suspendedDays} onChange={(e) => set({ suspendedDays: e.target.value })} />
                </div>
              )}
              <p className="text-muted w-100 m-0" data-suspended-help>{t('incidents.exclusion.suspended.help', { defaultValue: "Le sursis est la partie de l'exclusion dont l'exécution est suspendue. Exemple : une exclusion de 5 jours dont 3 jours avec sursis. Le sursis ne peut pas dépasser la durée de l'exclusion, et n'existe pas pour l'exclusion définitive." })}</p>
            </div>
          )}
          {isExclusion && (
            <div className="mb-12" data-absence>
              <label>
                <input
                  type="checkbox"
                  data-absence-toggle
                  checked={form.absence.enabled}
                  disabled={editStatus === 'matching' || editStatus === 'anomaly'}
                  onChange={(e) => set({ absence: { ...form.absence, enabled: e.target.checked } })}
                />{' '}
                {t('incidents.punishment.declare.absence', { defaultValue: "Déclarer l'élève absent sur la période" })}
              </label>
              {editStatus === 'matching' && <p className="text-muted" data-absence-linked>{t('incidents.punishment.absence.linked', { defaultValue: "Une absence correspond déjà à cette exclusion : ses dates suivront la modification." })}</p>}
              {(editing ? editStatus === 'anomaly' : anomalies.length > 0) && (
                <div className="alert alert-warning mt-8" role="alert" data-absence-anomaly>
                  {t('incidents.punishment.declare.absence.anomaly', { defaultValue: "Absence déjà saisie sur la période, aucune absence ne sera ajoutée pour" })} : {(editing ? [editing.studentId] : anomalies).map(nameOf).join(', ')}
                </div>
              )}
              {form.absence.enabled && (
                <div className="d-flex gap-12 flex-wrap align-items-end mt-8">
                  <div>
                    <label htmlFor="pun-absence-reason" className="form-label">{t('incidents.absence.reason', { defaultValue: "Motif de l'absence" })}</label>
                    <select id="pun-absence-reason" className="form-control" value={form.absence.reasonId ?? ''} onChange={(e) => set({ absence: { ...form.absence, reasonId: e.target.value === '' ? null : Number(e.target.value) } })}>
                      <option value="">{t('incidents.absence.select.empty', { defaultValue: 'Sans motif' })}</option>
                      {(reasonsQuery.data ?? []).map((r) => <option key={r.id} value={r.id}>{r.label}</option>)}
                    </select>
                  </div>
                  <label>
                    <input type="checkbox" checked={form.absence.followed} onChange={(e) => set({ absence: { ...form.absence, followed: e.target.checked } })} /> {t('incidents.punishment.declare.absence.followed', { defaultValue: "Absence suivie" })}
                  </label>
                </div>
              )}
            </div>
          )}
          {form.categoryId && (
            <p className="text-muted">{CATEGORY_LABEL[form.categoryId]}</p>
          )}
          <div className="mb-12">
            <label htmlFor="pun-description" className="form-label">{t('incidents.description', { defaultValue: 'Description' })}</label>
            <textarea id="pun-description" className="form-control" rows={2} value={form.description} onChange={(e) => set({ description: e.target.value })} />
          </div>
          {submitted && err && <div className="alert alert-warning" role="alert" data-form-error>{t(`incidents.punishment.error.${err}`, { defaultValue: FORM_ERRORS[err] })}{err === 'suspension-max' && ` (${form.suspendedDays} jours de sursis pour ${exclusionDays(form.excludeStart, form.excludeEnd)} jour${exclusionDays(form.excludeStart, form.excludeEnd) > 1 ? 's' : ''} d'exclusion)`}</div>}
          {createMut.isError && <div className="alert alert-warning" role="alert" data-create-error>{createMut.error?.name === 'PunishmentRejected' ? createMut.error.message : t('incidents.punishment.create.error', { defaultValue: "L'enregistrement a échoué." })}</div>}
          <div className="d-flex gap-12">
            <button type="submit" className="btn btn-primary" data-save disabled={createMut.isPending}>{t('incidents.save', { defaultValue: 'Enregistrer' })}</button>
            <button type="button" className="btn btn-outline-secondary" onClick={() => setCreating(false)}>{t('incidents.cancel', { defaultValue: 'Annuler' })}</button>
          </div>
        </form>
      )}

      {(processMut.isError || deleteMut.isError) && (
        <div className="alert alert-warning" role="alert" data-action-error>{t('incidents.punishment.action.error', { defaultValue: "L'opération a échoué." })}</div>
      )}

      {punishmentsQuery.isLoading && <p>{t('incidents.loading', { defaultValue: 'Chargement…' })}</p>}
      {!punishmentsQuery.isLoading && !punishmentsQuery.isError && punishments.length === 0 && (
        <p className="text-muted">{t('incidents.punishments.empty', { defaultValue: 'Aucune punition sur la période.' })}</p>
      )}
      {punishments.length > 0 && (
        <div style={{ overflowX: 'auto' }} className="mb-24">
          <table className="table table-bordered mb-0">
            <thead>
              <tr>
                <th>{t('incidents.date', { defaultValue: 'Date' })}</th>
                <th>{t('incidents.student', { defaultValue: 'Élève' })}</th>
                <th>{t('incidents.type', { defaultValue: 'Type' })}</th>
                <th>{t('incidents.punishment.details', { defaultValue: 'Détail' })}</th>
                <th>{t('incidents.description', { defaultValue: 'Description' })}</th>
                <th>{t('incidents.punishment.processed', { defaultValue: 'Traité' })}</th>
                <th>{t('incidents.punishment.acknowledgement', { defaultValue: 'Accusé de réception' })}</th>
                {canManage && <th />}
              </tr>
            </thead>
            <tbody>
              {punishments.map((p) => (
                <tr key={p.id} data-punishment={p.id}>
                  <td>{dateFr(p.createdAt)}</td>
                  <td>{p.studentName || '—'}</td>
                  <td>{p.typeLabel || '—'}</td>
                  <td>
                    {p.details || '—'}
                    {p.attachments.length > 0 && (
                      <ul className="list-unstyled mb-0 mt-4" data-attachment-links={p.id}>
                        {p.attachments.map((a) => (
                          <li key={a.id}><a href={attachmentUrl(p.id, a.id)} target="_blank" rel="noreferrer">{a.name}</a> <span className="text-muted">({formatSize(a.size)})</span></li>
                        ))}
                      </ul>
                    )}
                  </td>
                  <td>{p.description || '—'}</td>
                  <td>
                    {canManage ? (
                      <input
                        type="checkbox"
                        data-processed={p.id}
                        aria-label={`${t('incidents.punishment.processed', { defaultValue: 'Traité' })} ${p.studentName}`}
                        checked={p.processed}
                        disabled={processMut.isPending}
                        onChange={() => processMut.mutate({ p, value: !p.processed })}
                      />
                    ) : (p.processed ? t('incidents.yes', { defaultValue: 'Oui' }) : t('incidents.no', { defaultValue: 'Non' }))}
                  </td>
                  <td data-acknowledgement={p.id}>
                    {p.acknowledgement ? acknowledgementLabel(p.acknowledgement, dateFr) : (
                      <>
                        <span className="text-muted">{t('incidents.punishment.acknowledgement.none', { defaultValue: 'Pas encore pris connaissance' })}</span>
                        {rights.acknowledgePunishment && (
                          <div>
                            <button
                              type="button"
                              className="btn btn-outline-primary btn-sm mt-4"
                              data-acknowledge-on-behalf={p.id}
                              disabled={acknowledgeMut.isPending}
                              onClick={() => acknowledgeMut.mutate({ id: p.id })}
                            >
                              {t('incidents.punishment.acknowledgement.onbehalf', { defaultValue: "Saisir l'accusé au nom de la famille" })}
                            </button>
                            <p className="text-muted m-0" data-acknowledgement-help>{t('incidents.punishment.acknowledgement.onbehalf.help', { defaultValue: "À utiliser quand la famille a pris connaissance de la punition autrement que sur le site. Exemple : un parent l'a confirmé par téléphone. Votre nom et la date sont enregistrés ; un accusé déjà donné par la famille n'est jamais remplacé." })}</p>
                          </div>
                        )}
                      </>
                    )}
                  </td>
                  {canManage && (
                    <td className="text-nowrap">
                      <button type="button" className="btn btn-outline-primary btn-sm me-8" data-edit={p.id} onClick={() => openEdit(p)}>
                        {t('incidents.edit', { defaultValue: 'Modifier' })}
                      </button>
                      {p.raw.student?.id && (
                        <Link
                          className="btn btn-outline-primary btn-sm me-8"
                          data-summon={p.id}
                          to={summonsLink({ students: [{ id: p.raw.student.id, name: p.studentName }], origin: p.raw.type?.type === 'SANCTION' ? 'SANCTION' : 'PUNISHMENT', originId: p.id, structureId })}
                        >
                          {summonsLabel('summon')}
                        </Link>
                      )}
                      <button
                        type="button"
                        className="btn btn-outline-danger btn-sm"
                        data-delete={p.id}
                        disabled={deleteMut.isPending}
                        onClick={() => { if (window.confirm(t('incidents.punishment.delete.confirm', { defaultValue: 'Supprimer cette punition ?' }))) deleteMut.mutate({ p, all: false }); }}
                      >
                        {t('incidents.delete', { defaultValue: 'Supprimer' })}
                      </button>
                      {p.raw.grouped_punishment_id && (
                        <button
                          type="button"
                          className="btn btn-outline-danger btn-sm ms-8"
                          data-delete-group={p.id}
                          disabled={deleteMut.isPending}
                          onClick={() => { if (window.confirm(t('incidents.punishment.delete.group.confirm', { defaultValue: 'Supprimer toutes les retenues de ce groupe ?' }))) deleteMut.mutate({ p, all: true }); }}
                        >
                          {t('incidents.delete.group', { defaultValue: 'Supprimer le groupe' })}
                        </button>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pager page={page} hasNext={!!punishmentsQuery.data?.hasNext} onChange={setPage} />
    </div>
  );
}

export default Punitions;
