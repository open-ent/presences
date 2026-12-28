import type { Reason, ReasonInput, ReasonUpdateInput } from './api';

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

/** Ce que l'écran permet de modifier sur un motif existant. */
export interface ReasonChanges { label: string; proving: boolean; confidential: boolean }

/**
 * Corps de modification d'un motif existant. Le serveur exige tous les champs : ceux que l'écran ne propose pas
 * (conformité, masquage, alertes ignorées) reprennent la valeur actuelle, pour ne rien changer par mégarde.
 * Ex. : cocher « Confidentiel » sur « Maladie » laisse son justificatif et ses alertes inchangés.
 */
export function buildReasonUpdate(structureId: string, reason: Reason, changes: ReasonChanges): ReasonUpdateInput {
  const rules = reason.reason_alert_rules ?? [];
  return {
    id: reason.id,
    structureId,
    label: changes.label.trim(),
    absenceCompliance: !!reason.absence_compliance,
    proving: changes.proving,
    hidden: !!reason.hidden,
    excludeAlertRegularised: rules.includes('REGULARIZED'),
    excludeAlertNoRegularised: rules.includes('UNREGULARIZED'),
    excludeAlertLateness: rules.includes('LATENESS'),
    confidential: changes.confidential,
  };
}

/** Un motif propre à la structure se modifie ; un motif commun à toutes les structures (« -1 ») ne se modifie pas ici. */
export function isReasonEditable(reason: Reason, structureId: string): boolean {
  return !reason.structure_id || reason.structure_id === structureId;
}
