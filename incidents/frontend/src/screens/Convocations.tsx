import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';

import { api } from '../api';
import { Pager } from '../components/Pager';
import { QueryErrors } from '../components/QueryErrors';
import { StudentSearch } from '../components/StudentSearch';
import { useSummonsLabel } from '../components/useSummonsLabel';
import { useRights } from '../rights';
import { useStructure } from '../structure';
import { PickedName, STATES, Summons, SummonsForm, SummonsState, dateTimeFr, emptySummons, formFromSummons, nextStates, summonsError, summonsParams, summonsPrefill } from '../summons';
import { schoolYear } from '../utils';

const HELP = 'text-muted m-0';

/** Convocations de l'établissement : liste filtrée, création pour un ou plusieurs élèves, modification, changement d'état. */
export function Convocations() {
  const label = useSummonsLabel();
  const qc = useQueryClient();
  const rights = useRights();
  const { structureId, structures, setStructureId } = useStructure();
  const [searchParams, setSearchParams] = useSearchParams();

  const [start, setStart] = useState(schoolYear().start);
  const [end, setEnd] = useState(schoolYear().end);
  const [state, setState] = useState<SummonsState | ''>('');
  const [filterStudents, setFilterStudents] = useState<PickedName[]>([]);
  const [page, setPage] = useState(0);
  const [form, setForm] = useState<SummonsForm | null>(null);
  const [submitted, setSubmitted] = useState(false);
  const [saved, setSaved] = useState<'created' | 'updated' | null>(null);
  const [withoutGuardian, setWithoutGuardian] = useState<string[]>([]);

  const canManage = rights.createPunishment || rights.createSanction;
  const params = summonsParams({ start, end, state, studentIds: filterStudents.map((s) => s.id), page });
  const listQuery = useQuery({ queryKey: ['incidents', 'summons', structureId, params], queryFn: () => api.getSummons(structureId, params), enabled: !!structureId && canManage });
  // Lieux déjà paramétrés, en simple suggestion : la saisie reste libre si cette lecture est refusée.
  const placesQuery = useQuery({ queryKey: ['incidents', 'places', structureId], queryFn: () => api.getPlaces(structureId), enabled: !!structureId && !!form });

  const refresh = () => qc.invalidateQueries({ queryKey: ['incidents', 'summons'] });
  const saveMut = useMutation({
    mutationFn: (f: SummonsForm) => api.saveSummons(structureId, f),
    onSuccess: (result, f) => { setSaved(f.editing ? 'updated' : 'created'); setWithoutGuardian(result?.without_guardian ?? []); setForm(null); void refresh(); },
  });
  const stateMut = useMutation({ mutationFn: (v: { id: number; state: SummonsState }) => api.setSummonsState(v.id, v.state), onMutate: () => { setSaved(null); setWithoutGuardian([]); }, onSuccess: (result) => setWithoutGuardian(result?.without_guardian ?? []), onSettled: refresh });

  const open = (f: SummonsForm) => { saveMut.reset(); setSubmitted(false); setSaved(null); setWithoutGuardian([]); setForm(f); };
  const set = (patch: Partial<SummonsForm>) => setForm((f) => (f ? { ...f, ...patch } : f));
  const filter = (apply: () => void) => { apply(); setPage(0); };

  // Changer d'établissement ferme le formulaire et vide le filtre : les élèves choisis appartiennent à l'ancien.
  useEffect(() => { setForm(null); setFilterStudents([]); setPage(0); setSaved(null); setWithoutGuardian([]); }, [structureId]);

  // Adresse préremplie (bouton « Convoquer » d'un autre écran). Déclaré après l'effet précédent, qui sinon refermerait le formulaire.
  useEffect(() => {
    const prefill = summonsPrefill(searchParams);
    if (!prefill || !structureId || !rights.ready) return;
    if (prefill.structureId && prefill.structureId !== structureId && structures.some((s) => s.id === prefill.structureId)) {
      setStructureId(prefill.structureId);
      return;
    }
    if (canManage) open({ ...emptySummons(), students: prefill.students, origin: prefill.origin, originId: prefill.originId });
    setSearchParams({}, { replace: true });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams, structureId, rights.ready, canManage]);

  if (!rights.ready) return <p>{label('loading')}</p>;
  if (!canManage) {
    return (
      <div>
        <h1 className="mb-16">{label('title')}</h1>
        <div className="alert alert-info" role="alert">{label('no.right')}</div>
      </div>
    );
  }

  const error = form ? summonsError(form) : null;
  const refusal = (e: Error | null) => (e?.name === 'SummonsRejected' ? e.message : label('failed'));
  const changeState = (s: Summons, target: SummonsState) => {
    if (target === 'CANCELLED' && !window.confirm(label('cancel.confirm'))) return;
    stateMut.mutate({ id: s.id, state: target });
  };
  const rows = listQuery.data?.all ?? [];

  return (
    <div>
      <h1 className="mb-8">{label('title')} <span className="text-muted" style={{ fontSize: 14 }}>({listQuery.data?.total ?? 0})</span></h1>
      <p className="text-muted mb-16" data-summons-intro>{label('intro')}</p>
      <QueryErrors queries={[listQuery]} />

      <div className="d-flex gap-12 align-items-end flex-wrap mb-16">
        <div>
          <label htmlFor="sum-from" className="form-label">{label('from')}</label>
          <input id="sum-from" type="date" className="form-control" value={start} onChange={(e) => filter(() => setStart(e.target.value))} />
        </div>
        <div>
          <label htmlFor="sum-to" className="form-label">{label('to')}</label>
          <input id="sum-to" type="date" className="form-control" value={end} onChange={(e) => filter(() => setEnd(e.target.value))} />
        </div>
        <div>
          <label htmlFor="sum-state" className="form-label">{label('state')}</label>
          <select id="sum-state" className="form-control" value={state} onChange={(e) => filter(() => setState(e.target.value as SummonsState | ''))}>
            <option value="">{label('state.all')}</option>
            {STATES.map((s) => <option key={s} value={s}>{label(`state.${s}`)}</option>)}
          </select>
        </div>
        <StudentSearch
          id="sum-filter-student" label={label('filter.student')} structureId={structureId} selected={filterStudents}
          pickAttr="data-filter-student" chipsAttr="data-filter-students" resultsAttr="data-filter-results"
          onAdd={(s) => filter(() => setFilterStudents([...filterStudents, { id: s.id, name: s.name }]))}
          onRemove={(s) => filter(() => setFilterStudents(filterStudents.filter((x) => x.id !== s.id)))}
        />
        {!form && (
          <button type="button" className="btn btn-primary ms-auto" data-new-summons onClick={() => open(emptySummons())}>{label('new')}</button>
        )}
      </div>

      {saved && <div className="alert alert-success" role="status" data-summons-saved>{label(saved === 'created' && withoutGuardian.length > 0 ? 'saved' : saved)}</div>}
      {withoutGuardian.length > 0 && (
        <div className="alert alert-warning" role="alert" data-without-guardian>
          <strong>{label('without.guardian')} {withoutGuardian.join(', ')}</strong>
          <p className="m-0">{label('without.guardian.help')}</p>
        </div>
      )}

      {form && (
        <form noValidate className="border rounded p-16 mb-24" data-summons-form onSubmit={(e) => { e.preventDefault(); setSubmitted(true); if (!error) saveMut.mutate(form); }}>
          <h2 style={{ fontSize: 18 }} className="mb-12">{label(form.editing ? 'edit' : 'new')}</h2>
          {form.editing && <p className="text-muted">{label('edit.help')}</p>}
          <div className="mb-12">
            {form.editing ? (
              <>
                <div className="form-label">{label('student')}</div>
                <p data-fixed-student>{form.editing.student_name || '—'}</p>
              </>
            ) : (
              <>
                <StudentSearch
                  id="sum-students" label={label('students')} structureId={structureId} selected={form.students}
                  pickAttr="data-student" chipsAttr="data-chosen-students" resultsAttr="data-student-results"
                  onAdd={(s) => set({ students: [...form.students, { id: s.id, name: s.name }] })}
                  onRemove={(s) => set({ students: form.students.filter((x) => x.id !== s.id) })}
                />
                <p className={HELP}>{label('students.help')}</p>
              </>
            )}
          </div>
          {form.origin && <p data-summons-origin={form.origin}><strong>{label('origin')} :</strong> {label(`origin.${form.origin}`)}</p>}
          <div className="d-flex gap-12 flex-wrap">
            <div>
              <label htmlFor="sum-date" className="form-label">{label('date')}</label>
              <input id="sum-date" type="date" className="form-control" value={form.date} onChange={(e) => set({ date: e.target.value })} />
            </div>
            <div>
              <label htmlFor="sum-time" className="form-label">{label('time')}</label>
              <input id="sum-time" type="time" className="form-control" value={form.time} onChange={(e) => set({ time: e.target.value })} />
            </div>
          </div>
          <p className={`${HELP} mb-12`}>{label('date.help')}</p>
          <div className="mb-12">
            <label htmlFor="sum-place" className="form-label">{label('place')}</label>
            <input id="sum-place" className="form-control" list="sum-places" maxLength={255} value={form.place} onChange={(e) => set({ place: e.target.value })} />
            <datalist id="sum-places">{(placesQuery.data ?? []).map((p) => <option key={p.id} value={p.label} />)}</datalist>
            <p className={HELP}>{label('place.help')}</p>
          </div>
          <div className="mb-12">
            <label htmlFor="sum-reason" className="form-label">{label('reason')}</label>
            <textarea id="sum-reason" className="form-control" rows={3} maxLength={2000} value={form.reason} onChange={(e) => set({ reason: e.target.value })} />
            <p className={HELP}>{label('reason.help')}</p>
          </div>
          {submitted && error && <div className="alert alert-warning" role="alert" data-form-error={error}>{label(`error.${error}`)}</div>}
          {saveMut.isError && <div className="alert alert-warning" role="alert" data-save-error>{refusal(saveMut.error)}</div>}
          <div className="d-flex gap-12">
            <button type="submit" className="btn btn-primary" data-save disabled={saveMut.isPending}>{label('save')}</button>
            <button type="button" className="btn btn-outline-secondary" onClick={() => setForm(null)}>{label('close')}</button>
          </div>
        </form>
      )}

      {stateMut.isError && <div className="alert alert-warning" role="alert" data-action-error>{refusal(stateMut.error)}</div>}
      {listQuery.isLoading && <p>{label('loading')}</p>}
      {listQuery.isSuccess && rows.length === 0 && <p className="text-muted">{label('empty')}</p>}
      {rows.length > 0 && (
        <div style={{ overflowX: 'auto' }} className="mb-24">
          <table className="table table-bordered mb-0">
            <thead>
              <tr>
                <th>{label('date')}</th>
                <th>{label('student')}</th>
                <th>{label('place')}</th>
                <th>{label('reason')}</th>
                <th>{label('origin')}</th>
                <th>{label('convener')}</th>
                <th>{label('state')}</th>
                <th>{label('read')}</th>
                <th>{label('actions')}</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((s) => (
                <tr key={s.id} data-summons={s.id} data-state={s.state}>
                  <td>{dateTimeFr(s.date)}</td>
                  <td>{s.student_name || '—'}{s.class_name ? ` (${s.class_name})` : ''}</td>
                  <td>{s.place}</td>
                  <td style={{ whiteSpace: 'pre-line' }}>{s.reason}</td>
                  <td>{s.origin_type ? label(`origin.${s.origin_type}`) : '—'}</td>
                  <td>{s.convener_name || '—'}</td>
                  <td>{label(`state.${s.state}`)}</td>
                  <td>
                    <div>{label('read.student')} {dateTimeFr(s.student_read_at) || label('read.none')}</div>
                    <div>{label('read.family')} {dateTimeFr(s.family_read_at) || label('read.none')}</div>
                  </td>
                  <td>
                    <div className="d-flex gap-8 flex-wrap">
                      {s.state === 'PLANNED' && (
                        <button type="button" className="btn btn-outline-primary btn-sm" data-edit={s.id} onClick={() => open(formFromSummons(s))}>{label('change')}</button>
                      )}
                      {nextStates(s).map((target) => (
                        <button
                          key={target}
                          type="button"
                          className={`btn btn-sm ${target === 'CANCELLED' ? 'btn-outline-danger' : 'btn-outline-primary'}`}
                          data-to-state={target}
                          disabled={stateMut.isPending}
                          onClick={() => changeState(s, target)}
                        >
                          {label(`action.${target}`)}
                        </button>
                      ))}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pager page={page} hasNext={page + 1 < (listQuery.data?.page_count ?? 0)} onChange={setPage} />
    </div>
  );
}

export default Convocations;
