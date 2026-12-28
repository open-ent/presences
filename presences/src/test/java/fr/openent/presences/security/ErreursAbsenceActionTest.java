package fr.openent.presences.security;

import fr.openent.presences.controller.AbsenceController;
import fr.openent.presences.controller.ActionController;
import fr.openent.presences.service.AbsenceService;
import fr.openent.presences.service.ActionService;
import fr.openent.presences.service.CommonPresencesServiceFactory;
import fr.openent.presences.service.impl.DefaultAbsenceService;
import fr.wseduc.webutils.Either;
import fr.wseduc.webutils.security.SecureHttpServerRequest;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.sql.Sql;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * Erreurs internes (500) remplacées par des réponses claires sur PUT /absence/:id et PUT /action.
 * Exemple : absence 999999 inexistante → 404 ; corps structure_id = X sur une absence de A → 401 ; PUT /action {id, hidden} → 400.
 */
public class ErreursAbsenceActionTest {
    private static final String ADRESSE = "fr.openent.presences.test.erreurs500";
    private Vertx vertx;
    private AbsenceService absences;
    private ActionService actions;
    private AbsenceController absenceCtrl;
    private ActionController actionCtrl;
    /** Requêtes SQL reçues par le service réel (instruction + valeurs). */
    private final List<JsonObject> sqlRecues = new ArrayList<>();
    /** Ligne renvoyée par le SELECT de l'absence ; null = aucune ligne. */
    private volatile JsonArray ligneAbsence;

