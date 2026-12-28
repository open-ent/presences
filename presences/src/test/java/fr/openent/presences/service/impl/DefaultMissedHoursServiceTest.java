package fr.openent.presences.service.impl;

import fr.openent.presences.common.service.GroupService;
import fr.wseduc.webutils.Either;
import io.vertx.core.Handler;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;
import org.mockito.Mockito;

import java.util.concurrent.TimeUnit;

/** Heures manquées côté famille : requêtes réellement émises (filtres, confidentialité) et résultat fusionné. */
public class DefaultMissedHoursServiceTest {

    private SqlCapture sql;

    @After
    public void tearDown() {
        if (sql != null) sql.close();
    }

    private static JsonObject lignes(JsonArray... valeurs) {
        JsonArray results = new JsonArray();
        for (JsonArray v : valeurs) results.add(v);
        return new JsonObject().put("status", "ok").put("rows", valeurs.length)
                .put("fields", new JsonArray().add("subject_id").add("minutes")).put("results", results);
    }

    @SuppressWarnings("unchecked")
    private DefaultMissedHoursService service(JsonArray groupes) {
        GroupService groupService = Mockito.mock(GroupService.class);
        Mockito.doAnswer(i -> {
            ((Handler<Either<String, JsonArray>>) i.getArgument(2)).handle(new Either.Right<>(groupes));
            return null;
        }).when(groupService).getUserGroups(Mockito.anyList(), Mockito.anyString(), Mockito.any());
        return new DefaultMissedHoursService(sql.vertx.eventBus(), groupService);
    }

    @Test
    public void requetes_ecartentLesMotifsConfidentielsEtLesAppelsNonCommences() throws Exception {
        sql = new SqlCapture(s -> {
            String st = s.getString("statement", "");
            if (st.contains("FROM presences.event")) return lignes(new JsonArray().add((String) null).add(45));
            if (st.contains("FROM presences.register")) return lignes(new JsonArray().add((String) null).add(120));
            return null;
        });
        JsonObject result = service(new JsonArray().add(new JsonObject().put("id", "g1").put("name", "6A")))
                .get("s1", "e1", "2026-09-01", "2026-12-31").toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);

        JsonObject absences = sql.derniereContenant("FROM presences.event");
        Assert.assertNotNull(absences);
        Assert.assertTrue(absences.getString("statement").contains("reason.confidential IS NOT TRUE"));
        Assert.assertTrue(absences.getString("statement").contains("event.type_id = 1"));
        Assert.assertEquals("e1", absences.getJsonArray("values").getString(0));
        Assert.assertEquals("2026-12-31 23:59:59", absences.getJsonArray("values").getString(3));

        JsonObject classe = sql.derniereContenant("rel_group_register");
        Assert.assertNotNull(classe);
        Assert.assertTrue(classe.getString("statement").contains("state_id IN (2, 3)"));
        Assert.assertEquals("g1", classe.getJsonArray("values").getString(3));

        Assert.assertEquals(120L, result.getJsonObject("total").getLong("class_minutes").longValue());
        Assert.assertEquals(45L, result.getJsonObject("total").getLong("missed_minutes").longValue());
    }

    @Test
    public void eleveSansGroupe_aucuneHeureDeClasse_pasDeRequeteSurLesRegistresDeGroupe() throws Exception {
        sql = new SqlCapture(null);
        JsonObject result = service(new JsonArray()).get("s1", "e1", "2026-09-01", "2026-12-31")
                .toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
        Assert.assertNull(sql.derniereContenant("rel_group_register"));
        Assert.assertEquals(0, result.getJsonArray("subjects").size());
    }
}
