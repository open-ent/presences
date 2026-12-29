package fr.openent.presences.service.impl;

import io.vertx.core.json.JsonObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

/**
 * Défauts de carnet : le type et l'agent saisisseur sont enregistrés ; sans type, c'est un carnet oublié.
 * Ex. : signature manquante saisie par l'agent « u1 » → type MISSING_SIGNATURE, created_by u1.
 */
public class NotebookServiceTest {
    private SqlCapture sql;

    @After
    public void tearDown() throws Exception {
        if (sql != null) sql.close();
    }

    /** Les requêtes partent par le bus d'événements : on attend (3 s au plus) qu'une requête contenant le fragment soit arrivée. */
    private JsonObject attendre(String fragment) throws InterruptedException {
        for (int i = 0; i < 60 && sql.derniereContenant(fragment) == null; i++) Thread.sleep(50);
        return sql.derniereContenant(fragment);
    }

    private static JsonObject corps(String type) {
        JsonObject b = new JsonObject().put("date", "2026-10-12").put("studentId", "e1").put("structureId", "s1");
        return type == null ? b : b.put("type", type);
    }

    @Test
    public void doublon_messageClairAuLieuDeLErreurSql() {
        Assert.assertEquals(DefaultNotebookService.DOUBLON_MESSAGE,
                DefaultNotebookService.messageClair("ERROR: duplicate key value violates unique constraint \"forgotten_notebook_unique\""));
        Assert.assertEquals("connexion perdue", DefaultNotebookService.messageClair("connexion perdue"));
        Assert.assertNull(DefaultNotebookService.messageClair(null));
    }

    @Test
    public void creation_gardeTypeEtSaisisseur() throws Exception {
        sql = new SqlCapture(null);
        new DefaultNotebookService().create(corps("MISSING_SIGNATURE"), "u1", r -> { });
        JsonObject q = attendre("INSERT INTO presences.forgotten_notebook");
        Assert.assertNotNull(q);
        Assert.assertTrue(q.getString("statement").contains("type, created_by"));
        Assert.assertEquals("MISSING_SIGNATURE", q.getJsonArray("values").getString(3));
        Assert.assertEquals("u1", q.getJsonArray("values").getString(4));
    }

    @Test
    public void creation_sansTypeEstUnCarnetOublie() throws Exception {
        sql = new SqlCapture(null);
        new DefaultNotebookService().create(corps(null), "u1", r -> { });
        JsonObject q = attendre("INSERT INTO presences.forgotten_notebook");
        Assert.assertEquals("FORGOTTEN", q.getJsonArray("values").getString(3));
    }

    @Test
    public void creation_ancienneSignatureSansSaisisseur() throws Exception {
        sql = new SqlCapture(null);
        new DefaultNotebookService().create(corps(null), r -> { });
        JsonObject q = attendre("INSERT INTO presences.forgotten_notebook");
        Assert.assertNull(q.getJsonArray("values").getValue(4));
    }

    @Test
    public void modification_changeLeTypeSeulementSiFourni() throws Exception {
        sql = new SqlCapture(null);
        new DefaultNotebookService().update(5, corps("NOT_KEPT"), r -> { });
        JsonObject q = attendre("UPDATE presences.forgotten_notebook");
        Assert.assertTrue(q.getString("statement").contains("type = COALESCE(?, type)"));
        Assert.assertEquals("NOT_KEPT", q.getJsonArray("values").getString(1));
    }

    @Test
    public void lecture_renvoieTypeEtSaisisseur() throws Exception {
        sql = new SqlCapture(null);
        new DefaultNotebookService().get(java.util.Collections.singletonList("e1"), "null", "null", r -> { });
        JsonObject q = attendre("FROM presences.forgotten_notebook");
        Assert.assertTrue(q.getString("statement").contains("type, created_by"));
    }

    @Test
    public void typesValides() throws Exception {
        Assert.assertTrue(DefaultNotebookService.isValidType(null));
        Assert.assertTrue(DefaultNotebookService.isValidType("NOT_KEPT"));
        Assert.assertFalse(DefaultNotebookService.isValidType("XYZ"));
    }
}
