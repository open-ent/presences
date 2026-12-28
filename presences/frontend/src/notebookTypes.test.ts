import { describe, expect, it } from 'vitest';
import { isNotebookType, notebookTypeLabel, NOTEBOOK_DEFAULT_TYPES } from './notebookTypes';

describe('types de défaut de carnet', () => {
  it('donne un libellé lisible par type', () => {
    expect(notebookTypeLabel('MISSING_SIGNATURE')).toBe('Signature manquante');
    expect(notebookTypeLabel('NOT_KEPT')).toBe('Carnet non tenu');
  });
  it('traite un type absent ou inconnu comme un carnet oublié', () => {
    expect(notebookTypeLabel(undefined)).toBe('Carnet oublié');
    expect(notebookTypeLabel('XYZ')).toBe('Carnet oublié');
  });
  it('reconnaît les trois types du serveur', () => {
    expect(NOTEBOOK_DEFAULT_TYPES.every(isNotebookType)).toBe(true);
    expect(isNotebookType('XYZ')).toBe(false);
  });
});
