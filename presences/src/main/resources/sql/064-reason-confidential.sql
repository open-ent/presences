-- Motif confidentiel : une absence saisie avec ce motif reste visible du personnel (registre, liste des absences)
-- mais n'est ni publiée aux élèves et aux parents, ni comptée dans le bulletin et les récapitulatifs
-- (ex. « Rendez-vous chez l'infirmière scolaire »). Les motifs existants ne le sont pas. Rejouable sans effet.
ALTER TABLE presences.reason
    ADD COLUMN IF NOT EXISTS confidential boolean NOT NULL DEFAULT false;
