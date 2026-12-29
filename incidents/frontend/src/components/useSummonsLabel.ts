import { useTranslation } from 'react-i18next';

import { LABELS, LabelKey } from '../summons';

/** Libellé d'une convocation : clé « incidents.summons.<clé> », texte français à défaut. */
export function useSummonsLabel() {
  const { t } = useTranslation(['incidents', 'common']);
  return (key: LabelKey): string => t(`incidents.summons.${key}`, { defaultValue: LABELS[key] });
}
