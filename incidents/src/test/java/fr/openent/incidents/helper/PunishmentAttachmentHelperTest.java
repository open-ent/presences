package fr.openent.incidents.helper;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;
import org.junit.Test;
import org.powermock.reflect.Whitebox;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class PunishmentAttachmentHelperTest {

    private static JsonObject file(String id, String name, long size) {
        return new JsonObject().put("id", id).put("name", name).put("content_type", "application/pdf").put("size", size);
    }

    private static JsonObject punishment(String studentId, String structureId, JsonObject... files) {
        JsonArray attachments = new JsonArray();
        for (JsonObject f : files) attachments.add(f);
        return new JsonObject().put("student_id", studentId).put("structure_id", structureId)
                .put("fields", new JsonObject().put("attachments", attachments));
    }

    private static UserInfos user(String id, String structure, String... children) {
        UserInfos user = new UserInfos();
        user.setUserId(id);
        user.setStructures(Collections.singletonList(structure));
        user.setChildrenIds(Arrays.asList(children));
        return user;
    }

    @Test
    public void sanitizeKeepsOnlyKnownProperties() {
        JsonArray clean = PunishmentAttachmentHelper.sanitize(new JsonArray()
                .add(file("a", "devoir.pdf", 10).put("pirate", 1)).add("pas un objet"));
        assertEquals(1, clean.size());
        assertFalse(clean.getJsonObject(0).containsKey("pirate"));
        assertEquals("devoir.pdf", clean.getJsonObject(0).getString("name"));
    }

    @Test
    public void errorAcceptsThreeFilesOfTenMegabytes() {
        long max = PunishmentAttachmentHelper.MAX_SIZE;
        assertNull(PunishmentAttachmentHelper.error(new JsonArray().add(file("a", "1.pdf", max)).add(file("b", "2.pdf", 5)).add(file("c", "3.pdf", 0))));
        assertNull(PunishmentAttachmentHelper.error(new JsonArray()));
        assertNull(PunishmentAttachmentHelper.error(null));
    }

    @Test
    public void errorRefusesFourFiles() {
        JsonArray four = new JsonArray().add(file("a", "1", 1)).add(file("b", "2", 1)).add(file("c", "3", 1)).add(file("d", "4", 1));
        assertNotNull(PunishmentAttachmentHelper.error(four));
    }

    @Test
    public void errorRefusesFileOverTenMegabytes() {
        String message = PunishmentAttachmentHelper.error(new JsonArray().add(file("a", "gros.pdf", PunishmentAttachmentHelper.MAX_SIZE + 1)));
        assertNotNull(message);
        assertTrue(message.contains("gros.pdf"));
    }

    @Test
    public void errorRefusesMalformedFiles() {
        assertNotNull(PunishmentAttachmentHelper.error(new JsonArray().add(new JsonObject().put("id", "a"))));
        assertNotNull(PunishmentAttachmentHelper.error(new JsonArray().add(new JsonObject().put("name", "x.pdf"))));
        assertNotNull(PunishmentAttachmentHelper.error(new JsonArray().add(new JsonObject().put("id", " ").put("name", "x.pdf"))));
    }

    @Test
    public void idsAndFind() {
        JsonObject p = punishment("e1", "s1", file("a", "1.pdf", 1), file("b", "2.pdf", 1));
        assertEquals(new java.util.LinkedHashSet<>(Arrays.asList("a", "b")), PunishmentAttachmentHelper.ids(p.getJsonObject("fields")));
        assertTrue(PunishmentAttachmentHelper.ids(new JsonObject()).isEmpty());
        assertTrue(PunishmentAttachmentHelper.ids(null).isEmpty());
        assertEquals("2.pdf", PunishmentAttachmentHelper.find(p, "b").getString("name"));
        assertNull(PunishmentAttachmentHelper.find(p, "zzz"));
    }

    @Test
    public void studentCanReadHisOwnFile() {
        JsonObject p = punishment("e1", "s1", file("a", "1.pdf", 1));
        assertTrue(PunishmentAttachmentHelper.canRead(user("e1", "s1"), p, "a", true, false, false));
    }

    @Test
    public void parentCanReadFileOfHisChildOnly() {
        UserInfos parent = user("p1", "s1", "e1");
        assertTrue(PunishmentAttachmentHelper.canRead(parent, punishment("e1", "s1", file("a", "1.pdf", 1)), "a", true, false, false));
        // Punition d'un autre élève : refusé, même avec le droit « famille ».
        assertFalse(PunishmentAttachmentHelper.canRead(parent, punishment("e2", "s1", file("a", "1.pdf", 1)), "a", true, false, false));
    }

    @Test
    public void otherStudentIsRefused() {
        assertFalse(PunishmentAttachmentHelper.canRead(user("e2", "s1"), punishment("e1", "s1", file("a", "1.pdf", 1)), "a", true, false, false));
    }

    @Test
    public void punishedStudentWithoutWorkflowRightIsAllowed() {
        assertTrue(PunishmentAttachmentHelper.canRead(user("e1", "s1"), punishment("e1", "s1", file("a", "1.pdf", 1)), "a", false, false, false));
    }

    @Test
    public void otherStudentWithoutWorkflowRightIsRefused() {
        assertFalse(PunishmentAttachmentHelper.canRead(user("e2", "s1"), punishment("e1", "s1", file("a", "1.pdf", 1)), "a", false, false, false));
    }

    @Test
    public void parentWithoutWorkflowRightIsRefused() {
        assertFalse(PunishmentAttachmentHelper.canRead(user("p1", "s1", "e1"), punishment("e1", "s1", file("a", "1.pdf", 1)), "a", false, false, false));
    }

    @Test
    public void punishedStudentCannotReadFileOfAnotherPunitionWithoutRight() {
        assertFalse(PunishmentAttachmentHelper.canRead(user("e1", "s1"), punishment("e1", "s1", file("a", "1.pdf", 1)), "b", false, false, false));
    }

    @Test
    public void staffOfTheStructureCanReadButNotOtherStructure() {
        JsonObject p = punishment("e1", "s1", file("a", "1.pdf", 1));
        assertTrue(PunishmentAttachmentHelper.canRead(user("t1", "s1"), p, "a", false, true, false));
        assertFalse(PunishmentAttachmentHelper.canRead(user("t2", "s2"), p, "a", false, true, false));
    }

    @Test
    public void userWithoutAnyRightIsRefused() {
        assertFalse(PunishmentAttachmentHelper.canRead(user("x", "s1"), punishment("e1", "s1", file("a", "1.pdf", 1)), "a", false, false, false));
    }

    @Test
    public void fileOfAnotherPunishmentIsRefusedEvenForTheRightStudent() {
        // Le fichier "b" n'est pas dans cette punition : refusé.
        assertFalse(PunishmentAttachmentHelper.canRead(user("e1", "s1"), punishment("e1", "s1", file("a", "1.pdf", 1)), "b", true, true, true));
    }

    @Test
    public void projectionReturnsAttachments() throws Exception {
        PunishmentHelper helper = new PunishmentHelper(io.vertx.core.Vertx.vertx().eventBus());
        JsonObject project = Whitebox.invokeMethod(helper, "addProject");
        assertTrue(project.containsKey("fields.attachments"));
    }

    private static JsonObject deposit(String id, String userId, long size) {
        return new JsonObject().put("_id", id).put("user_id", userId).put("name", id + ".pdf")
                .put("content_type", "application/pdf").put("size", size);
    }

    private static java.util.Map<String, JsonObject> deposits(JsonObject... all) {
        java.util.Map<String, JsonObject> map = new java.util.HashMap<>();
        for (JsonObject d : all) map.put(d.getString("_id"), d);
        return map;
    }

    @Test
    public void unknownFileIdIsRefused() {
        JsonArray declared = new JsonArray().add(file("autre-module", "x.pdf", 10));
        assertNotNull(PunishmentAttachmentHelper.depositsError(declared, deposits(), Collections.emptySet(), "u1"));
    }

    @Test
    public void fileDepositedByTheUserIsAccepted() {
        JsonArray declared = new JsonArray().add(file("a", "a.pdf", 10));
        assertNull(PunishmentAttachmentHelper.depositsError(declared, deposits(deposit("a", "u1", 10)), Collections.emptySet(), "u1"));
    }

    @Test
    public void newFileDepositedBySomeoneElseIsRefused() {
        JsonArray declared = new JsonArray().add(file("a", "a.pdf", 10));
        assertNotNull(PunishmentAttachmentHelper.depositsError(declared, deposits(deposit("a", "u2", 10)), Collections.emptySet(), "u1"));
    }

    @Test
    public void alreadyAttachedFileStaysAcceptedForAnotherEditor() {
        JsonArray declared = new JsonArray().add(file("a", "a.pdf", 10));
        assertNull(PunishmentAttachmentHelper.depositsError(declared, deposits(deposit("a", "u2", 10)),
                Collections.singleton("a"), "u1"));
    }

    @Test
    public void realStoredSizeAboveTheLimitIsRefusedEvenIfDeclaredSmall() {
        JsonArray declared = new JsonArray().add(file("a", "a.pdf", 1));
        long tooBig = PunishmentAttachmentHelper.MAX_SIZE + 1;
        assertNotNull(PunishmentAttachmentHelper.depositsError(declared, deposits(deposit("a", "u1", tooBig)), Collections.emptySet(), "u1"));
    }

    @Test
    public void declaredSizeIsReplacedByTheRecordedOne() {
        JsonArray declared = new JsonArray().add(file("a", "pirate.pdf", 1));
        JsonArray real = PunishmentAttachmentHelper.fromDeposits(declared, deposits(deposit("a", "u1", 9000)));
        assertEquals(9000L, real.getJsonObject(0).getLong("size").longValue());
        assertEquals("a.pdf", real.getJsonObject(0).getString("name"));
        assertEquals("a", real.getJsonObject(0).getString("id"));
    }
}
