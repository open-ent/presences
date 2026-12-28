package fr.openent.incidents.export;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

public class PunishmentsCSVExportTest {

    private JsonObject punishment(int categoryId, JsonObject fields) {
        return new JsonObject()
                .put("student", new JsonObject().put("name", "Dupont Léa").put("lastName", "Dupont").put("firstName", "Léa").put("className", "6A"))
                .put("type", new JsonObject().put("label", "Type").put("punishment_category_id", categoryId))
                .put("owner", new JsonObject().put("displayName", "Prof"))
                .put("fields", fields)
                .put("description", "d")
                .put("created_at", "2026-11-02 08:00:00")
                .put("processed", false);
    }

    private String[] cells(JsonObject punishment) {
        PunishmentsCSVExport export = new PunishmentsCSVExport(new JsonArray().add(punishment), "domain", "fr");
        export.generate();
        String csv = export.value.toString();
        String line = csv.substring(csv.lastIndexOf('\ufeff') + 1).split("\n")[0];
        return line.split(";", -1);
    }

    private static final JsonObject PERIOD = new JsonObject().put("start_at", "2026-11-02 00:00:00").put("end_at", "2026-11-06 23:59:59");

    @Test
    public void everyCategoryHasTheSameNumberOfColumns() {
        int exclusion = cells(punishment(4, PERIOD.copy())).length;
        Assert.assertEquals(exclusion, cells(punishment(1, new JsonObject().put("delay_at", "2026-11-02 00:00:00"))).length);
        Assert.assertEquals(exclusion, cells(punishment(2, PERIOD.copy())).length);
        Assert.assertEquals(exclusion, cells(punishment(3, new JsonObject())).length);
    }

    @Test
    public void suspensionColumnIsFilledOnlyForExclusions() {
        // Colonne 7 (index 7) : après nom, prénom, classe, type, début, fin, créneaux.
        String withSuspension = cells(punishment(4, PERIOD.copy().put("suspended", true).put("suspended_days", 3)))[7];
        String without = cells(punishment(4, PERIOD.copy()))[7];
        String detention = cells(punishment(2, PERIOD.copy()))[7];
        System.out.println("avec=[" + withSuspension + "] sans=[" + without + "] retenue=[" + detention + "]");
        Assert.assertTrue(withSuspension.contains("3"));
        Assert.assertNotEquals(withSuspension, without);
        Assert.assertTrue(detention.trim().isEmpty());
    }

    @Test
    public void acknowledgementColumnIsLastAndFilledOnlyWhenAcknowledged() {
        JsonObject none = punishment(3, new JsonObject());
        String[] noneCells = cells(none);
        // Dernière cellule réelle : avant elle, « Traité » ; la ligne se termine par un séparateur.
        String emptyAck = noneCells[noneCells.length - 2];
        Assert.assertTrue(emptyAck.trim().isEmpty());

        JsonObject byFamily = punishment(3, new JsonObject())
                .put("acknowledged_at", "2026-11-03 08:05:00").put("acknowledged_by_name", "Jeanne Martin")
                .put("acknowledged_on_behalf", false);
        String[] familyCells = cells(byFamily);
        Assert.assertEquals(noneCells.length, familyCells.length);
        Assert.assertEquals("03/11/2026 08:05 - Jeanne Martin", familyCells[familyCells.length - 2]);

        JsonObject byStaff = punishment(3, new JsonObject())
                .put("acknowledged_at", "2026-11-03 08:05:00").put("acknowledged_by_name", "Paul Durand")
                .put("acknowledged_on_behalf", true);
        String staffCell = cells(byStaff)[noneCells.length - 2];
        Assert.assertTrue(staffCell.startsWith("03/11/2026 08:05 - Paul Durand ("));
        Assert.assertTrue(staffCell.endsWith(")"));
    }
}
