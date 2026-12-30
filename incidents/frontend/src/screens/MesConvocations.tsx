import { useEdificeClient } from '@open-ent/react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';

import { api } from '../api';
import { Pager } from '../components/Pager';
import { QueryErrors } from '../components/QueryErrors';
import { useSummonsLabel } from '../components/useSummonsLabel';
import { dateTimeFr, ownReadAt } from '../summons';

/** Vue de l'élève et de ses responsables : leurs convocations et la confirmation de prise de connaissance. */
export function MesConvocations() {
  const label = useSummonsLabel();
  const qc = useQueryClient();
  const { user } = useEdificeClient();
  const [page, setPage] = useState(0);
  const query = useQuery({ queryKey: ['incidents', 'my-summons', page], queryFn: () => api.getMySummons(page) });
  const readMut = useMutation({ mutationFn: (id: number) => api.readSummons(id), onSuccess: () => qc.invalidateQueries({ queryKey: ['incidents', 'my-summons'] }) });
  const rows = query.data?.all ?? [];

  return (
    <div>
      <h1 className="mb-8">{label('family.title')}</h1>
      <p className="text-muted mb-16">{label('family.intro')}</p>
      <QueryErrors queries={[query]} />
      {readMut.isError && <div className="alert alert-warning" role="alert">{label('failed')}</div>}
      {query.isLoading && <p>{label('loading')}</p>}
      {query.isSuccess && rows.length === 0 && <p className="text-muted">{label('family.empty')}</p>}
      <ul className="list-unstyled">
        {rows.map((s) => {
          const readAt = ownReadAt(s, user?.type);
          return (
            <li key={s.id} className="border rounded p-16 mb-12" data-my-summons={s.id} data-state={s.state}>
              <h2 style={{ fontSize: 15, fontWeight: 700 }}>{dateTimeFr(s.date)} — {s.student_name}</h2>
              <p className="m-0"><strong>{label('state')} :</strong> {label(`state.${s.state}`)}</p>
              <p className="m-0"><strong>{label('place')} :</strong> {s.place}</p>
              <p className="m-0" style={{ whiteSpace: 'pre-line' }}><strong>{label('reason')} :</strong> {s.reason}</p>
              {s.convener_name && <p className="m-0"><strong>{label('convener')} :</strong> {s.convener_name}</p>}
              <div className="mt-8">
                {readAt ? (
                  <span className="text-muted" data-confirmed>{label('family.confirmed')} {dateTimeFr(readAt)}</span>
                ) : (
                  <button type="button" className="btn btn-primary btn-sm" data-confirm={s.id} disabled={readMut.isPending} onClick={() => readMut.mutate(s.id)}>{label('family.confirm')}</button>
                )}
              </div>
            </li>
          );
        })}
      </ul>
      <Pager page={page} hasNext={page + 1 < (query.data?.page_count ?? 0)} onChange={setPage} />
    </div>
  );
}

export default MesConvocations;
