-- Motifs proposés aux familles dans la déclaration d'absence. Un motif qui qualifie l'absence au lieu de
-- l'expliquer (« Motif non autorisé », posé par la vie scolaire) n'est pas un choix de famille. Les motifs
-- existants le restent, sauf celui de l'initialisation 1D, dont le libellé a été traduit à l'insertion.
ALTER TABLE presences.reason
    ADD COLUMN family_selectable boolean NOT NULL DEFAULT true;

UPDATE presences.reason
   SET family_selectable = false
 WHERE reason_type_id = 1
   AND label IN ('Motif non autorisé', 'presences.reasons.init.1d.5');
