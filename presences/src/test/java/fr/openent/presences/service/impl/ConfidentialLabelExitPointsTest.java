package fr.openent.presences.service.impl;

import fr.openent.presences.common.helper.ConfidentialLabelPolicy;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Libellé d'un motif confidentiel : chaque point de sortie du libellé le masque sauf pour qui a le droit de gestion
 * des motifs. Ex. : motif « Rendez-vous infirmière » confidentiel → « Motif confidentiel » pour un enseignant.
 * Les réponses SQL sont simulées, les requêtes réellement émises sont inspectées.
 */
public class ConfidentialLabelExitPointsTest {

    private static final String REEL = "Rendez-vous infirmière";
    private static final String MASQUE = ConfidentialLabelPolicy.MASKED_LABEL_KEY;
    private SqlCapture sql;

    @After
    public void tearDown() {
        if (sql != null) sql.close();
    }

    private static JsonObject lignes(JsonArray champs, JsonArray... valeurs) {
        JsonArray results = new JsonArray();
        for (JsonArray v : valeurs) results.add(v);
        return new JsonObject().put("status", "ok").put("rows", valeurs.length).put("fields", champs).put("results", results);
    }

    /** Deux motifs : un confidentiel, un ordinaire. */
    private JsonObject deuxMotifs(JsonObject s) {
        return lignes(new JsonArray().add("id").add("label").add("confidential"),
                new JsonArray().add(1).add(REEL).add(true), new JsonArray().add(2).add("Maladie").add(false));
    }

    // Point de sortie : GET /reasons, bus get-reasons, exports (motifs de la structure), mandat incidents
    @Test
    public void motifs_masquesSansDroitDeGestion() throws Exception {
        sql = new SqlCapture(this::deuxMotifs);
        JsonArray res = new DefaultReasonService().fetchReason("s1", 1, ConfidentialLabelPolicy.hidden())
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertEquals(MASQUE, res.getJsonObject(0).getString("label"));
        Assert.assertEquals("Maladie", res.getJsonObject(1).getString("label"));
    }

    @Test
    public void motifs_libelleReelAvecDroitDeGestion() throws Exception {
        sql = new SqlCapture(this::deuxMotifs);
        JsonArray res = new DefaultReasonService().fetchReason("s1", 1, ConfidentialLabelPolicy.visible())
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertEquals(REEL, res.getJsonObject(0).getString("label"));
    }

    @Test
    public void motifs_libelleTraduitPourLeNavigateur() throws Exception {
        sql = new SqlCapture(this::deuxMotifs);
        JsonArray res = new DefaultReasonService().fetchReason("s1", 1, ConfidentialLabelPolicy.hidden("Motif confidentiel"))
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertEquals("Motif confidentiel", res.getJsonObject(0).getString("label"));
    }

    @Test
    public void motifsAbsence_exportsMasquesParDefaut() throws Exception {
        sql = new SqlCapture(this::deuxMotifs);
        JsonArray res = new DefaultReasonService().fetchAbsenceReason("s1")
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertEquals(MASQUE, res.getJsonObject(0).getString("label"));
    }

    // Archivage d'administration (sans utilisateur) : libellé réel conservé, appel explicite avec la politique « visible »
    @Test
    public void motifsAbsence_archiveGardeLeVraiLibelle() throws Exception {
        sql = new SqlCapture(this::deuxMotifs);
        JsonArray res = new DefaultReasonService().fetchAbsenceReason("s1", ConfidentialLabelPolicy.visible())
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertEquals(REEL, res.getJsonObject(0).getString("label"));
    }

    // Point de sortie : motif joint aux événements (liste des événements, exports CSV/PDF)
    @Test
    public void motifsDesEvenements_libelleSerialiseMasque() throws Exception {
        sql = new SqlCapture(s -> lignes(new JsonArray().add("id").add("reason"),
                new JsonArray().add(1).add(new JsonObject().put("id", 1).put("label", REEL).put("confidential", true).encode())));
        CompletableFuture<JsonArray> f = new CompletableFuture<>();
        new DefaultReasonService().getReasons(Collections.singletonList(1), ConfidentialLabelPolicy.hidden(), r -> {
            if (r.isRight()) f.complete(r.right().getValue()); else f.completeExceptionally(new RuntimeException(r.left().getValue()));
        });
        JsonObject reason = new JsonObject(f.get(5, TimeUnit.SECONDS).getJsonObject(0).getString("reason"));
        Assert.assertEquals(MASQUE, reason.getString("label"));
        Assert.assertTrue(f.get().encode().indexOf(REEL) < 0);
    }