    @Before public void prepare() {
        vertx = Vertx.vertx();
        Sql.getInstance().init(vertx.eventBus(), ADRESSE);
        vertx.eventBus().consumer(ADRESSE, message -> {
            JsonObject corps = (JsonObject) message.body();
            sqlRecues.add(corps);
            boolean select = corps.getString("statement").trim().toUpperCase().startsWith("SELECT");
            JsonArray resultats = new JsonArray();
            if (select && ligneAbsence != null) resultats.add(ligneAbsence);
            message.reply(new JsonObject().put("status", "ok")
                    .put("fields", new JsonArray().add("id").add("structure_id").add("student_id"))
                    .put("results", resultats));
        });
        absences = mock(AbsenceService.class);
        actions = mock(ActionService.class);
        CommonPresencesServiceFactory f = mock(CommonPresencesServiceFactory.class);
        when(f.absenceService()).thenReturn(absences);
        absenceCtrl = new AbsenceController(f);
        actionCtrl = new ActionController(actions);
        when(absences.absencesDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(absences.motifDesEtablissementsDesAbsences(any(), any())).thenReturn(Future.succeededFuture(true));
        when(absences.absenceDeLEleve(any(), any())).thenReturn(Future.succeededFuture(true));
        when(actions.actionsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        io.vertx.core.eventbus.EventBus bus = mock(io.vertx.core.eventbus.EventBus.class);
        fr.wseduc.webutils.validation.JsonSchemaValidator.getInstance().setEventBus(bus);
    }

    @After public void nettoie() { vertx.close(); }

    // ── service réel (SQL simulé par le bus) ──
    private Either<String, JsonObject> modifier(long id, String structureCorps) throws Exception {
        CompletableFuture<Either<String, JsonObject>> res = new CompletableFuture<>();
        JsonObject corps = new JsonObject().put("start_date", "2026-01-01 08:00:00").put("end_date", "2026-01-01 18:00:00")
                .put("student_id", "E1");
        if (structureCorps != null) corps.put("structure_id", structureCorps);
        new DefaultAbsenceService(vertx.eventBus()).update(id, corps, "u1", false, res::complete);
        return res.get(5, TimeUnit.SECONDS);
    }
    @Test public void serviceAbsenceInexistanteErreurTypeeSansEcriture() throws Exception {
        ligneAbsence = null;
        Either<String, JsonObject> r = modifier(999999L, "A");
        assertTrue(r.isLeft());
        assertEquals(AbsenceService.ABSENCE_INTROUVABLE, r.left().getValue());
        assertEquals(1, sqlRecues.size());
        assertFalse(sqlRecues.get(0).getString("statement").startsWith("UPDATE"));
    }
    @Test public void serviceLaLectureNeDependPasDuCorps() throws Exception {
        ligneAbsence = null;
        modifier(999999L, "X");
        String q = sqlRecues.get(0).getString("statement");
        assertFalse(q, q.contains("structure_id"));
        assertEquals(new JsonArray().add(999999L), sqlRecues.get(0).getJsonArray("values"));
    }
    @Test public void serviceEtablissementDuCorpsDifferentRefuseSansEcriture() throws Exception {
        ligneAbsence = new JsonArray().add(7).add("A").add("E1");
        Either<String, JsonObject> r = modifier(7L, "X");
        assertTrue(r.isLeft());
        assertEquals(AbsenceService.ABSENCE_AUTRE_ETABLISSEMENT, r.left().getValue());
        assertEquals(1, sqlRecues.size());
    }
    @Test public void serviceEtablissementDeLaBaseUtiliseDansLEcriture() throws Exception {
        ligneAbsence = new JsonArray().add(7).add("A").add("E1");
        for (String corps : new String[]{"A", null}) {
            sqlRecues.clear();
            assertTrue(corps, modifier(7L, corps).isRight());
            JsonObject maj = sqlRecues.get(1);
            assertTrue(maj.getString("statement").startsWith("UPDATE"));
            JsonArray v = maj.getJsonArray("values");
            assertEquals("A", v.getString(v.size() - 1));
            assertEquals(7L, v.getLong(v.size() - 2).longValue());
        }
    }

    // ── contrôleur : correspondance erreur typée → code HTTP ──
    private static final String ABSENCE = "{\"start_date\":\"2026-01-01 08:00:00\",\"end_date\":\"2026-01-01 18:00:00\",\"student_id\":\"E1\",\"structure_id\":\"A\"}";
    private static SecureHttpServerRequest requete(String id, String corps) {
        HttpServerRequest sous = mock(HttpServerRequest.class, RETURNS_DEEP_STUBS);
        when(sous.getParam("id")).thenReturn(id);
        doAnswer(inv -> { ((Handler<Buffer>) inv.getArgument(0)).handle(Buffer.buffer(corps)); return sous; })
                .when(sous).bodyHandler(any());
        JsonObject session = new JsonObject().put("userId", "u1")
                .put("structures", new JsonArray().add("A"))
                .put("authorizedActions", new JsonArray())
                .put("functions", new JsonObject());
        SecureHttpServerRequest r = new SecureHttpServerRequest(sous);
        r.setSession(session);
        return r;
    }
    private static HttpServerRequest sousDe(SecureHttpServerRequest r) {
        try {
            java.lang.reflect.Field f = SecureHttpServerRequest.class.getDeclaredField("request");
            f.setAccessible(true);
            return (HttpServerRequest) f.get(r);
        } catch (Exception e) { throw new AssertionError(e); }
    }
    private void updateRepond(Either<String, JsonObject> reponse) {
        doAnswer(inv -> { ((Handler<Either<String, JsonObject>>) inv.getArgument(4)).handle(reponse); return null; })
                .when(absences).update(anyLong(), any(), any(org.entcore.common.user.UserInfos.class), anyBoolean(), any());
    }
    @Test public void absenceInexistanteRepond404() {
        updateRepond(new Either.Left<>(AbsenceService.ABSENCE_INTROUVABLE));
        SecureHttpServerRequest r = requete("999999", ABSENCE);
        absenceCtrl.update(r);
        verify(sousDe(r).response()).setStatusCode(404);
        verify(sousDe(r).response(), never()).setStatusCode(500);
    }
    @Test public void absenceAutreEtablissementRepond401() {
        updateRepond(new Either.Left<>(AbsenceService.ABSENCE_AUTRE_ETABLISSEMENT));
        SecureHttpServerRequest r = requete("7", ABSENCE);
        absenceCtrl.update(r);
        verify(sousDe(r).response()).setStatusCode(401);
    }
    @Test public void autreErreurDuServiceResteUne500SansMessageTechnique() {
        updateRepond(new Either.Left<>("[Presences@X] SQL tres technique"));
        SecureHttpServerRequest r = requete("7", ABSENCE);
        absenceCtrl.update(r);
        verify(sousDe(r).response()).setStatusCode(500);
    }
    @Test public void modificationNormaleInchangee() {
        updateRepond(new Either.Right<>(new JsonObject().put("id", 7)));
        SecureHttpServerRequest r = requete("7", ABSENCE);
        absenceCtrl.update(r);
        verify(sousDe(r).response()).setStatusCode(200);
        verify(sousDe(r).response(), never()).setStatusCode(404);
        verify(sousDe(r).response(), never()).setStatusCode(401);
        verify(sousDe(r).response(), never()).setStatusCode(500);
    }

    // ── PUT /action ──
    private void actionPutEtVerifie(String corps, boolean accepte) {
        SecureHttpServerRequest r = requete(null, corps);
        actionCtrl.put(r);
        if (accepte) {
            verify(actions).put(any(JsonObject.class), any());
        } else {
            verify(actions, never()).put(any(), any());
            verify(sousDe(r).response()).setStatusCode(400);
        }
    }
    @Test public void actionIdEtHiddenSeulsRefuses400() {
        actionPutEtVerifie("{\"id\":3,\"hidden\":true}", false);
    }
    @Test public void actionSansAbreviationRefusee400() {
        actionPutEtVerifie("{\"id\":3,\"label\":\"Appel\",\"hidden\":false}", false);
    }
    @Test public void actionSansLibelleRefusee400() {
        actionPutEtVerifie("{\"id\":3,\"abbreviation\":\"APP\",\"hidden\":false}", false);
    }
    @Test public void actionLibelleNonTexteRefuse400() {
        actionPutEtVerifie("{\"id\":3,\"label\":5,\"abbreviation\":\"APP\",\"hidden\":false}", false);
    }
    @Test public void actionSansHiddenRefusee400() {
        actionPutEtVerifie("{\"id\":3,\"label\":\"Appel\",\"abbreviation\":\"APP\"}", false);
    }
    @Test public void actionCompleteDuFrontAcceptee() {
        actionPutEtVerifie("{\"id\":3,\"label\":\"Appel\",\"abbreviation\":\"APP\",\"hidden\":true}", true);
    }
    @Test public void actionCompleteAvecStructureIdAcceptee() {
        actionPutEtVerifie("{\"id\":3,\"structureId\":\"A\",\"label\":\"Appel\",\"abbreviation\":\"APP\",\"hidden\":false}", true);
    }
}
