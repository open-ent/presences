import type { ReasonInput } from './api';

/**
 * Corps de création d'un motif d'absence depuis le formulaire de paramétrage.
 * Le libellé est nettoyé des espaces de bord ; un motif confidentiel reste visible du personnel mais n'est ni publié
 * aux élèves et aux parents ni compté dans le bulletin. Ex. : « Rendez-vous infirmière » + confidentiel.
 */
export function buildReasonInput(structureId: string, label: string, proving: boolean, confidential: boolean): ReasonInput {
  return {
    structureId,
    label: label.trim(),
    absenceCompliance: false,
    proving,
    excludeAlertRegularised: false,
    excludeAlertNoRegularised: false,
    confidential,
  };
}
