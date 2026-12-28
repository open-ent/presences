package fr.openent.presences.security;

import fr.openent.presences.controller.AbsenceController;
import fr.openent.presences.controller.events.EventController;
import fr.openent.presences.service.AbsenceService;
import fr.openent.presences.service.CommonPresencesServiceFactory;
import fr.openent.presences.service.EventService;
import fr.openent.presences.service.impl.DefaultAbsenceService;
import fr.openent.presences.service.impl.DefaultEventService;
import fr.wseduc.webutils.security.SecureHttpServerRequest;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Motif, élève et auteur des écritures d'absences et d'évènements. Exemples : motif 3 de F sur une absence de A → 401 ;
 * PUT /absence/7 (élève E1) avec student_id = E2 → 401 ; POST /events/actions avec owner = u2 (session u1) → enregistré au nom de u1.
 */
public class EcrituresMotifsEleveOwnerTest {
    private AbsenceService absences;
    private EventService events;
    private AbsenceController absenceCtrl;
    private EventController eventCtrl;

    @Before public void prepare() {
        absences = mock(AbsenceService.class);
        events = mock(EventService.class);
        CommonPresencesServiceFactory f = mock(CommonPresencesServiceFactory.class);
        when(f.absenceService()).thenReturn(absences);
        when(f.eventService()).thenReturn(events);
        absenceCtrl = new AbsenceController(f);
        eventCtrl = new EventController(f);
        when(absences.absencesDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(absences.absenceDeLEleve(any(), any())).thenReturn(Future.succeededFuture(true));
        when(absences.motifDesEtablissementsDesAbsences(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.evenementsDeLEleveDansEtablissement(any(), any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.motifDesEtablissementsDesEvenements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.actionDansEtablissementDesEvenements(any(), any())).thenReturn(Future.succeededFuture(true));
    }

    // ── requêtes SQL ──
    @Test public void requeteMotifAbsencesCompareMotifEtEtablissementDeChaqueAbsenceOuMotifGlobal() {
        JsonObject st = DefaultAbsenceService.motifStatement(3L, Arrays.asList(7L, 8L));
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains("r.id=?AND(r.structure_id=a.structure_idORr.structure_id='-1')"));
        assertTrue(q, q.contains("a.idIN(?,?)"));
        assertEquals(Arrays.asList(3L, 7L, 8L), st.getJsonArray("values").getList());
    }
    @Test public void requeteMotifEvenementsPasseParLeRegistre() {
        JsonObject st = DefaultEventService.motifStatement(3L, Arrays.asList(7L, 8L));
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains("m.id=?AND(m.structure_id=r.structure_idORm.structure_id='-1')"));
        assertTrue(q, q.contains(".registerasrON(r.id=e.register_id)"));
        assertEquals(Arrays.asList(3L, 7L, 8L), st.getJsonArray("values").getList());
    }
    @Test public void requeteEleveDeLAbsence() {
        JsonObject st = DefaultAbsenceService.eleveStatement(7L, "E1");
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains("FILTER(WHEREstudent_id=?)"));
        assertTrue(q, q.contains(".absenceWHEREid=?"));
        assertEquals(Arrays.asList("E1", 7L), st.getJsonArray("values").getList());
    }

    // ── session ──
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
    private static void assert401(SecureHttpServerRequest r) { verify(sousDe(r).response()).setStatusCode(401); }
    private static void assert400(SecureHttpServerRequest r) { verify(sousDe(r).response()).setStatusCode(400); }

