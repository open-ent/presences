-- Défauts de carnet : type du défaut (carnet oublié, signature manquante, carnet non tenu) et agent qui l'a saisi.
-- Les lignes existantes sont des carnets oubliés, saisis par un agent inconnu.
-- Rejouable sans effet : colonnes en IF NOT EXISTS, contraintes supprimées (IF EXISTS) puis recréées.
-- Exemple : rejouée sur une base où la 066 est déjà passée, elle recrée les deux contraintes à l'identique, sans erreur
-- « column already exists » ni « constraint already exists ».
ALTER TABLE presences.forgotten_notebook ADD COLUMN IF NOT EXISTS type character varying(20) NOT NULL DEFAULT 'FORGOTTEN';
ALTER TABLE presences.forgotten_notebook ADD COLUMN IF NOT EXISTS created_by character varying(36);
ALTER TABLE presences.forgotten_notebook DROP CONSTRAINT IF EXISTS forgotten_notebook_type_check;
ALTER TABLE presences.forgotten_notebook ADD CONSTRAINT forgotten_notebook_type_check
    CHECK (type IN ('FORGOTTEN', 'MISSING_SIGNATURE', 'NOT_KEPT'));
-- Un élève peut avoir deux défauts de types différents le même jour.
ALTER TABLE presences.forgotten_notebook DROP CONSTRAINT IF EXISTS uniq_forgotten_notebook;
ALTER TABLE presences.forgotten_notebook ADD CONSTRAINT uniq_forgotten_notebook UNIQUE (date, student_id, structure_id, type);
