import { describe, expect, it } from 'vitest';

import { alerteLabel, classeLabel, dateFr, eleveNom, heure, jour, nomComplet, normalizeReason, ouiNon, seuil, visibleByLabel, schoolYear, todayIso } from './utils';

describe('visibleByLabel', () => {
  it('retire les masqués et trie par libellé', () => {
    const arr = [
      { label: 'Zèbre', hidden: false },
      { label: 'caché', hidden: true },
      { label: 'Abeille', hidden: false },
    ];
    expect(visibleByLabel(arr).map((x) => x.label)).toEqual(['Abeille', 'Zèbre']);
  });
  it('tri insensible aux accents/casse', () => {
    const arr = [{ label: 'Éveil' }, { label: 'anglais' }, { label: 'Biologie' }];
    expect(visibleByLabel(arr).map((x) => x.label)).toEqual(['anglais', 'Biologie', 'Éveil']);
  });
});

describe('ouiNon', () => {
  it('mappe le booléen', () => {
    expect(ouiNon(true)).toBe('Oui');
    expect(ouiNon(false)).toBe('Non');
    expect(ouiNon(undefined)).toBe('Non');
  });
});

describe('seuil', () => {
  it('affiche le nombre ou un tiret', () => {
    expect(seuil(3)).toBe('3');
    expect(seuil(0)).toBe('—');
    expect(seuil(undefined)).toBe('—');
  });
});

describe('heure', () => {
  it('extrait HH:mm d’une date SQL ou ISO', () => {
    expect(heure('2025-10-14 08:00:00')).toBe('08:00');
    expect(heure('2025-10-14T09:30:00.000')).toBe('09:30');
  });
  it('renvoie vide si illisible', () => {
    expect(heure('')).toBe('');
    expect(heure(undefined)).toBe('');
  });
});

describe('alerteLabel', () => {
  it('mappe les types connus, passe-plat sinon', () => {
    expect(alerteLabel('ABSENCE')).toBe('Absences');
    expect(alerteLabel('LATENESS')).toBe('Retards');
    expect(alerteLabel('INCIDENT')).toBe('Incidents');
    expect(alerteLabel('FORGOTTEN_NOTEBOOK')).toBe('Oublis de carnet');
    expect(alerteLabel('AUTRE')).toBe('AUTRE');
  });
});

describe('jour', () => {
  it('formate une Date en YYYY-MM-DD (jour local)', () => {
    expect(jour(new Date(2026, 6, 4))).toBe('2026-07-04');
    expect(jour(new Date(2025, 0, 9))).toBe('2025-01-09');
  });
});

describe('dateFr', () => {
  it('convertit une date backend en jj/mm/aaaa', () => {
    expect(dateFr('2026-07-04 08:00:00')).toBe('04/07/2026');
    expect(dateFr('2025-01-09T10:30:00.000')).toBe('09/01/2025');
    expect(dateFr(undefined)).toBe('');
    expect(dateFr('xxx')).toBe('');
  });
});

describe('nomComplet', () => {
  it('assemble « NOM Prénom » et tolère les absents', () => {
    expect(nomComplet('BARUWAL001', 'Wyllan')).toBe('BARUWAL001 Wyllan');
    expect(nomComplet('DUPONT')).toBe('DUPONT');
    expect(nomComplet(undefined, 'Léa')).toBe('Léa');
    expect(nomComplet()).toBe('');
  });
});

describe('classeLabel', () => {
  it('privilégie class_name, sinon 1re classe/groupe, sinon tiret', () => {
    expect(classeLabel({ class_name: '2PROCRM' })).toBe('2PROCRM');
    expect(classeLabel({ classes: ['6A', '6B'] })).toBe('6A');
    expect(classeLabel({ groups: ['Groupe LV1'] })).toBe('Groupe LV1');
    expect(classeLabel({})).toBe('—');
  });
});

describe('eleveNom', () => {
  it('choisit le premier nom disponible', () => {
    expect(eleveNom({ display_name: 'DOE John' })).toBe('DOE John');
    expect(eleveNom({ student: { displayName: 'ROE Jane' } })).toBe('ROE Jane');
    expect(eleveNom({ student: { name: 'X' } })).toBe('X');
    expect(eleveNom({ student_id: 'id-1' })).toBe('id-1');
    expect(eleveNom({})).toBe('—');
  });
});

describe('dates par défaut', () => {
  it('année scolaire : septembre à août, quel que soit le mois courant', () => {
    expect(schoolYear(new Date(2026, 9, 22))).toEqual({ start: '2026-09-01', end: '2027-08-31' });
    expect(schoolYear(new Date(2027, 0, 5))).toEqual({ start: '2026-09-01', end: '2027-08-31' });
    expect(schoolYear(new Date(2026, 7, 31))).toEqual({ start: '2025-09-01', end: '2026-08-31' });
    expect(schoolYear(new Date(2026, 8, 1))).toEqual({ start: '2026-09-01', end: '2027-08-31' });
  });
  it('jour courant au format ISO, sans décalage UTC', () => {
    expect(todayIso(new Date(2026, 9, 22, 23, 59))).toBe('2026-10-22');
    expect(todayIso(new Date(2026, 0, 5, 0, 1))).toBe('2026-01-05');
  });
});

describe('normalizeReason', () => {
  const tr = (k: string) => (k === 'presences.absence.select.multiple' ? 'Motifs multiples' : k);
  it('traduit un libellé qui est une clé i18n et masque le marqueur d’identifiant négatif', () => {
    expect(normalizeReason({ id: -1, label: 'presences.absence.select.multiple' }, tr)).toEqual({ id: -1, label: 'Motifs multiples', hidden: true });
  });
  it('laisse un libellé ordinaire et un motif visible intacts', () => {
    expect(normalizeReason({ id: 4, label: 'Maladie de l’enfant' }, tr)).toEqual({ id: 4, label: 'Maladie de l’enfant', hidden: false });
    expect(normalizeReason({ id: 5, label: 'Rendez-vous médical.', hidden: false }, tr)).toMatchObject({ label: 'Rendez-vous médical.', hidden: false });
  });
  it('traduit le libellé de substitution d’un motif confidentiel renvoyé à un enseignant sans droit de gestion', () => {
    const trMasque = (k: string) => (k === 'presences.reason.confidential.masked' ? 'Motif confidentiel' : k);
    expect(normalizeReason({ id: 7, label: 'presences.reason.confidential.masked' }, trMasque).label).toBe('Motif confidentiel');
    // Pour le personnel ayant le droit de gestion, le serveur envoie le vrai libellé : inchangé
    expect(normalizeReason({ id: 7, label: 'Rendez-vous infirmière' }, trMasque).label).toBe('Rendez-vous infirmière');
  });
  it('conserve un masquage déjà posé par le serveur', () => {
    expect(normalizeReason({ id: 9, label: 'Ancien', hidden: true }, tr).hidden).toBe(true);
  });
});