    @Test
    public void motifsDesEvenements_libelleReelAvecDroit() throws Exception {
        sql = new SqlCapture(s -> lignes(new JsonArray().add("id").add("reason"),
                new JsonArray().add(1).add(new JsonObject().put("id", 1).put("label", REEL).put("confidential", true).encode())));
        CompletableFuture<JsonArray> f = new CompletableFuture<>();
        new DefaultReasonService().getReasons(Collections.singletonList(1), ConfidentialLabelPolicy.visible(), r -> f.complete(r.right().getValue()));
        Assert.assertTrue(f.get(5, TimeUnit.SECONDS).encode().contains("Rendez-vous"));
    }

    // Point de sortie : registre d'appel (liste des événements de la période, jointure du motif dans la requête)
    @Test
    public void registre_requeteLitLeDrapeauEtMasqueLeLibelle() throws Exception {
        sql = new SqlCapture(s -> s.getString("statement", "").contains("reason.label")
                ? lignes(new JsonArray().add("id").add("student_id").add("reason").add("reason_confidential"),
                new JsonArray().add(9).add("e1").add(REEL).add(true), new JsonArray().add(10).add("e1").add("Maladie").add(false)) : null);
        DefaultEventService service = new DefaultEventService(sql.vertx.eventBus());
        CompletableFuture<JsonArray> f = new CompletableFuture<>();
        service.get("2026-09-01", "2026-12-31", Collections.singletonList(1), Collections.singletonList("e1"),
                ConfidentialLabelPolicy.hidden(), r -> f.complete(r.right().getValue()));
        JsonArray rows = f.get(5, TimeUnit.SECONDS);
        Assert.assertTrue(sql.derniereContenant("reason.label").getString("statement").contains("reason.confidential AS reason_confidential"));
        Assert.assertEquals(MASQUE, rows.getJsonObject(0).getString("reason"));
        Assert.assertEquals("Maladie", rows.getJsonObject(1).getString("reason"));
        Assert.assertFalse(rows.getJsonObject(0).containsKey("reason_confidential"));
    }

    @Test
    public void registre_libelleReelAvecDroit() throws Exception {
        sql = new SqlCapture(s -> s.getString("statement", "").contains("reason.label")
                ? lignes(new JsonArray().add("id").add("reason").add("reason_confidential"),
                new JsonArray().add(9).add(REEL).add(true)) : null);
        DefaultEventService service = new DefaultEventService(sql.vertx.eventBus());
        CompletableFuture<JsonArray> f = new CompletableFuture<>();
        service.get("2026-09-01", "2026-12-31", Arrays.asList(1), Collections.singletonList("e1"),
                ConfidentialLabelPolicy.visible(), r -> f.complete(r.right().getValue()));
        Assert.assertEquals(REEL, f.get(5, TimeUnit.SECONDS).getJsonObject(0).getString("reason"));
    }

    // Point de sortie : liste des absences collectives (motif imbriqué « to_json(r) »)
    @Test
    public void absencesCollectives_motifImbriqueMasque() {
        JsonObject collective = new JsonObject().put("id", 3)
                .put("reason", new JsonObject().put("id", 1).put("label", REEL).put("confidential", true));
        ConfidentialLabelPolicy.hidden().applyToField(collective, "reason");
        Assert.assertEquals(MASQUE, collective.getJsonObject("reason").getString("label"));
        JsonObject sansMotif = new JsonObject().put("id", 4).putNull("reason");
        ConfidentialLabelPolicy.hidden().applyToField(sansMotif, "reason");
        Assert.assertNull(sansMotif.getValue("reason"));
    }
}