    // ── PUT /absence/reason ──
    private static String motifAbsences(String reasonId) { return "{\"ids\":[7,8],\"reasonId\":" + reasonId + "}"; }
    @Test public void motifAbsencesMotifDUnAutreEtablissementRefuse() {
        when(absences.motifDesEtablissementsDesAbsences(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete(null, motifAbsences("3"));
        absenceCtrl.changeReasonAbsence(r);
        verify(absences).motifDesEtablissementsDesAbsences(3L, Arrays.asList(7L, 8L));
        verify(absences, never()).changeReasonAbsences(any(), any(), any());
        assert401(r);
    }
    @Test public void motifAbsencesMotifDeLEtablissementAccepte() {
        absenceCtrl.changeReasonAbsence(requete(null, motifAbsences("3")));
        verify(absences).changeReasonAbsences(any(), any(), any());
    }
    @Test public void motifAbsencesSansMotifOuMoinsUnNeControlePas() {
        for (String v : new String[]{"null", "-1"}) {
            absenceCtrl.changeReasonAbsence(requete(null, motifAbsences(v)));
        }
        absenceCtrl.changeReasonAbsence(requete(null, "{\"ids\":[7]}"));
        verify(absences, never()).motifDesEtablissementsDesAbsences(any(), any());
        verify(absences, times(3)).changeReasonAbsences(any(), any(), any());
    }
    @Test public void motifAbsencesMotifNonNumeriqueRefuse() {
        SecureHttpServerRequest r = requete(null, motifAbsences("\"3\""));
        absenceCtrl.changeReasonAbsence(r);
        assert400(r);
        verify(absences, never()).changeReasonAbsences(any(), any(), any());
    }

    // ── PUT /absence/:id ──
    private static String absence(String student, String reason) {
        return "{\"start_date\":\"2026-01-01 08:00:00\",\"end_date\":\"2026-01-01 18:00:00\",\"student_id\":" + student
                + ",\"structure_id\":\"A\",\"reason_id\":" + reason + "}";
    }
    @Test public void modificationAbsenceAutreEleveRefusee() {
        when(absences.absenceDeLEleve(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete("7", absence("\"E2\"", "null"));
        absenceCtrl.update(r);
        verify(absences).absenceDeLEleve(7L, "E2");
        verify(absences, never()).update(anyLong(), any(), any(org.entcore.common.user.UserInfos.class), anyBoolean(), any());
        assert401(r);
    }
    @Test public void modificationAbsenceMemeEleveAcceptee() {
        absenceCtrl.update(requete("7", absence("\"E1\"", "null")));
        verify(absences).update(eq(7L), any(JsonObject.class), any(org.entcore.common.user.UserInfos.class), eq(true), any());
    }
    @Test public void modificationAbsenceEleveNonTexteRefusee() {
        SecureHttpServerRequest r = requete("7", absence("12", "null"));
        absenceCtrl.update(r);
        assert400(r);
        verify(absences, never()).absenceDeLEleve(any(), any());
    }
    @Test public void modificationAbsenceMotifDUnAutreEtablissementRefusee() {
        when(absences.motifDesEtablissementsDesAbsences(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete("7", absence("\"E1\"", "3"));
        absenceCtrl.update(r);
        verify(absences).motifDesEtablissementsDesAbsences(3L, Collections.singletonList(7L));
        verify(absences, never()).update(anyLong(), any(), any(org.entcore.common.user.UserInfos.class), anyBoolean(), any());
        assert401(r);
    }
    @Test public void modificationAbsenceSansMotifNeControlePasLeMotif() {
        absenceCtrl.update(requete("7", absence("\"E1\"", "null")));
        absenceCtrl.update(requete("7", absence("\"E1\"", "-1")));
        verify(absences, never()).motifDesEtablissementsDesAbsences(any(), any());
        verify(absences, times(2)).update(eq(7L), any(JsonObject.class), any(org.entcore.common.user.UserInfos.class), eq(true), any());
    }
    @Test public void modificationAbsenceMotifNonNumeriqueRefusee() {
        SecureHttpServerRequest r = requete("7", absence("\"E1\"", "\"3\""));
        absenceCtrl.update(r);
        assert400(r);
        verify(absences, never()).update(anyLong(), any(), any(org.entcore.common.user.UserInfos.class), anyBoolean(), any());
    }

    // ── PUT /events/reason ──
    private static String motifEvenements(String reasonId) {
        return "{\"events\":[{\"id\":7}],\"reasonId\":" + reasonId + ",\"student_id\":\"E1\",\"structure_id\":\"A\"}";
    }
    @Test public void motifEvenementsMotifDUnAutreEtablissementRefuse() {
        when(events.motifDesEtablissementsDesEvenements(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete(null, motifEvenements("3"));
        eventCtrl.changeReasonEvents(r);
        verify(events).motifDesEtablissementsDesEvenements(3L, Collections.singletonList(7L));
        verify(events, never()).changeReasonEvents(any(JsonObject.class), any(), any());
        assert401(r);
    }
    @Test public void motifEvenementsMotifDeLEtablissementAccepte() {
        eventCtrl.changeReasonEvents(requete(null, motifEvenements("3")));
        verify(events).changeReasonEvents(any(JsonObject.class), any(), any());
    }
    @Test public void motifEvenementsSansMotifOuMoinsUnNeControlePas() {
        eventCtrl.changeReasonEvents(requete(null, motifEvenements("null")));
        eventCtrl.changeReasonEvents(requete(null, motifEvenements("-1")));
        verify(events, never()).motifDesEtablissementsDesEvenements(any(), any());
        verify(events, times(2)).changeReasonEvents(any(JsonObject.class), any(), any());
    }
    @Test public void motifEvenementsMotifNonNumeriqueRefuse() {
        SecureHttpServerRequest r = requete(null, motifEvenements("\"3\""));
        eventCtrl.changeReasonEvents(r);
        assert400(r);
        verify(events, never()).changeReasonEvents(any(JsonObject.class), any(), any());
    }

    // ── POST /events/actions : « owner » = usager connecté ──
    private JsonObject auteurEnregistre(String corps) {
        eventCtrl.postAction(requete(null, corps));
        ArgumentCaptor<JsonObject> c = ArgumentCaptor.forClass(JsonObject.class);
        verify(events).createAction(c.capture(), any());
        return c.getValue();
    }
    @Test public void actionAuteurDuCorpsRemplaceParLUsagerConnecte() {
        assertEquals("u1", auteurEnregistre("{\"eventId\":[7],\"actionId\":3,\"owner\":\"u2\",\"comment\":\"c\"}").getString("owner"));
    }
    @Test public void actionSansAuteurPrendLUsagerConnecte() {
        assertEquals("u1", auteurEnregistre("{\"eventId\":[7],\"actionId\":3,\"comment\":\"c\"}").getString("owner"));
    }
    @Test public void actionAuteurNonTexteRemplaceParLUsagerConnecte() {
        assertEquals("u1", auteurEnregistre("{\"eventId\":[7],\"actionId\":3,\"owner\":{\"x\":1},\"comment\":\"c\"}").getString("owner"));
    }
}
