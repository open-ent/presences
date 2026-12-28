package fr.openent.incidents.model;

import fr.openent.incidents.model.punishmentCategory.DutyCategory;
import fr.openent.incidents.model.punishmentCategory.PunishmentCategory;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class DutyCategoryTest {

    private static JsonObject file(String id) {
        return new JsonObject().put("id", id).put("name", id + ".pdf").put("content_type", "application/pdf").put("size", 1234);
    }

    private DutyCategory fromBody(JsonObject fields) {
        DutyCategory category = new DutyCategory();
        PunishmentCategory.formatFromBody(category, fields);
        return category;
    }

    @Test
    public void attachmentsAreReadAndWrittenBack() {
        DutyCategory category = fromBody(new JsonObject().put("instruction", "Exercices 1 à 5")
                .put("attachments", new JsonArray().add(file("a")).add(file("b"))));
        JsonObject json = category.toJsonObject();
        assertEquals(2, json.getJsonArray("attachments").size());
        assertEquals("a.pdf", json.getJsonArray("attachments").getJsonObject(0).getString("name"));
        assertEquals("Exercices 1 à 5", json.getString("instruction"));
        assertNull(category.attachmentsError());
    }

    @Test
    public void attachmentsFromPlainJavaListsAreRead() {
        // Corps lu depuis la requête : tableaux et objets JSON.
        JsonObject body = new JsonObject(new JsonObject().put("attachments", new JsonArray().add(file("a"))).encode());
        assertEquals(1, fromBody(body).toJsonObject().getJsonArray("attachments").size());
    }

    @Test
    public void dutyWithoutAttachmentKeepsItsFieldsUnchanged() {
        JsonObject json = fromBody(new JsonObject().put("instruction", "x")).toJsonObject();
        assertFalse(json.containsKey("attachments"));
        assertFalse(fromBody(new JsonObject().put("attachments", new JsonArray())).toJsonObject().containsKey("attachments"));
    }

    @Test
    public void unknownPropertiesOfAFileAreDropped() {
        JsonObject json = fromBody(new JsonObject().put("attachments", new JsonArray().add(file("a").put("pirate", true)))).toJsonObject();
        assertFalse(json.getJsonArray("attachments").getJsonObject(0).containsKey("pirate"));
    }

    @Test
    public void fourFilesAreRefused() {
        DutyCategory category = fromBody(new JsonObject().put("attachments",
                new JsonArray().add(file("a")).add(file("b")).add(file("c")).add(file("d"))));
        assertNotNull(category.attachmentsError());
    }

    @Test
    public void otherCategoriesIgnoreAttachments() {
        for (String label : new String[]{PunishmentCategory.EXCLUDE, PunishmentCategory.DETENTION, PunishmentCategory.BLAME}) {
            PunishmentCategory other = PunishmentCategory.initCategoryFromLabel(label,
                    new JsonObject().put("attachments", new JsonArray().add(file("a"))));
            assertFalse(label, other.toJsonObject().containsKey("attachments"));
        }
    }
}
