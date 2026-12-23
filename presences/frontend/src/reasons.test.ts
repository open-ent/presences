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
