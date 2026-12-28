package fr.openent.presences.security;

import fr.openent.presences.controller.AbsenceController;
import fr.openent.presences.controller.CollectiveAbsenceController;
import fr.openent.presences.service.AbsenceService;
import fr.openent.presences.service.CollectiveAbsenceService;
import fr.openent.presences.service.CommonPresencesServiceFactory;
import fr.openent.presences.service.impl.DefaultAbsenceService;
import fr.wseduc.webutils.security.SecureHttpServerRequest;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Motif des créations d'absences. Exemples : POST /absence (structure_id = A) avec reason_id = motif 3 de F → 401, rien créé ;
 * PUT /structures/A/absences/collectives/9 avec reasonId = motif 3 de F → 401 (il aurait été copié sur les absences des élèves) ;
 * reason_id / reasonId absent, null ou -1 → permis.
 */
public class MotifCreationAbsencesTest {
    private AbsenceService absences;
    private CollectiveAbsenceService collectives;
    private AbsenceController absenceCtrl;
    private CollectiveAbsenceController collectiveCtrl;

    @Before public void prepare() throws Exception {
        absences = mock(AbsenceService.class);
        collectives = mock(CollectiveAbsenceService.class);
        CommonPresencesServiceFactory f = mock(CommonPresencesServiceFactory.class);
        when(f.absenceService()).thenReturn(absences);
        absenceCtrl = new AbsenceController(f);
        java.lang.reflect.Constructor<CollectiveAbsenceController> c =
                CollectiveAbsenceController.class.getDeclaredConstructor(CollectiveAbsenceService.class, AbsenceService.class);
        c.setAccessible(true);
        collectiveCtrl = c.newInstance(collectives, absences);
        when(absences.motifDeLEtablissement(any(), any())).thenReturn(Future.succeededFuture(true));
        // Les routes à schéma passent par le validateur : simulé, il répond « ok ».
        io.vertx.core.eventbus.EventBus bus = mock(io.vertx.core.eventbus.EventBus.class);
        doAnswer(inv -> {
            io.vertx.core.eventbus.Message<JsonObject> m = mock(io.vertx.core.eventbus.Message.class);
            when(m.body()).thenReturn(new JsonObject().put("status", "ok"));
            ((Handler<io.vertx.core.AsyncResult<io.vertx.core.eventbus.Message<JsonObject>>>) inv.getArgument(3)).handle(Future.succeededFuture(m));
            return bus;
        }).when(bus).request(any(), any(), any(io.vertx.core.eventbus.DeliveryOptions.class), any());
        fr.wseduc.webutils.validation.JsonSchemaValidator.getInstance().setEventBus(bus);
    }

