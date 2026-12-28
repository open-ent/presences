import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';

import { api } from '../api';
import { formatDuration, missedShare } from '../missedHours';
import { QueryErrors } from './QueryErrors';

/**
 * Tableau « Heures manquées / heures de la classe » du suivi de présence (vue de l'élève ou de son responsable) :
 * par matière, les heures de cours de la classe et celles que l'enfant a manquées sur la période choisie, avec un total.
 */
export function MissedHoursTable({ structureId, studentId, start, end }: { structureId: string; studentId: string; start: string; end: string }) {
  const { t } = useTranslation(['presences', 'common']);
  const query = useQuery({
    queryKey: ['pres', 'missed-hours', structureId, studentId, start, end],
    queryFn: () => api.getMissedHours(structureId, studentId, start, end),
    enabled: !!structureId && !!studentId,
  });
  const data = query.data;

  return (
    <section className="card p-16 mt-16" data-missed-hours>
      <h2 style={{ fontSize: 15, fontWeight: 700 }} className="mb-8">{t('presences.student.missed.hours.title', { defaultValue: 'Heures manquées par matière' })}</h2>
      <p className="text-muted mb-12" style={{ fontSize: 13 }} data-missed-hours-help>
        {t('presences.student.missed.hours.help', { defaultValue: "Pour chaque matière : les heures de cours dont l'appel a été commencé ou terminé pour la classe, et les heures d'absence de l'enfant, sur la période choisie plus haut. Exemple : « Mathématiques : 8 h de classe, 1 h 30 manquée » signifie que l'enfant a manqué 1 h 30 sur 8 h de cours de mathématiques. Les absences dont le motif est confidentiel n'apparaissent pas ici." })}
      </p>
      <QueryErrors queries={[query]} />
      {query.isLoading && <p>{t('presences.loading', { defaultValue: 'Chargement…' })}</p>}
      {data && data.subjects.length === 0 && (
        <p className="text-muted mb-0">{t('presences.student.missed.hours.none', { defaultValue: 'Aucun cours avec appel sur la période.' })}</p>
      )}
      {data && data.subjects.length > 0 && (
        <table className="table mb-0">
          <thead>
            <tr>
              <th scope="col">{t('presences.student.missed.hours.subject', { defaultValue: 'Matière' })}</th>
              <th scope="col" className="text-end">{t('presences.student.missed.hours.class', { defaultValue: 'Heures de la classe' })}</th>
              <th scope="col" className="text-end">{t('presences.student.missed.hours.missed', { defaultValue: 'Heures manquées' })}</th>
              <th scope="col" className="text-end">{t('presences.student.missed.hours.share', { defaultValue: 'Part manquée' })}</th>
            </tr>
          </thead>
          <tbody>
            {data.subjects.map((s) => (
              <tr key={s.subject_id ?? 'sans-matiere'} data-missed-subject={s.subject_id ?? ''}>
                <td>{s.name || t('presences.student.missed.hours.no.subject', { defaultValue: 'Autre cours (sans matière)' })}</td>
                <td className="text-end" data-class-hours>{formatDuration(s.class_minutes)}</td>
                <td className="text-end" data-missed-hours-value>{formatDuration(s.missed_minutes)}</td>
                <td className="text-end">{missedShare(s.missed_minutes, s.class_minutes)} %</td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr data-missed-total>
              <th scope="row">{t('presences.student.missed.hours.total', { defaultValue: 'Total' })}</th>
              <th className="text-end" data-class-hours>{formatDuration(data.total.class_minutes)}</th>
              <th className="text-end" data-missed-hours-value>{formatDuration(data.total.missed_minutes)}</th>
              <th className="text-end">{missedShare(data.total.missed_minutes, data.total.class_minutes)} %</th>
            </tr>
          </tfoot>
        </table>
      )}
    </section>
  );
}
