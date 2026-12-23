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

    private ExcludeCategory exclusion(String start, String end, Integer days) {
        JsonObject f = new JsonObject().put("start_at", start + " 00:00:00").put("end_at", end + " 23:59:59");
        if (days != null) f.put("suspended", true).put("suspended_days", days);
        return fromBody(f);
    }

    @Test
    public void periodIsCountedInInclusiveCalendarDays() {
        Assert.assertEquals(5, exclusion("2026-11-02", "2026-11-06", null).periodDays());
        Assert.assertEquals(1, exclusion("2026-11-02", "2026-11-02", null).periodDays());
        Assert.assertEquals(7, exclusion("2026-11-02", "2026-11-08", null).periodDays());
        Assert.assertEquals(0, exclusion("2026-11-06", "2026-11-02", null).periodDays());
        Assert.assertEquals(0, fromBody(new JsonObject()).periodDays());
    }

    @Test
    public void suspensionCannotExceedThePeriod() {
        Assert.assertNull(exclusion("2026-11-02", "2026-11-06", 1).suspensionError("Exclusion temporaire"));
        Assert.assertNull(exclusion("2026-11-02", "2026-11-06", 5).suspensionError("Exclusion temporaire"));
        Assert.assertEquals("Le sursis (8 jours) ne peut pas dépasser la durée de l'exclusion (5 jours).",
                exclusion("2026-11-02", "2026-11-06", 8).suspensionError("Exclusion temporaire"));
        Assert.assertNotNull(exclusion("2026-11-02", "2026-11-06", 6).suspensionError("Exclusion temporaire"));
    }

    @Test
    public void oneDayExclusionAcceptsOnlyOneDayOfSuspension() {
        Assert.assertNull(exclusion("2026-11-02", "2026-11-02", 1).suspensionError("Exclusion temporaire"));
        Assert.assertEquals("Le sursis (2 jours) ne peut pas dépasser la durée de l'exclusion (1 jour).",
                exclusion("2026-11-02", "2026-11-02", 2).suspensionError("Exclusion temporaire"));
    }

    @Test
    public void definitiveExclusionRefusesAnySuspension() {
        Assert.assertEquals("Une exclusion définitive ne peut pas être assortie d'un sursis.",
                exclusion("2026-11-02", "2026-11-06", 3).suspensionError("Exclusion définitive"));
        Assert.assertNotNull(exclusion("2026-11-02", "2026-11-06", 3).suspensionError("EXCLUSION DEFINITIVE"));
        Assert.assertNull(exclusion("2026-11-02", "2026-11-06", null).suspensionError("Exclusion définitive"));
        Assert.assertTrue(ExcludeCategory.isDefinitiveTypeLabel("Exclusion définitive"));
        Assert.assertFalse(ExcludeCategory.isDefinitiveTypeLabel("Exclusion temporaire"));
        Assert.assertFalse(ExcludeCategory.isDefinitiveTypeLabel("Mesure de responsabilisation"));
        Assert.assertFalse(ExcludeCategory.isDefinitiveTypeLabel(null));
    }
}
