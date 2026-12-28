package fr.openent.statistics_presences.bean.global;

import fr.openent.statistics_presences.bean.User;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;

@RunWith(VertxUnitRunner.class)
public class SectorGroupingTest {

    private static User student(String id, String sector, Integer absences, Integer lateness) {
        User user = new User(id, "Nom " + id, "3A", sector);
        if (absences != null || lateness != null) {
            GlobalValue value = new GlobalValue();
            if (absences != null) value.setValue("ABSENCE_TOTAL", new JsonObject().put("count", absences));
            if (absences != null) value.setValue("NO_REASON", new JsonObject().put("count", absences));
            if (lateness != null) value.setValue("LATENESS", new JsonObject().put("count", lateness));
            user.setValue(value);
        }
        return user;
    }

    private static JsonObject row(List<JsonObject> rows, String sector) {
        return rows.stream().filter(r -> sector == null ? r.getString("sector") == null : sector.equals(r.getString("sector")))
                .findFirst().orElse(null);
    }

    @Test
    public void testUneLigneParFiliereTrieeEtNonRenseigneeEnDernier(TestContext ctx) {
        List<User> users = Arrays.asList(
                student("1", "STMG", 4, null), student("2", "STMG", 0, null),
                student("3", "Générale", 2, 1), student("4", null, 6, null), student("5", "  ", null, null));

        List<JsonObject> rows = SectorGrouping.group(users, 40.0);

        ctx.assertEquals(3, rows.size());
        ctx.assertEquals("Générale", rows.get(0).getString("sector"));
        ctx.assertEquals("STMG", rows.get(1).getString("sector"));
        ctx.assertNull(rows.get(2).getString("sector"));
        ctx.assertEquals(2, row(rows, null).getInteger("students"));
    }

    @Test
    public void testTauxParFiliere(TestContext ctx) {
        // STMG : 2 élèves, 4 absences sur 40 demi-journées => (4 / 40) * 100 / 2 = 5 %
        List<User> users = Arrays.asList(student("1", "STMG", 4, null), student("2", "STMG", null, null));

        JsonObject stmg = row(SectorGrouping.group(users, 40.0), "STMG");

        ctx.assertEquals(2, stmg.getInteger("students"));
        JsonObject total = stmg.getJsonObject("statistics").getJsonObject("ABSENCE_TOTAL");
        ctx.assertEquals(4L, total.getLong("count"));
        ctx.assertEquals(5.0, total.getDouble("rate"));
    }

    @Test
    public void testSommePondereeDesFilieresRetrouveLeTauxGlobal(TestContext ctx) {
        List<User> users = Arrays.asList(
                student("1", "STMG", 4, null), student("2", "STMG", 1, null), student("3", "STMG", 0, null),
                student("4", "Générale", 7, null), student("5", null, 3, null), student("6", null, null, null));
        double halfDays = 60.0;

        List<JsonObject> rows = SectorGrouping.group(users, halfDays);

        double weighted = 0;
        int students = 0;
        for (JsonObject r : rows) {
            weighted += r.getJsonObject("statistics").getJsonObject("ABSENCE_TOTAL").getDouble("rate") * r.getInteger("students");
            students += r.getInteger("students");
        }
        double globalRate = ((15.0 / halfDays) * 100) / 6;
        ctx.assertEquals(6, students);
        ctx.assertTrue(Math.abs(weighted / students - globalRate) < 0.05);
    }

    @Test
    public void testRetardSansTauxEtSansDemiJournees(TestContext ctx) {
        List<User> users = Arrays.asList(student("1", "STMG", 2, 3));

        JsonObject stat = row(SectorGrouping.group(users, 0.0), "STMG").getJsonObject("statistics");

        ctx.assertEquals(3L, stat.getJsonObject("LATENESS").getLong("count"));
        ctx.assertFalse(stat.getJsonObject("LATENESS").containsKey("rate"));
        ctx.assertEquals(0.0, stat.getJsonObject("ABSENCE_TOTAL").getDouble("rate"));
    }

    @Test
    public void testAucunEleve(TestContext ctx) {
        ctx.assertTrue(SectorGrouping.group(Arrays.asList(), 10.0).isEmpty());
    }
}
