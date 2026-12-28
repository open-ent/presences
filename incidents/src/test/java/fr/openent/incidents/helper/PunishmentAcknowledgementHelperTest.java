package fr.openent.incidents.helper;

import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;

import static org.junit.Assert.*;

public class PunishmentAcknowledgementHelperTest {

    private static JsonObject punishment(String studentId, String structureId) {
        return new JsonObject().put("student_id", studentId).put("structure_id", structureId);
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

    @Test
    public void parentAcknowledgesOwnChildOnly() {
        UserInfos parent = user("parent1", "s1", "eleveA");
        assertTrue(PunishmentAcknowledgementHelper.canAcknowledgeAsFamily(parent, punishment("eleveA", "s1"), true));
        // Critère 4 : un parent ne peut accuser que pour son enfant.
        assertFalse(PunishmentAcknowledgementHelper.canAcknowledgeAsFamily(parent, punishment("eleveB", "s1"), true));
    }

    @Test
    public void parentWithoutFamilyRightIsRefused() {
        assertFalse(PunishmentAcknowledgementHelper.canAcknowledgeAsFamily(user("parent1", "s1", "eleveA"), punishment("eleveA", "s1"), false));
    }

    @Test
    public void studentAcknowledgesOwnPunishmentOnly() {
        UserInfos student = user("eleveA", "s1");
        assertTrue(PunishmentAcknowledgementHelper.canAcknowledgeAsFamily(student, punishment("eleveA", "s1"), false));
        assertFalse(PunishmentAcknowledgementHelper.canAcknowledgeAsFamily(student, punishment("eleveB", "s1"), true));
    }

    @Test
    public void familyRefusedWithoutUserOrStudent() {
        assertFalse(PunishmentAcknowledgementHelper.canAcknowledgeAsFamily(null, punishment("eleveA", "s1"), true));
        assertFalse(PunishmentAcknowledgementHelper.canAcknowledgeAsFamily(user("p", "s1", "eleveA"), new JsonObject(), true));
    }

    @Test
    public void staffNeedsRightAndSameStructure() {
        UserInfos staff = user("cpe1", "s1");
        assertTrue(PunishmentAcknowledgementHelper.canAcknowledgeAsStaff(staff, punishment("eleveA", "s1"), true, false));
        assertFalse(PunishmentAcknowledgementHelper.canAcknowledgeAsStaff(staff, punishment("eleveA", "s1"), false, false));
        assertFalse(PunishmentAcknowledgementHelper.canAcknowledgeAsStaff(staff, punishment("eleveA", "s2"), true, false));
        assertTrue(PunishmentAcknowledgementHelper.canAcknowledgeAsStaff(staff, punishment("eleveA", "s2"), false, true));
    }

    @Test
    public void buildMentionsAuthorAndBehalf() {
        JsonObject ack = PunishmentAcknowledgementHelper.build(user("cpe1", "s1"), true, new Date(0L));
        assertEquals("cpe1", ack.getString("acknowledged_by"));
        assertEquals("Claire Martin", ack.getString("acknowledged_by_name"));
        assertTrue(ack.getBoolean("acknowledged_on_behalf"));
        assertNotNull(ack.getString("acknowledged_at"));
        assertFalse(PunishmentAcknowledgementHelper.build(user("p", "s1"), false, new Date()).getBoolean("acknowledged_on_behalf"));
    }

    @Test
    public void existingKeepsOnlyAcknowledgementKeys() {
        JsonObject doc = punishment("eleveA", "s1").put("acknowledged_at", "2026-03-12 08:05:00")
                .put("acknowledged_by", "parent1").put("acknowledged_on_behalf", false).put("description", "x");
        JsonObject ack = PunishmentAcknowledgementHelper.existing(doc);
        assertEquals("parent1", ack.getString("acknowledged_by"));
        assertFalse(ack.containsKey("description"));
        assertFalse(ack.containsKey("student_id"));
        assertTrue(PunishmentAcknowledgementHelper.existing(punishment("eleveA", "s1")).isEmpty());
    }

    @Test
    public void responseFlagsAlreadyAcknowledged() {
        JsonObject kept = new JsonObject().put("acknowledged_at", "2026-03-12 08:05:00");
        JsonObject response = PunishmentAcknowledgementHelper.response("p1", kept, true);
        assertTrue(response.getBoolean("already"));
        assertEquals("p1", response.getString("id"));
        assertFalse(kept.containsKey("already"));
    }
}
