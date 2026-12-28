-- Accusé de réception d'une observation (événement de type remarque) : « J'ai pris connaissance » de l'élève ou de son
-- responsable, ou saisi par le personnel au nom de la famille. Seul le premier accusé est conservé.
-- Exemple : la mère de l'élève A accuse l'observation du 12/03 -> acknowledged_on_behalf = false ;
-- la vie scolaire saisit l'accusé au nom de la famille -> acknowledged_on_behalf = true, avec le nom de l'agent.
-- Rejouable sans effet. Les colonnes restent vides pour les autres types d'événements.
ALTER TABLE presences.event
    ADD COLUMN IF NOT EXISTS acknowledged_at timestamp without time zone,
    ADD COLUMN IF NOT EXISTS acknowledged_by character varying (36),
    ADD COLUMN IF NOT EXISTS acknowledged_by_name text,
    ADD COLUMN IF NOT EXISTS acknowledged_on_behalf boolean;
