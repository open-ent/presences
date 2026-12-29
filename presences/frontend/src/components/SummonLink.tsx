import { useTranslation } from 'react-i18next';

import { useRights } from '../rights';
import { useStructure } from '../structure';
import { SummonsOrigin, summonsLink } from '../summons';

/**
 * Bouton « Convoquer » vers le module Incidents. Absent sans le droit de saisir une punition ou une sanction, et dans
 * un établissement du 1er degré ; grisé tant qu'aucun élève n'est choisi. `count` ajoute le nombre d'élèves.
 */
export function SummonLink({ students, origin, originId, className = '', count = false }: {
  students: Array<{ id: string; name: string }>; origin: SummonsOrigin; originId?: string; className?: string; count?: boolean;
}) {
  const { t } = useTranslation(['presences', 'common']);
  const { summon } = useRights();
  const { structureId } = useStructure();
  if (!summon) return null;
  const none = students.length === 0;
  return (
    <a
      className={`btn btn-outline-primary ${className}${none ? ' disabled' : ''}`}
      data-summon={originId ?? origin}
      aria-disabled={none}
      href={none ? undefined : summonsLink({ students, origin, originId, structureId })}
    >
      {t('presences.summon', { defaultValue: 'Convoquer' })}{count ? ` (${students.length})` : ''}
    </a>
  );
}
