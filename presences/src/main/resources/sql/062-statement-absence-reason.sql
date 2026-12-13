-- Motif choisi par la famille lorsqu'elle déclare une absence (parcours « le parent justifie une absence en
-- sélectionnant un motif »). Le motif est l'un des motifs d'absence non masqués de l'établissement ; il reste
-- facultatif (les déclarations antérieures et celles sans motif gardent NULL). Si la vie scolaire supprime
-- le motif, la déclaration le perd sans être supprimée.
ALTER TABLE presences.statement_absence
    ADD COLUMN reason_id bigint;

ALTER TABLE presences.statement_absence
    ADD CONSTRAINT fk_statement_absence_reason_id FOREIGN KEY (reason_id)
        REFERENCES presences.reason (id) MATCH SIMPLE ON UPDATE NO ACTION ON DELETE SET NULL;
