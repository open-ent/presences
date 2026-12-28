import type { SectorRow } from '../indicators';
import { absenceSelected, displayCount, EventType, isRateType, sectorName, weightedRate } from '../indicators';
import { statLabel } from '../utils';

/**
 * Tableau des statistiques regroupées par filière : une ligne par filière avec son nombre d'élèves et ses totaux
 * (ou son taux d'absentéisme en mode « taux »), puis une ligne « Ensemble » qui retrouve le taux de la période.
 */
export function SectorTable({ rows, types, rateMode, studentsTotal }: { rows: SectorRow[]; types: EventType[]; rateMode: boolean; studentsTotal: number }) {
  const columns: string[] = [...(absenceSelected(types) ? ['ABSENCE_TOTAL'] : []), ...types];
  const all = (c: string) => rows.reduce((n, r) => n + (r.statistics[c]?.count ?? 0), 0);
  return (
    <div style={{ overflowX: 'auto' }}>
      <table className="table table-bordered mb-0" data-sector-table>
        <thead>
          <tr>
            <th>Filière</th>
            <th className="text-center">Élèves</th>
            {columns.map((c) => <th key={c} className="text-center" data-col={c}>{c === 'ABSENCE_TOTAL' ? 'Total absences' : statLabel(c)}</th>)}
          </tr>
        </thead>
        <tbody>
          {rows.map((r) => (
            <tr key={r.sector ?? '__none__'} data-sector={r.sector ?? ''}>
              <td>{sectorName(r.sector)}</td>
              <td className="text-center">{r.students}</td>
              {columns.map((c) => {
                const st = r.statistics[c];
                return <td key={c} className="text-center">{st ? displayCount(c, st.count, st.rate, rateMode && isRateType(c)) : '-'}</td>;
              })}
            </tr>
          ))}
          <tr className="table-light text-center" data-sector-total>
            <td className="text-start">Ensemble</td>
            <td>{studentsTotal}</td>
            {columns.map((c) => <td key={c}>{all(c) > 0 || rateMode ? displayCount(c, all(c), weightedRate(rows, c), rateMode && isRateType(c)) : '-'}</td>)}
          </tr>
        </tbody>
      </table>
    </div>
  );
}

export default SectorTable;
