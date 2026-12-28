-- Défauts de carnet : type du défaut (carnet oublié, signature manquante, carnet non tenu) et agent qui l'a saisi.
-- Les lignes existantes sont des carnets oubliés, saisis par un agent inconnu.
ALTER TABLE presences.forgotten_notebook ADD COLUMN type character varying(20) NOT NULL DEFAULT 'FORGOTTEN';
ALTER TABLE presences.forgotten_notebook ADD COLUMN created_by character varying(36);
ALTER TABLE presences.forgotten_notebook ADD CONSTRAINT forgotten_notebook_type_check
    CHECK (type IN ('FORGOTTEN', 'MISSING_SIGNATURE', 'NOT_KEPT'));
-- Un élève peut avoir deux défauts de types différents le même jour.
ALTER TABLE presences.forgotten_notebook DROP CONSTRAINT uniq_forgotten_notebook;
ALTER TABLE presences.forgotten_notebook ADD CONSTRAINT uniq_forgotten_notebook UNIQUE (date, student_id, structure_id, type);
