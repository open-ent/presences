package fr.openent.presences.service.impl;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.Future;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static fr.openent.presences.helper.ConfidentialReasonHelper.EXCLUDE_CONFIDENTIAL_SQL;

/**
 * Une absence à motif confidentiel est écartée des événements d'un élève (suivi famille, bulletin, publipostage)
 * sauf demande explicite du personnel. Les requêtes réellement émises sont inspectées.
 */
public class ConfidentialEventQueryTest {

    private SqlCapture sql;

    @After
    public void tearDown() {
        if (sql != null) sql.close();
    }

    private DefaultEventService service() {
        sql = new SqlCapture(null);
        return new DefaultEventService(sql.vertx.eventBus());
    }

    private static boolean contientCondition(JsonObject statement) {
        return statement.getString("statement").contains(EXCLUDE_CONFIDENTIAL_SQL.trim());
    }

    @Test
    public void absencesParEleve_ecarteLesMotifsConfidentielsParDefaut() throws Exception {
        DefaultEventService service = service();
        service.getEventsByStudent(null, 1, Collections.singletonList("e1"), "s1", Collections.singletonList(5), null, null,
                "2026-09-01", "2026-12-31", false, false, "HOUR", null, null, false, null)
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        JsonObject query = sql.derniereContenant("FROM presences.event");
        Assert.assertNotNull(query);
        Assert.assertTrue("requête : " + query.getString("statement"), contientCondition(query));
    }

    @Test
    public void absencesParEleve_lePersonnelPeutLesDemander() throws Exception {
        DefaultEventService service = service();
        service.getEventsByStudent(true, 1, Collections.singletonList("e1"), "s1", Collections.singletonList(5), null, null,
                "2026-09-01", "2026-12-31", false, false, "HOUR", null, null, false, null, true)
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        JsonObject query = sql.derniereContenant("FROM presences.event");
        Assert.assertNotNull(query);
        Assert.assertFalse(query.getString("statement").contains("confidential"));
    }

    @Test
    public void absencesParEleve_voieDuBusEtDuSuiviFamille() throws Exception {
        // Variante à gestionnaire utilisée par le suivi famille, le bulletin et le publipostage (bus)
        DefaultEventService service = service();
        java.util.concurrent.CompletableFuture<Boolean> done = new java.util.concurrent.CompletableFuture<>();
        service.getEventsByStudent(1, Collections.singletonList("e1"), "s1", Collections.emptyList(), null,
                "2026-09-01", "2026-12-31", true, "HOUR", null, e -> done.complete(true));
        done.get(5, TimeUnit.SECONDS);
        JsonObject query = sql.derniereContenant("FROM presences.event");
        Assert.assertNotNull(query);
        Assert.assertTrue("requête : " + query.getString("statement"), contientCondition(query));
    }

    @Test
    public void bulletin_voieDuBusAvecConformite() throws Exception {
        // Variante appelée par le bus pour le bulletin (module des compétences) et le publipostage
        DefaultEventService service = service();
        java.util.concurrent.CompletableFuture<Boolean> done = new java.util.concurrent.CompletableFuture<>();
        service.getEventsByStudent(1, Collections.singletonList("e1"), "s1", Collections.singletonList(5), null, null,
                "2026-09-01", "2026-12-31", false, "HOUR", null, e -> done.complete(true));
        done.get(5, TimeUnit.SECONDS);
        JsonObject query = sql.derniereContenant("FROM presences.event");
        Assert.assertNotNull(query);
        Assert.assertTrue("requête : " + query.getString("statement"), contientCondition(query));
    }

    @Test
    public void retardsDuSuiviFamille_avecPagination() throws Exception {
        DefaultEventService service = service();
        java.util.concurrent.CompletableFuture<Boolean> done = new java.util.concurrent.CompletableFuture<>();
        service.getEventsByStudent(2, Collections.singletonList("e1"), "s1", Collections.emptyList(), null,
                "2026-09-01", "2026-12-31", true, null, "10", "0", null, e -> done.complete(true));
        done.get(5, TimeUnit.SECONDS);
        JsonObject query = sql.derniereContenant("FROM presences.event");
        Assert.assertNotNull(query);
        Assert.assertTrue("requête : " + query.getString("statement"), contientCondition(query));
    }

    @Test
    public void decompteParEleve_ecarteLesMotifsConfidentiels() throws Exception {
        DefaultEventService service = service();
        java.util.concurrent.CompletableFuture<Boolean> done = new java.util.concurrent.CompletableFuture<>();
        service.getCountEventByStudent(1, Collections.singletonList("e1"), "s1", null, 0, Collections.emptyList(), null,
                "2026-09-01", "2026-12-31", true, "HOUR", null, e -> done.complete(true));
        done.get(5, TimeUnit.SECONDS);
        JsonObject query = sql.derniereContenant("count_by_user");
        Assert.assertNotNull(query);
        Assert.assertTrue("requête : " + query.getString("statement"), contientCondition(query));
    }

    @Test
    public void notification_pasEnvoyeeQuandLeMotifEstConfidentiel() throws Exception {
        sql = new SqlCapture(s -> s.getString("statement", "").contains("SELECT confidential")
                ? SqlCapture.uneLigne(new JsonArray().add("confidential"), new JsonArray().add(true)) : null);
        DefaultEventService service = new DefaultEventService(sql.vertx.eventBus());
        JsonObject event = new JsonObject().put("student_id", "e1").put("type_id", 1).put("reason_id", 2);
        Future<Void> result = service.sendEventNotification(event, null, null);
        result.toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertTrue(result.succeeded());
        // Seule la lecture du motif a eu lieu : ni recherche des responsables, ni notification
        Assert.assertEquals(1, sql.requetes().size());
    }

    @Test
    public void motifDeLEvenementLuDansLaBaseQuandLeCorpsNenPorteAucun() throws Exception {
        sql = new SqlCapture(s -> s.getString("statement", "").contains("r.confidential")
                ? SqlCapture.uneLigne(new JsonArray().add("confidential"), new JsonArray().add(true)) : null);
        DefaultEventService service = new DefaultEventService(sql.vertx.eventBus());
        Boolean confidentiel = service.isEventReasonConfidential(new JsonObject().put("id", 12))
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertTrue(confidentiel);
        // Ni motif ni identifiant : rien à lire, pas confidentiel
        Assert.assertFalse(service.isEventReasonConfidential(new JsonObject()).toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS));
    }
}
