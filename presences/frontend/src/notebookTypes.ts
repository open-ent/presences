// Types de défaut de carnet de correspondance (même liste que le serveur : migration 066).
export type NotebookDefaultType = 'FORGOTTEN' | 'MISSING_SIGNATURE' | 'NOT_KEPT';

export const NOTEBOOK_DEFAULT_TYPES: NotebookDefaultType[] = ['FORGOTTEN', 'MISSING_SIGNATURE', 'NOT_KEPT'];

export const NOTEBOOK_TYPE_LABEL: Record<NotebookDefaultType, string> = {
  FORGOTTEN: 'Carnet oublié',
  MISSING_SIGNATURE: 'Signature manquante',
  NOT_KEPT: 'Carnet non tenu',
};

/** Libellé lisible d'un type reçu du serveur ; un type absent (ancienne saisie) est un carnet oublié. Ex. : « NOT_KEPT » → « Carnet non tenu ». */
export const notebookTypeLabel = (type?: string | null): string =>
  NOTEBOOK_TYPE_LABEL[(type ?? 'FORGOTTEN') as NotebookDefaultType] ?? NOTEBOOK_TYPE_LABEL.FORGOTTEN;

export const isNotebookType = (v: string): v is NotebookDefaultType => (NOTEBOOK_DEFAULT_TYPES as string[]).includes(v);
