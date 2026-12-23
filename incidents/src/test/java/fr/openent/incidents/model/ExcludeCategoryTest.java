package fr.openent.incidents.model;

import fr.openent.incidents.model.punishmentCategory.ExcludeCategory;
import fr.openent.incidents.model.punishmentCategory.PunishmentCategory;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

public class ExcludeCategoryTest {

    private ExcludeCategory fromBody(JsonObject fields) {
        ExcludeCategory category = new ExcludeCategory();
        PunishmentCategory.formatFromBody(category, fields);
        return category;
    }

    @Test
    public void suspensionFieldsAreReadFromBodyAndWrittenBack() {
        ExcludeCategory category = fromBody(new JsonObject()
                .put("start_at", "2026/11/02 00:00:00").put("end_at", "2026/11/06 23:59:59")
                .put("mandatory_presence", false).put("suspended", true).put("suspended_days", 3));
        Assert.assertTrue(category.getSuspended());
        Assert.assertEquals(Integer.valueOf(3), category.getSuspendedDays());
        JsonObject json = category.toJsonObject();
        Assert.assertEquals(Boolean.TRUE, json.getBoolean("suspended"));
        Assert.assertEquals(Integer.valueOf(3), json.getInteger("suspended_days"));
        Assert.assertEquals("2026-11-02 00:00:00", json.getString("start_at"));
    }

    @Test
    public void exclusionWithoutSuspensionKeepsItsFieldsUnchanged() {
        ExcludeCategory category = fromBody(new JsonObject()
                .put("start_at", "2026-11-02 00:00:00").put("end_at", "2026-11-06 23:59:59").put("mandatory_presence", true));
        JsonObject json = category.toJsonObject();
        Assert.assertFalse(json.containsKey("suspended"));
        Assert.assertFalse(json.containsKey("suspended_days"));
        Assert.assertTrue(category.isSuspensionValid());
    }

    @Test
    public void suspensionValidation() {
        Assert.assertTrue(fromBody(new JsonObject().put("suspended", true).put("suspended_days", 3)).isSuspensionValid());
        Assert.assertTrue(fromBody(new JsonObject().put("suspended", true).put("suspended_days", 1)).isSuspensionValid());
        Assert.assertFalse(fromBody(new JsonObject().put("suspended", true)).isSuspensionValid());
        Assert.assertFalse(fromBody(new JsonObject().put("suspended", true).put("suspended_days", 0)).isSuspensionValid());
        Assert.assertFalse(fromBody(new JsonObject().put("suspended", false).put("suspended_days", 5)).isSuspensionValid());
        Assert.assertTrue(fromBody(new JsonObject().put("suspended", false)).isSuspensionValid());
    }

    @Test
    public void otherCategoriesIgnoreSuspensionFields() {
        PunishmentCategory duty = PunishmentCategory.initCategoryFromLabel(PunishmentCategory.DUTY,
                new JsonObject().put("suspended", true).put("suspended_days", 3));
        Assert.assertFalse(duty.toJsonObject().containsKey("suspended"));
    }
}
