package fr.openent.presences.security;

import fr.openent.presences.service.impl.DefaultAbsenceService;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Mise à jour des absences d'élèves d'une absence collective. Exemple : PUT .../collectives/9 avec reasonId = null (motif retiré)
 * → les absences des élèves de la collective 9 passent aussi à reason_id = null (elles gardaient le motif 9 auparavant).
 */
public class MotifCollectiveRetireTest {
    private JsonObject corps(Object reason) {
        return new JsonObject().put("start_date", "2026-12-01 08:00:00").put("end_date", "2026-12-01 17:00:00")
                .put("structure_id", "A").put("reason_id", reason);
    }

    @Test public void motifRetireEstRecopieEnNull() {
        JsonObject s = DefaultAbsenceService.miseAJourDepuisCollectiveStatement(corps(null), 9L);
        assertTrue(s.getString("statement").contains("reason_id = ?"));
        JsonArray v = s.getJsonArray("values");
        assertEquals(5, v.size());
        assertNull(v.getValue(2));
        assertEquals(9L, v.getLong(3).longValue());
        assertEquals("A", v.getString(4));
    }

    @Test public void motifPoseEstRecopie() {
        JsonArray v = DefaultAbsenceService.miseAJourDepuisCollectiveStatement(corps(4), 9L).getJsonArray("values");
        assertEquals(4, v.getInteger(2).intValue());
        assertEquals(5, v.size());
    }

    @Test public void regularisationFacultativeInchangee() {
        JsonObject sans = DefaultAbsenceService.miseAJourDepuisCollectiveStatement(corps(null), 9L);
        assertFalse(sans.getString("statement").contains("counsellor_regularisation"));
        JsonObject avec = DefaultAbsenceService.miseAJourDepuisCollectiveStatement(corps(null).put("counsellor_regularisation", true), 9L);
        assertTrue(avec.getString("statement").contains("reason_id = ?, counsellor_regularisation = ?"));
        assertEquals(6, avec.getJsonArray("values").size());
        assertNull(avec.getJsonArray("values").getValue(2));
        assertEquals(true, avec.getJsonArray("values").getBoolean(3));
    }

    @Test public void clauseWhereLieeALaCollectiveEtALEtablissement() {
        assertTrue(DefaultAbsenceService.miseAJourDepuisCollectiveStatement(corps(null), 9L).getString("statement")
                .endsWith(" WHERE collective_id = ? AND structure_id = ?"));
    }
}
