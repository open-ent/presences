-- Convocations d'élèves. Script rejouable : l'exécuter deux fois ne change rien.
-- summoned_at : heure locale de l'établissement (ex. 2027-01-12 14:30:00 = 14 h 30 sur place), comme les autres dates du module.
CREATE TABLE IF NOT EXISTS incidents.summons (
    id bigserial,
    structure_id character varying (36) NOT NULL,
    student_id character varying (36) NOT NULL,
    summoned_at timestamp without time zone NOT NULL,
    place text NOT NULL,
    reason text NOT NULL,
    convener_id character varying (36) NOT NULL,
    -- Origine facultative. Exemple : ('PUNISHMENT', identifiant de la punition) ; ('LIST', NULL) depuis une liste d'élèves.
    origin_type character varying (20),
    origin_id character varying (64),
    state character varying (20) NOT NULL DEFAULT 'PLANNED',
    -- Accusés de lecture : le premier de chaque côté est conservé.
    student_read_at timestamp with time zone,
    family_read_at timestamp with time zone,
    family_read_by character varying (36),
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT summons_pkey PRIMARY KEY (id),
    CONSTRAINT summons_state_check CHECK (state IN ('PLANNED', 'HONORED', 'NOT_HONORED', 'CANCELLED')),
    CONSTRAINT summons_origin_type_check CHECK (origin_type IN ('ABSENCE', 'PUNISHMENT', 'SANCTION', 'RECORD', 'LIST')),
    CONSTRAINT summons_origin_check CHECK (origin_id IS NULL OR origin_type IS NOT NULL)
);

CREATE INDEX IF NOT EXISTS summons_structure_date_idx ON incidents.summons (structure_id, summoned_at);
CREATE INDEX IF NOT EXISTS summons_student_idx ON incidents.summons (student_id);

-- Mêmes droits que les autres tables (script 025), seulement si le rôle existe.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'apps') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE, TRUNCATE ON incidents.summons TO "apps";
        GRANT USAGE, SELECT, UPDATE ON SEQUENCE incidents.summons_id_seq TO "apps";
    END IF;
END $$;
