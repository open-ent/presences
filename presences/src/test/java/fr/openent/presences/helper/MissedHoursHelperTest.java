package fr.openent.presences.helper;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/** Tableau « heures manquées / heures de la classe » : fusion par matière, totaux, tri, cas limites. */
public class MissedHoursHelperTest {

    private static JsonObject row(String subjectId, long minutes) {
        return new JsonObject().put("subject_id", subjectId).put("minutes", minutes);
    }

    @Test
    public void fusionneClasseEtAbsencesParMatiere() {
        Map<String, String> names = new HashMap<>();
        names.put("m1", "Mathématiques");
        names.put("f1", "Français");
        JsonObject result = MissedHoursHelper.build(
                new JsonArray().add(row("m1", 480)).add(row("f1", 300)),
                new JsonArray().add(row("m1", 90)), names);
        JsonArray subjects = result.getJsonArray("subjects");
        Assert.assertEquals(2, subjects.size());
        // Tri alphabétique : Français avant Mathématiques
        Assert.assertEquals("Français", subjects.getJsonObject(0).getString("name"));
        Assert.assertEquals(0L, subjects.getJsonObject(0).getLong("missed_minutes").longValue());
        Assert.assertEquals(480L, subjects.getJsonObject(1).getLong("class_minutes").longValue());
        Assert.assertEquals(90L, subjects.getJsonObject(1).getLong("missed_minutes").longValue());
        Assert.assertEquals(780L, result.getJsonObject("total").getLong("class_minutes").longValue());
        Assert.assertEquals(90L, result.getJsonObject("total").getLong("missed_minutes").longValue());
    }

    @Test
    public void absenceSansHeuresDeClasse_laClasseEstRelevee() {
        JsonObject result = MissedHoursHelper.build(new JsonArray(), new JsonArray().add(row("m1", 60)),
                java.util.Collections.singletonMap("m1", "Mathématiques"));
        JsonObject s = result.getJsonArray("subjects").getJsonObject(0);
        Assert.assertEquals(60L, s.getLong("class_minutes").longValue());
        Assert.assertEquals(60L, s.getLong("missed_minutes").longValue());
    }

    @Test
    public void coursSansMatiere_enDernierAvecIdentifiantNul() {
        JsonObject sansMatiere = new JsonObject().putNull("subject_id").put("minutes", 120L);
        JsonObject result = MissedHoursHelper.build(
                new JsonArray().add(sansMatiere).add(row("m1", 60)), new JsonArray(),
                java.util.Collections.singletonMap("m1", "Arts plastiques"));
        JsonArray subjects = result.getJsonArray("subjects");
        Assert.assertEquals("Arts plastiques", subjects.getJsonObject(0).getString("name"));
        Assert.assertNull(subjects.getJsonObject(1).getString("subject_id"));
        Assert.assertEquals(180L, result.getJsonObject("total").getLong("class_minutes").longValue());
    }

    @Test
    public void matiereSansLibelle_apresLesAutres() {
        JsonObject result = MissedHoursHelper.build(
                new JsonArray().add(row("inconnue", 60)).add(row("m1", 60)), new JsonArray(),
                java.util.Collections.singletonMap("m1", "Histoire"));
        Assert.assertEquals("Histoire", result.getJsonArray("subjects").getJsonObject(0).getString("name"));
        Assert.assertEquals("", result.getJsonArray("subjects").getJsonObject(1).getString("name"));
    }

    @Test
    public void aucuneDonnee_tableauVideEtTotauxNuls() {
        JsonObject result = MissedHoursHelper.build(null, null, new HashMap<>());
        Assert.assertEquals(0, result.getJsonArray("subjects").size());
        Assert.assertEquals(0L, result.getJsonObject("total").getLong("class_minutes").longValue());
    }
}