    @Test public void requeteMotifDeLEtablissementOuGlobal() {
        JsonObject st = DefaultAbsenceService.motifEtablissementStatement(3L, "A");
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains(".reasonWHEREid=?AND(structure_id=?ORstructure_id='-1')"));
        assertEquals(Arrays.asList(3L, "A"), st.getJsonArray("values").getList());
    }

    // ── session ──
    private static SecureHttpServerRequest requete(String id, String structure, String corps) {
        HttpServerRequest sous = mock(HttpServerRequest.class, RETURNS_DEEP_STUBS);
        when(sous.getParam("id")).thenReturn(id);
        when(sous.getParam("structureId")).thenReturn(structure);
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
    private static void assert401(SecureHttpServerRequest r) { verify(sousDe(r).response()).setStatusCode(401); }
    private static void assert400(SecureHttpServerRequest r) { verify(sousDe(r).response()).setStatusCode(400); }

    // ── POST /absence ──
    private static JsonObject corpsAbsence(String reason) {
        return new JsonObject("{\"start_date\":\"2026-01-01 08:00:00\",\"end_date\":\"2026-01-01 18:00:00\",\"student_id\":\"E1\","
                + "\"structure_id\":\"A\"" + (reason == null ? "" : ",\"reason_id\":" + reason) + "}");
    }
    private void creer(SecureHttpServerRequest r, JsonObject corps) {
        absenceCtrl.creerAbsenceMotifControle(r, corps, "A", mock(UserInfos.class));
    }
    @Test public void creationAbsenceMotifDUnAutreEtablissementRefuse() {
        when(absences.motifDeLEtablissement(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete(null, null, "{}");
        creer(r, corpsAbsence("3"));
        verify(absences).motifDeLEtablissement(3L, "A");
        verify(absences, never()).create(any(JsonObject.class), any(UserInfos.class), anyBoolean(), any());
        assert401(r);
    }
    @Test public void creationAbsenceMotifDeLEtablissementAccepte() {
        creer(requete(null, null, "{}"), corpsAbsence("3"));
        verify(absences).create(any(JsonObject.class), any(UserInfos.class), eq(true), any());
    }
    @Test public void creationAbsenceSansMotifOuMoinsUnNeControlePas() {
        for (String v : new String[]{null, "null", "-1"}) {
            creer(requete(null, null, "{}"), corpsAbsence(v));
        }
        verify(absences, never()).motifDeLEtablissement(any(), any());
        verify(absences, times(3)).create(any(JsonObject.class), any(UserInfos.class), eq(true), any());
    }
    @Test public void creationAbsenceMotifNonNumeriqueRefuse() {
        for (String v : new String[]{"\"3\"", "[3]", "true"}) {
            SecureHttpServerRequest r = requete(null, null, "{}");
            creer(r, corpsAbsence(v));
            assert400(r);
        }
        verify(absences, never()).create(any(JsonObject.class), any(UserInfos.class), anyBoolean(), any());
    }

    // ── absences collectives ──
    private static String collective(String reason) {
        return "{\"audiences\":[{\"id\":\"g1\",\"studentIds\":[\"E1\"]}],\"startDate\":\"2026-01-01 08:00:00\",\"endDate\":\"2026-01-01 18:00:00\""
                + (reason == null ? "" : ",\"reasonId\":" + reason) + "}";
    }
    private void verifierAucuneEcriture() {
        verify(collectives, never()).create(any(), any(), any(), any());
        verify(collectives, never()).update(any(), any(), any(), any(), any());
    }
    @Test public void collectiveCreationMotifDUnAutreEtablissementRefuse() {
        when(absences.motifDeLEtablissement(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete(null, "A", collective("3"));
        collectiveCtrl.post(r);
        verify(absences).motifDeLEtablissement(3L, "A");
        verifierAucuneEcriture();
        assert401(r);
    }
    @Test public void collectiveModificationMotifDUnAutreEtablissementRefuse() {
        when(absences.motifDeLEtablissement(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete("9", "A", collective("3"));
        collectiveCtrl.update(r);
        verify(absences).motifDeLEtablissement(3L, "A");
        verifierAucuneEcriture();
        assert401(r);
    }
    @Test public void collectiveMotifDeLEtablissementAccepte() {
        collectiveCtrl.post(requete(null, "A", collective("3")));
        collectiveCtrl.update(requete("9", "A", collective("3")));
        verify(collectives).create(any(), any(), eq("A"), any());
        verify(collectives).update(any(), any(), eq("A"), eq(9L), any());
    }
    @Test public void collectiveSansMotifOuMoinsUnNeControlePas() {
        for (String v : new String[]{null, "null", "-1"}) {
            collectiveCtrl.post(requete(null, "A", collective(v)));
            collectiveCtrl.update(requete("9", "A", collective(v)));
        }
        verify(absences, never()).motifDeLEtablissement(any(), any());
        verify(collectives, times(3)).create(any(), any(), eq("A"), any());
        verify(collectives, times(3)).update(any(), any(), eq("A"), eq(9L), any());
    }
    @Test public void collectiveMotifNonNumeriqueRefuse() {
        for (String v : new String[]{"\"3\"", "[3]"}) {
            SecureHttpServerRequest p = requete(null, "A", collective(v));
            collectiveCtrl.post(p);
            assert400(p);
            SecureHttpServerRequest u = requete("9", "A", collective(v));
            collectiveCtrl.update(u);
            assert400(u);
        }
        verifierAucuneEcriture();
    }
}
