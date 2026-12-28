-- Dispenses : enseignement à distance, document joint (justificatif, certificat…) et traçabilité des dépôts.
-- « À distance » : l'élève dispensé suit le cours à distance (ex. dispense de sport : il reste connecté et travaille).
-- Document joint : un seul fichier par dispense, stocké dans le stockage du socle ; la dispense garde son identifiant, son nom,
-- son type et sa taille (ex. certificat-medical.pdf, application/pdf, 204800). Une dispense récurrente recopie le document
-- dans chacune de ses dispenses ponctuelles générées. Rejouable sans effet.
ALTER TABLE presences.exemption
    ADD COLUMN IF NOT EXISTS remote_learning boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS attachment_id character varying(64),
    ADD COLUMN IF NOT EXISTS attachment_name text,
    ADD COLUMN IF NOT EXISTS attachment_content_type text,
    ADD COLUMN IF NOT EXISTS attachment_size bigint;

ALTER TABLE presences.exemption_recursive
    ADD COLUMN IF NOT EXISTS remote_learning boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS attachment_id character varying(64),
    ADD COLUMN IF NOT EXISTS attachment_name text,
    ADD COLUMN IF NOT EXISTS attachment_content_type text,
    ADD COLUMN IF NOT EXISTS attachment_size bigint;

CREATE INDEX IF NOT EXISTS idx_exemption_attachment_id ON presences.exemption (attachment_id) WHERE attachment_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_exemption_recursive_attachment_id ON presences.exemption_recursive (attachment_id) WHERE attachment_id IS NOT NULL;

-- Trace des fichiers réellement déposés par le module : un identifiant de fichier n'est accepté dans une dispense que
-- s'il figure ici (impossible de joindre le fichier d'un autre module), avec l'auteur du dépôt et la taille réelle mesurée.
CREATE TABLE IF NOT EXISTS presences.exemption_attachment_deposit (
    id character varying(64) NOT NULL,
    user_id character varying(36) NOT NULL,
    name text NOT NULL,
    content_type text,
    size bigint NOT NULL,
    created_at timestamp without time zone NOT NULL DEFAULT now(),
    CONSTRAINT exemption_attachment_deposit_pkey PRIMARY KEY (id)
);

DROP VIEW IF EXISTS presences.exemption_view;
CREATE VIEW presences.exemption_view
AS (
SELECT
    exemption.id as exemption_id,
    null as exemption_recursive_id,
    exemption.structure_id as structure_id,
    exemption.start_date as start_date,
    exemption.end_date as end_date,
    exemption.student_id as student_id,
    exemption.comment as comment,
    exemption.subject_id as subject_id,
    exemption.recursive_id as recursive_id,
    null as day_of_week,
    null as is_every_two_weeks,
    exemption.attendance as attendance,
    'PONCTUAL' as type,
    exemption.remote_learning as remote_learning,
    exemption.attachment_id as attachment_id,
    exemption.attachment_name as attachment_name,
    exemption.attachment_content_type as attachment_content_type,
    exemption.attachment_size as attachment_size
    FROM
    presences.exemption AS exemption
UNION
SELECT
    null as exemption_id,
    exemption_recursive.id as exemption_recursive_id,
    exemption_recursive.structure_id as structure_id,
    exemption_recursive.start_date as recursive_start_date,
    exemption_recursive.end_date as recursive_end_date,
    exemption_recursive.student_id as student_id,
    exemption_recursive.comment as comment,
    null as subject_id,
    null as recursive_id,
    exemption_recursive.day_of_week as day_of_week,
    exemption_recursive.is_every_two_weeks as is_every_two_weeks,
    exemption_recursive.attendance as attendance,
    'RECURSIVE' as type,
    exemption_recursive.remote_learning as remote_learning,
    exemption_recursive.attachment_id as attachment_id,
    exemption_recursive.attachment_name as attachment_name,
    exemption_recursive.attachment_content_type as attachment_content_type,
    exemption_recursive.attachment_size as attachment_size
    FROM
    presences.exemption_recursive as exemption_recursive
);
