package fr.openent.presences.helper;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

/** Accusé de réception des observations : règles d'accès pures et requêtes SQL émises. */
public class RemarkAcknowledgementHelperTest {

    private static JsonObject remark(String studentId, String structureId) {
        return new JsonObject().put("type_id", 4).put("student_id", studentId).put("structure_id", structureId);
    }

    private static UserInfos user(String id, String structure, String... children) {
        UserInfos user = new UserInfos();
        user.setUserId(id);
        user.setFirstName("Claire");
        user.setLastName("Martin");
        user.setStructures(Collections.singletonList(structure));
        user.setChildrenIds(Arrays.asList(children));
        return user;
    }

    // ── famille ──
    @Test public void parentVoitEtAccuseSesEnfantsSeulement() {
        UserInfos parent = user("parent1", "s1", "eleveA");
        assertTrue(RemarkAcknowledgementHelper.canActAsFamily(parent, "eleveA", true));
        assertFalse(RemarkAcknowledgementHelper.canActAsFamily(parent, "eleveB", true));
        assertTrue(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(parent, remark("eleveA", "s1"), true));
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(parent, remark("eleveB", "s1"), true));
    }
    @Test public void sansLeDroitDeConsultationRefus() {
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(user("parent1", "s1", "eleveA"), remark("eleveA", "s1"), false));
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(user("eleveA", "s1"), remark("eleveA", "s1"), false));
    }
    @Test public void eleveAccuseSaPropreObservationSeulement() {
        UserInfos eleve = user("eleveA", "s1");
        assertTrue(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(eleve, remark("eleveA", "s1"), true));
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(eleve, remark("eleveB", "s1"), true));
    }
    @Test public void seulesLesObservationsSontAccusables() {
        UserInfos parent = user("parent1", "s1", "eleveA");
        JsonObject absence = remark("eleveA", "s1").put("type_id", 1);
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(parent, absence, true));
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsStaff(parent, absence, true, true));
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(parent, new JsonObject().put("student_id", "eleveA"), true));
    }
    @Test public void sansUsagerNiEleveRefus() {
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(null, remark("eleveA", "s1"), true));
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(user("p", "s1", "eleveA"), null, true));
        assertFalse(RemarkAcknowledgementHelper.canActAsFamily(user("p", "s1", "eleveA"), null, true));
    }

    // ── personnel ──
    @Test public void personnelDuMemeEtablissementAvecLeDroit() {
        UserInfos staff = user("agent1", "s1");
        assertTrue(RemarkAcknowledgementHelper.canAcknowledgeAsStaff(staff, remark("eleveA", "s1"), true, false));
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsStaff(staff, remark("eleveA", "s2"), true, false));
        assertFalse(RemarkAcknowledgementHelper.canAcknowledgeAsStaff(staff, remark("eleveA", "s1"), false, false));
        assertTrue(RemarkAcknowledgementHelper.canAcknowledgeAsStaff(staff, remark("eleveA", "s2"), false, true));
    }

    // ── SQL ──
    @Test public void accuseSqlPremierGagneEtRemarqueSeulement() {
        UserInfos parent = user("parent1", "s1", "eleveA");
        JsonObject st = RemarkAcknowledgementHelper.acknowledgeStatement(42L, parent, false);
        String q = st.getString("statement");
        assertTrue(q, q.startsWith("UPDATE presences.event SET acknowledged_at = now()"));
        assertTrue(q, q.contains("WHERE id = ? AND type_id = ? AND acknowledged_at IS NULL RETURNING id"));
        assertEquals(Arrays.asList("parent1", "Claire Martin", false, 42L, 4), st.getJsonArray("values").getList());
    }
    @Test public void accuseSqlAuNomDeLaFamille() {
        JsonObject st = RemarkAcknowledgementHelper.acknowledgeStatement(7L, user("agent1", "s1"), true);
        assertEquals(true, st.getJsonArray("values").getBoolean(2));
    }
    @Test public void lectureSqlParEleveSansFiltre() {
        JsonObject st = RemarkAcknowledgementHelper.listStatement("eleveA", null, null, null);
        String q = st.getString("statement");
        assertTrue(q, q.contains("JOIN presences.register r ON r.id = e.register_id"));
        assertTrue(q, q.contains("WHERE e.student_id = ? AND e.type_id = ?"));
        assertTrue(q, q.contains("e.acknowledged_at, e.acknowledged_by, e.acknowledged_by_name, e.acknowledged_on_behalf"));
        assertFalse(q, q.contains("r.structure_id = ?"));
        assertTrue(q, q.endsWith("ORDER BY e.start_date DESC, e.id DESC"));
        assertEquals(Arrays.asList("eleveA", 4), st.getJsonArray("values").getList());
    }
    @Test public void lectureSqlAvecFiltres() {
        JsonObject st = RemarkAcknowledgementHelper.listStatement("eleveA", "s1", "2026-09-01", "2026-12-31");
        String q = st.getString("statement");
        assertTrue(q, q.contains("AND r.structure_id = ?"));
        assertTrue(q, q.contains("AND e.start_date >= ?::timestamp"));
        assertTrue(q, q.contains("AND e.start_date <= ?::timestamp"));
        assertEquals(Arrays.asList("eleveA", 4, "s1", "2026-09-01T00:00:00", "2026-12-31T23:59:59"), st.getJsonArray("values").getList());
    }

    // ── accusé retenu ──
    @Test public void accuseRetenuEtDejaFait() {
        JsonObject row = remark("eleveA", "s1").put("acknowledged_at", "2026-12-28T10:00:00")
                .put("acknowledged_by", "parent1").put("acknowledged_by_name", "Claire Martin").put("acknowledged_on_behalf", false);
        JsonObject kept = RemarkAcknowledgementHelper.existing(row);
        assertEquals(4, kept.size());
        JsonObject response = RemarkAcknowledgementHelper.response(42L, kept, true);
        assertEquals(Long.valueOf(42L), response.getLong("id"));
        assertTrue(response.getBoolean("already"));
        assertEquals("parent1", response.getString("acknowledged_by"));
    }
    @Test public void observationSansAccuseDonneUnAccuseVide() {
        assertTrue(RemarkAcknowledgementHelper.existing(remark("eleveA", "s1")).isEmpty());
        assertTrue(RemarkAcknowledgementHelper.existing(null).isEmpty());
    }
}
