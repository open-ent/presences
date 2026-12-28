package fr.openent.presences.helper;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

public class RegisterSheetHelperTest {

    private JsonObject student(String name, JsonArray events, boolean exempted, boolean attendance) {
        return new JsonObject().put("name", name).put("group_name", "6A").put("events", events)
                .put("exempted", exempted)
                .put("exemptions", new JsonArray().add(new JsonObject().put("attendance", attendance)));
    }

    private JsonObject register(int state, JsonArray students) {
        return new JsonObject().put("state_id", state)
                .put("start_date", "2026-10-22 08:00:00").put("end_date", "2026-10-22T09:00:00.000")
                .put("groups", new JsonArray().add(new JsonObject().put("name", "6A")))
                .put("teachers", new JsonArray().add(new JsonObject().put("displayName", "DUPONT Anne")))
                .put("students", students);
    }

    @Test
    public void enTeteEtOrdreAlphabetique() {
        JsonArray students = new JsonArray()
                .add(student("ZEBRE Zoé", new JsonArray(), false, false))
                .add(student("ÉMILE Paul", new JsonArray(), false, false))
                .add(student("ABEL Léa", new JsonArray(), false, false));
        JsonObject data = RegisterSheetHelper.buildData(register(1, students), "Maths & Co");
        Assert.assertEquals("22/10/2026", data.getString("date"));
        Assert.assertEquals("08:00 - 09:00", data.getString("schedule"));
        Assert.assertEquals("6A", data.getString("groups"));
        Assert.assertEquals("DUPONT Anne", data.getString("teachers"));
        Assert.assertEquals("Maths &amp; Co", data.getString("subject"));
        Assert.assertEquals(3, (int) data.getInteger("studentCount"));
        JsonArray rows = data.getJsonArray("students");
        Assert.assertEquals("ABEL Léa", rows.getJsonObject(0).getString("name"));
        Assert.assertEquals("ÉMILE Paul", rows.getJsonObject(1).getString("name"));
        Assert.assertEquals("ZEBRE Zoé", rows.getJsonObject(2).getString("name"));
    }

    @Test
    public void feuilleVierge_puisAppelSaisi() {
        JsonArray absent = new JsonArray().add(new JsonObject().put("type_id", 1));
        JsonArray late = new JsonArray().add(new JsonObject().put("type_id", 2));
        JsonArray students = new JsonArray()
                .add(student("A", absent, false, false))
                .add(student("B", late, false, false))
                .add(student("C", new JsonArray(), false, false));

        JsonArray blank = RegisterSheetHelper.buildData(register(1, students), null).getJsonArray("students");
        Assert.assertEquals("", blank.getJsonObject(2).getString("present"));

        JsonArray filled = RegisterSheetHelper.buildData(register(3, students), null).getJsonArray("students");
        Assert.assertEquals("X", filled.getJsonObject(0).getString("absent"));
        Assert.assertEquals("", filled.getJsonObject(0).getString("present"));
        Assert.assertEquals("X", filled.getJsonObject(1).getString("late"));
        Assert.assertEquals("X", filled.getJsonObject(1).getString("present"));
        Assert.assertEquals("X", filled.getJsonObject(2).getString("present"));
    }

    @Test
    public void dispensesSignales() {
        JsonArray students = new JsonArray()
                .add(student("A", new JsonArray(), true, false))
                .add(student("B", new JsonArray(), true, true));
        JsonArray rows = RegisterSheetHelper.buildData(register(3, students), "").getJsonArray("students");
        Assert.assertTrue(rows.getJsonObject(0).getBoolean("exempted"));
        Assert.assertEquals("", rows.getJsonObject(0).getString("present"));
        Assert.assertFalse(rows.getJsonObject(1).getBoolean("exempted"));
    }

    @Test
    public void nomsEchappes() {
        JsonArray students = new JsonArray().add(student("<b>X</b>", new JsonArray(), false, false));
        JsonObject data = RegisterSheetHelper.buildData(register(1, students), null);
        Assert.assertEquals("&lt;b&gt;X&lt;/b&gt;", data.getJsonArray("students").getJsonObject(0).getString("name"));
    }

    @Test
    public void nomDeClasseDepuisLesElevesQuandLesGroupesN_ontPasDeNom() {
        JsonObject register = register(1, new JsonArray().add(student("ABEL Léa", new JsonArray(), false, false)));
        register.put("groups", new JsonArray().add(new JsonObject().put("id", "x").put("type", "CLASS")));
        Assert.assertEquals("6A", RegisterSheetHelper.buildData(register, "Maths").getString("groups"));
    }
}
