/** Heures manquées par l'enfant, rapportées aux heures de la classe (vue famille) : types et affichage (fonctions pures). */

/** Ligne du tableau : une matière (`subject_id` nul = cours sans matière, ex. un cours exceptionnel). */
export interface MissedHoursSubject {
  subject_id: string | null;
  name: string;
  class_minutes: number;
  missed_minutes: number;
}

export interface MissedHours {
  subjects: MissedHoursSubject[];
  total: { class_minutes: number; missed_minutes: number };
}

/** Durée en heures et minutes ; une valeur négative ou absente vaut zéro. Ex. : 90 → « 1 h 30 », 120 → « 2 h », 0 → « 0 h ». */
export function formatDuration(minutes: number): string {
  const m = Math.max(0, Math.round(minutes || 0));
  const h = Math.floor(m / 60);
  const rest = m % 60;
  return rest === 0 ? `${h} h` : `${h} h ${String(rest).padStart(2, '0')}`;
}

/** Part des heures manquées dans les heures de la classe, en pourcentage entier (0 si la classe n'a aucune heure). Ex. : 90 sur 480 → 19. */
export function missedShare(missed: number, classMinutes: number): number {
  return classMinutes > 0 ? Math.round((missed / classMinutes) * 100) : 0;
}

/** Réponse du serveur normalisée : champs absents ramenés à des valeurs vides. */
export function normalizeMissedHours(data: Partial<MissedHours> | null | undefined): MissedHours {
  return {
    subjects: (data?.subjects ?? []).map((s) => ({
      subject_id: s.subject_id ?? null,
      name: s.name ?? '',
      class_minutes: s.class_minutes ?? 0,
      missed_minutes: s.missed_minutes ?? 0,
    })),
    total: { class_minutes: data?.total?.class_minutes ?? 0, missed_minutes: data?.total?.missed_minutes ?? 0 },
  };
}
