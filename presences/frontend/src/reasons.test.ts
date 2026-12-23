import { describe, expect, it } from 'vitest';
import { buildReasonInput } from './reasons';

describe('buildReasonInput', () => {
  it('transmet le caractère confidentiel et nettoie le libellé', () => {
    expect(buildReasonInput('s1', '  Rendez-vous infirmière ', false, true)).toEqual({
      structureId: 's1',
      label: 'Rendez-vous infirmière',
      absenceCompliance: false,
      proving: false,
      excludeAlertRegularised: false,
      excludeAlertNoRegularised: false,
      confidential: true,
    });
  });

  it('un motif ordinaire est envoyé non confidentiel (valeur explicite, pas absente)', () => {
    const input = buildReasonInput('s1', 'Maladie', true, false);
    expect(input.confidential).toBe(false);
    expect(input.proving).toBe(true);
  });
});

import { buildReasonUpdate, isReasonEditable } from './reasons';

describe('buildReasonUpdate', () => {
  const reason = { id: 7, label: 'Maladie', proving: true, hidden: false, absence_compliance: true, reason_alert_rules: ['UNREGULARIZED'] };

  it('rend le motif confidentiel sans toucher au reste', () => {
    expect(buildReasonUpdate('s1', reason, { label: ' Maladie ', proving: true, confidential: true })).toEqual({
      id: 7, structureId: 's1', label: 'Maladie', absenceCompliance: true, proving: true, hidden: false,
      excludeAlertRegularised: false, excludeAlertNoRegularised: true, excludeAlertLateness: false, confidential: true,
    });
  });

  it('un motif retiré de la confidentialité est envoyé avec confidential=false explicite', () => {
    expect(buildReasonUpdate('s1', { ...reason, confidential: true }, { label: 'Maladie', proving: false, confidential: false }).confidential).toBe(false);
  });

  it('motif sans règle d\'alerte ni conformité : valeurs fausses, jamais indéfinies', () => {
    const body = buildReasonUpdate('s1', { id: 8, label: 'Autre' }, { label: 'Autre', proving: false, confidential: false });
    expect(body).toMatchObject({ absenceCompliance: false, hidden: false, excludeAlertRegularised: false, excludeAlertNoRegularised: false, excludeAlertLateness: false });
  });
});

describe('isReasonEditable', () => {
  it('seuls les motifs de la structure sont modifiables', () => {
    expect(isReasonEditable({ id: 1, label: 'a', structure_id: 's1' }, 's1')).toBe(true);
    expect(isReasonEditable({ id: 2, label: 'b', structure_id: '-1' }, 's1')).toBe(false);
  });
});
