package fr.openent.presences.service.impl;

import fr.openent.presences.enums.ReasonType;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Motif confidentiel : enregistrement, relecture et filtrage côté famille. */
public class ConfidentialReasonServiceTest {

    private SqlCapture sql;

    @After
    public void tearDown() {
        if (sql != null) sql.close();
    }

    private static JsonObject body(Boolean confidential) {
        JsonObject b = new JsonObject().put("structureId", "s1").put("label", "Rendez-vous infirmière")
                .put("proving", false).put("absenceCompliance", false);
        if (confidential != null) b.put("confidential", confidential);
        return b;
    }

    @Test
    public void autorisation_seulementPourUnMotifDAbsence() {
        Assert.assertTrue(DefaultReasonService.isConfidentialAllowed(body(true), ReasonType.ABSENCE));
        Assert.assertFalse(DefaultReasonService.isConfidentialAllowed(body(false), ReasonType.ABSENCE));
        Assert.assertFalse(DefaultReasonService.isConfidentialAllowed(body(null), ReasonType.ABSENCE));
        // Un motif de retard ne peut pas être confidentiel, même si le corps le demande
        Assert.assertFalse(DefaultReasonService.isConfidentialAllowed(body(true), ReasonType.LATENESS));
    }

    @Test
    public void creation_enregistreLeDrapeau() throws Exception {
        sql = new SqlCapture(s -> s.getString("statement", "").startsWith("INSERT INTO presences.reason ")
                ? SqlCapture.uneLigne(new JsonArray().add("id"), new JsonArray().add(42)) : null);
        new DefaultReasonService().create(body(true)).toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        JsonObject insert = sql.derniereContenant("INSERT INTO presences.reason ");
        Assert.assertNotNull(insert);
        Assert.assertTrue(insert.getString("statement").contains("confidential"));
        JsonArray values = insert.getJsonArray("values");
        // structure, libellé, justificatif, conformité, type de motif, confidentiel
        Assert.assertEquals(6, values.size());
        Assert.assertEquals(Boolean.TRUE, values.getBoolean(5));
    }

    @Test
    public void creation_motifDeRetardJamaisConfidentiel() throws Exception {
        sql = new SqlCapture(s -> s.getString("statement", "").startsWith("INSERT INTO presences.reason ")
                ? SqlCapture.uneLigne(new JsonArray().add("id"), new JsonArray().add(43)) : null);
        JsonObject retard = body(true).put("reasonTypeId", ReasonType.LATENESS.getValue());
        new DefaultReasonService().create(retard).toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        JsonArray values = sql.derniereContenant("INSERT INTO presences.reason ").getJsonArray("values");
        Assert.assertEquals(Boolean.FALSE, values.getBoolean(5));
    }

    @Test
    public void modification_garde_la_valeur_quand_le_champ_est_absent_et_refuse_pour_un_retard() throws Exception {
        sql = new SqlCapture(s -> s.getString("statement", "").startsWith("UPDATE presences.reason ")
                ? SqlCapture.uneLigne(new JsonArray().add("id"), new JsonArray().add(7)) : null);
        JsonObject update = body(null).put("id", 7).put("hidden", false);
        new DefaultReasonService().put(update).toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        JsonObject statement = sql.derniereContenant("UPDATE presences.reason ");
        String query = statement.getString("statement");
        Assert.assertTrue(query.contains("COALESCE(?, confidential)"));
        Assert.assertTrue(query.contains("ELSE false END"));
        // « confidential » absent du corps : paramètre nul, la valeur enregistrée est conservée
        Assert.assertTrue(statement.getJsonArray("values").getValue(4) == null);
        Assert.assertEquals(7, statement.getJsonArray("values").getInteger(5).intValue());
    }

    @Test
    public void modification_transmetLeDrapeau() throws Exception {
        sql = new SqlCapture(s -> s.getString("statement", "").startsWith("UPDATE presences.reason ")
                ? SqlCapture.uneLigne(new JsonArray().add("id"), new JsonArray().add(7)) : null);
        JsonObject update = body(true).put("id", 7).put("hidden", false);
        new DefaultReasonService().put(update).toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertEquals(Boolean.TRUE, sql.derniereContenant("UPDATE presences.reason ").getJsonArray("values").getBoolean(4));
    }

    @Test
    public void famille_neConnaitPasLesMotifsConfidentiels() {
        JsonArray reasons = new JsonArray()
                .add(new JsonObject().put("id", 1).put("label", "Maladie").put("confidential", false))
                .add(new JsonObject().put("id", 2).put("label", "Rendez-vous infirmière").put("confidential", true))
                .add(new JsonObject().put("id", 3).put("label", "Ancien motif"));
        Map<Integer, JsonObject> visible = DefaultEventStudentService.reasonsVisibleToFamily(reasons);
        Assert.assertEquals(2, visible.size());
        Assert.assertTrue(visible.containsKey(1));
        Assert.assertFalse("le motif confidentiel ne doit pas être demandé à la base", visible.containsKey(2));
        Assert.assertTrue(visible.containsKey(3));
    }
}
