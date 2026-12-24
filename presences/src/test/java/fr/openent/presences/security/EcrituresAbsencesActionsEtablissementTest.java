package fr.openent.presences.security;

import fr.openent.presences.controller.AbsenceController;
import fr.openent.presences.controller.ActionController;
import fr.openent.presences.controller.events.EventController;
import fr.openent.presences.service.AbsenceService;
import fr.openent.presences.service.ActionService;
import fr.openent.presences.service.CommonPresencesServiceFactory;
import fr.openent.presences.service.EventService;
import fr.openent.presences.service.impl.DefaultAbsenceService;
import fr.openent.presences.service.impl.DefaultActionService;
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

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Écritures sur des absences, des types d'action et des actions d'évènement désignés par identifiant : tout doit être d'un
 * établissement de l'usager. Exemple : usager de A, absence 7 de F → refus 401 et aucune écriture ; super-administrateur → sans limite.
 */
public class EcrituresAbsencesActionsEtablissementTest {
    private AbsenceService absences;
    private ActionService actions;
    private EventService events;
    private AbsenceController absenceCtrl;
    private ActionController actionCtrl;
    private EventController eventCtrl;

    @Before public void prepare() {
        absences = mock(AbsenceService.class);
        actions = mock(ActionService.class);
        events = mock(EventService.class);
        CommonPresencesServiceFactory f = mock(CommonPresencesServiceFactory.class);
        when(f.absenceService()).thenReturn(absences);
        when(f.eventService()).thenReturn(events);
        absenceCtrl = new AbsenceController(f);
        actionCtrl = new ActionController(actions);
        eventCtrl = new EventController(f);
        // Motif et élève de l'absence : contrôlés à part dans EcrituresMotifsEleveOwnerTest.
        when(absences.motifDesEtablissementsDesAbsences(any(), any())).thenReturn(Future.succeededFuture(true));
        when(absences.absenceDeLEleve(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.motifDesEtablissementsDesEvenements(any(), any())).thenReturn(Future.succeededFuture(true));
        // Les routes à schéma (follow, restore) passent par le validateur : simulé, il répond « ok » (les corps ci-dessous suivent les schémas).
        io.vertx.core.eventbus.EventBus bus = mock(io.vertx.core.eventbus.EventBus.class);
        doAnswer(inv -> {
            io.vertx.core.eventbus.Message<JsonObject> m = mock(io.vertx.core.eventbus.Message.class);
            when(m.body()).thenReturn(new JsonObject().put("status", "ok"));
            ((Handler<io.vertx.core.AsyncResult<io.vertx.core.eventbus.Message<JsonObject>>>) inv.getArgument(3)).handle(Future.succeededFuture(m));
            return bus;
        }).when(bus).request(any(), any(), any(io.vertx.core.eventbus.DeliveryOptions.class), any());
        fr.wseduc.webutils.validation.JsonSchemaValidator.getInstance().setEventBus(bus);
    }

    // ── requêtes de périmètre ──
    @Test public void absencesRequeteLimiteParStructureDeLAbsence() {
        JsonObject st = DefaultAbsenceService.perimetreStatement(Arrays.asList(7L, 8L), Arrays.asList("A", "B"));
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains("FILTER(WHEREstructure_idIN(?,?))"));
        assertTrue(q, q.contains(".absenceWHEREidIN(?,?)"));
        assertEquals(Arrays.asList("A", "B", 7L, 8L), st.getJsonArray("values").getList());
    }
    @Test public void absencesRequeteSansEtablissementRienDePermis() {
        assertTrue(DefaultAbsenceService.perimetreStatement(Collections.singletonList(7L), Collections.emptyList())
                .getString("statement").contains("FILTER (WHERE FALSE)"));
    }
    @Test public void actionsRequeteLimiteParStructureDuType() {
        JsonObject st = DefaultActionService.perimetreStatement(Collections.singletonList(3L), Collections.singletonList("A"));
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains("FILTER(WHEREstructure_idIN(?))"));
        assertTrue(q, q.contains(".actionsWHEREidIN(?)"));
        assertEquals(Arrays.asList("A", 3L), st.getJsonArray("values").getList());
    }
    @Test public void eleveRequeteJointLeRegistreEtFiltreEleveEtEtablissement() {
        JsonObject st = DefaultEventService.eleveStatement(Arrays.asList(7L, 8L), "E1", "A");
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains("FILTER(WHEREe.student_id=?ANDr.structure_id=?)"));
        assertTrue(q, q.contains(".registerasrON(r.id=e.register_id)"));
        assertEquals(Arrays.asList("E1", "A", 7L, 8L), st.getJsonArray("values").getList());
    }
    @Test public void actionRequeteJointLeTypeDActionALEtablissementDuRegistre() {
        JsonObject st = DefaultEventService.actionStatement(3L, Arrays.asList(7L, 8L));
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains(".actionsasaON(a.id=?ANDa.structure_id=r.structure_id)"));
        assertTrue(q, q.contains("e.idIN(?,?)"));
        assertEquals(Arrays.asList(3L, 7L, 8L), st.getJsonArray("values").getList());
    }

    // ── session et requêtes ──
    private static SecureHttpServerRequest requete(String id, String corps, boolean superAdmin, String structure, String adminLocalDe) {
        HttpServerRequest sous = mock(HttpServerRequest.class, RETURNS_DEEP_STUBS);
        when(sous.getParam("id")).thenReturn(id);
        if (corps != null) {
            doAnswer(inv -> { ((Handler<Buffer>) inv.getArgument(0)).handle(Buffer.buffer(corps)); return sous; })
                    .when(sous).bodyHandler(any());
        }
        JsonObject fonctions = new JsonObject();
        if (superAdmin) fonctions.put("SUPER_ADMIN", new JsonObject());
        if (adminLocalDe != null) fonctions.put("ADMIN_LOCAL", new JsonObject().put("scope", new JsonArray().add(adminLocalDe)));
        JsonObject session = new JsonObject().put("userId", "u1")
                .put("structures", new JsonArray().add(structure))
                .put("authorizedActions", new JsonArray())
                .put("functions", fonctions);
        SecureHttpServerRequest r = new SecureHttpServerRequest(sous);
        r.setSession(session);
        return r;
    }
    private static SecureHttpServerRequest requete(String id, String corps, boolean superAdmin, String structure) {
        return requete(id, corps, superAdmin, structure, null);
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
    private void absencesDe(boolean permis) {
        when(absences.absencesDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(permis));
    }
    private void actionsDe(boolean permis) {
        when(actions.actionsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(permis));
    }

    // ── PUT /absence/:id ──
    private static final String ABSENCE = "{\"start_date\":\"2026-01-01 08:00:00\",\"end_date\":\"2026-01-01 18:00:00\",\"student_id\":\"E1\",\"structure_id\":\"F\"}";
    @Test public void modificationAbsenceHorsEtablissementRefusee() {
        absencesDe(false);
        SecureHttpServerRequest r = requete("7", ABSENCE, false, "A");
        absenceCtrl.update(r);
        verify(absences).absencesDansEtablissements(Collections.singletonList(7L), Collections.singletonList("A"));
        verify(absences, never()).update(anyLong(), any(), any(org.entcore.common.user.UserInfos.class), anyBoolean(), any());
        assert401(r);
    }
    @Test public void modificationAbsenceDansSonEtablissementAcceptee() {
        absencesDe(true);
        absenceCtrl.update(requete("7", ABSENCE, false, "A"));
        verify(absences).update(eq(7L), any(JsonObject.class), any(org.entcore.common.user.UserInfos.class), eq(true), any());
    }
    @Test public void modificationAbsenceIdentifiantNonNumeriqueRefuse() {
        SecureHttpServerRequest r = requete("abc", ABSENCE, false, "A");
        absenceCtrl.update(r);
        assert400(r);
        verifyZeroInteractions(absences);
    }

    // ── PUT /absence/reason, /absence/regularized ──
    private static final String IDS = "{\"ids\":[7,8],\"reasonId\":3,\"regularized\":true}";
    @Test public void motifAbsencesHorsEtablissementRefuse() {
        absencesDe(false);
        SecureHttpServerRequest r = requete(null, IDS, false, "A");
        absenceCtrl.changeReasonAbsence(r);
        verify(absences).absencesDansEtablissements(Arrays.asList(7L, 8L), Collections.singletonList("A"));
        verify(absences, never()).changeReasonAbsences(any(), any(), any());
        assert401(r);
    }
    @Test public void motifAbsencesDansSonEtablissementAccepte() {
        absencesDe(true);
        absenceCtrl.changeReasonAbsence(requete(null, IDS, false, "A"));
        verify(absences).changeReasonAbsences(any(), any(), any());
    }
    @Test public void motifAbsencesSansIdentifiantsRefuse() {
        SecureHttpServerRequest r = requete(null, "{\"reasonId\":3}", false, "A");
        absenceCtrl.changeReasonAbsence(r);
        assert400(r);
        verify(absences, never()).changeReasonAbsences(any(), any(), any());
    }
    @Test public void motifAbsencesIdentifiantsNonNumeriquesRefuses() {
        SecureHttpServerRequest r = requete(null, "{\"ids\":[\"7\"],\"reasonId\":3}", false, "A");
        absenceCtrl.changeReasonAbsence(r);
        assert400(r);
        verifyZeroInteractions(absences);
    }
    @Test public void regularisationAbsencesHorsEtablissementRefusee() {
        absencesDe(false);
        SecureHttpServerRequest r = requete(null, IDS, false, "A");
        absenceCtrl.regularizedAbsences(r);
        verify(absences, never()).changeRegularizedAbsences(any(), any(), any());
        assert401(r);
    }
    @Test public void regularisationAbsencesDansSonEtablissementAcceptee() {
        absencesDe(true);
        absenceCtrl.regularizedAbsences(requete(null, IDS, false, "A"));
        verify(absences).changeRegularizedAbsences(any(), any(), any());
    }
    @Test public void regularisationAbsencesSansIdentifiantsRefusee() {
        SecureHttpServerRequest r = requete(null, "{\"regularized\":true}", false, "A");
        absenceCtrl.regularizedAbsences(r);
        assert400(r);
    }
    @Test public void absencesSuperAdminSansLimite() {
        absencesDe(true);
        absenceCtrl.regularizedAbsences(requete(null, IDS, true, "A"));
        verify(absences).absencesDansEtablissements(Arrays.asList(7L, 8L), null);
        verify(absences).changeRegularizedAbsences(any(), any(), any());
    }

    // ── DELETE /absence/:id ──
    @Test public void suppressionAbsenceHorsEtablissementRefusee() {
        absencesDe(false);
        SecureHttpServerRequest r = requete("7", null, false, "A");
        absenceCtrl.delete(r);
        verify(absences).absencesDansEtablissements(Collections.singletonList(7L), Collections.singletonList("A"));
        verify(absences, never()).delete(anyInt(), any());
        assert401(r);
    }
    @Test public void suppressionAbsenceIdentifiantNonNumeriqueRefusee() {
        SecureHttpServerRequest r = requete("abc", null, false, "A");
        absenceCtrl.delete(r);
        assert400(r);
        verifyZeroInteractions(absences);
    }

    // ── PUT /absences/follow ──
    @Test public void suiviHorsEtablissementRefuse() {
        absencesDe(false);
        SecureHttpServerRequest r = requete(null, "{\"absenceIds\":[7,8],\"followed\":true}", false, "A");
        absenceCtrl.followAbsence(r);
        verify(absences).absencesDansEtablissements(Arrays.asList(7L, 8L), Collections.singletonList("A"));
        verify(absences, never()).followAbsence(any(), any(), any());
        assert401(r);
    }
    @Test public void suiviDansSonEtablissementAccepte() {
        absencesDe(true);
        absenceCtrl.followAbsence(requete(null, "{\"absenceIds\":[7,8],\"followed\":true}", false, "A"));
        verify(absences).followAbsence(any(), any(), any());
    }

    // ── POST /absences/restore ──
    private static final String RESTORE = "{\"structure_id\":\"F\",\"start_at\":\"2026-01-01\",\"end_at\":\"2026-01-31\"}";
    @Test public void restaurationHorsPerimetreAdminLocalRefusee() {
        SecureHttpServerRequest r = requete(null, RESTORE, false, "A", "A");
        absenceCtrl.restoreAbsences(r);
        verify(absences, never()).restoreAbsences(any(), any(), any());
        assert401(r);
    }
    @Test public void restaurationDansPerimetreAdminLocalAcceptee() {
        when(absences.restoreAbsences(any(), any(), any())).thenReturn(Future.succeededFuture(new JsonObject()));
        absenceCtrl.restoreAbsences(requete(null, RESTORE.replace("\"F\"", "\"A\""), false, "A", "A"));
        verify(absences).restoreAbsences(eq("A"), any(), any());
    }
    @Test public void restaurationSuperAdminSansLimite() {
        when(absences.restoreAbsences(any(), any(), any())).thenReturn(Future.succeededFuture(new JsonObject()));
        absenceCtrl.restoreAbsences(requete(null, RESTORE, true, "A"));
        verify(absences).restoreAbsences(eq("F"), any(), any());
    }
    @Test public void restaurationRattacheSansEtreAdminLocalDeLEtablissementRefusee() {
        // rattaché à F mais administrateur local de A seulement
        SecureHttpServerRequest r = requete(null, RESTORE, false, "F", "A");
        absenceCtrl.restoreAbsences(r);
        verify(absences, never()).restoreAbsences(any(), any(), any());
        assert401(r);
    }

    // ── ActionController : POST / PUT / DELETE /action ──
    private static final String TYPE = "{\"structureId\":\"F\",\"label\":\"Appel\",\"abbreviation\":\"AP\"}";
    @Test public void creationTypeDActionHorsEtablissementRefusee() {
        SecureHttpServerRequest r = requete(null, TYPE, false, "A");
        actionCtrl.post(r);
        verify(actions, never()).create(any(), any());
        assert401(r);
    }
    @Test public void creationTypeDActionDansSonEtablissementAcceptee() {
        actionCtrl.post(requete(null, TYPE.replace("\"F\"", "\"A\""), false, "A"));
        verify(actions).create(any(), any());
    }
    @Test public void creationTypeDActionSuperAdminSansLimite() {
        actionCtrl.post(requete(null, TYPE, true, "A"));
        verify(actions).create(any(), any());
    }
    @Test public void creationTypeDActionSansEtablissementRefusee() {
        SecureHttpServerRequest r = requete(null, "{\"label\":\"Appel\",\"abbreviation\":\"AP\"}", false, "A");
        actionCtrl.post(r);
        assert400(r);
        verify(actions, never()).create(any(), any());
    }
    @Test public void modificationTypeDActionHorsEtablissementRefusee() {
        actionsDe(false);
        SecureHttpServerRequest r = requete(null, "{\"id\":3,\"label\":\"x\",\"abbreviation\":\"X\",\"hidden\":false}", false, "A");
        actionCtrl.put(r);
        verify(actions).actionsDansEtablissements(Collections.singletonList(3L), Collections.singletonList("A"));
        verify(actions, never()).put(any(), any());
        assert401(r);
    }
    @Test public void modificationTypeDActionDansSonEtablissementAcceptee() {
        actionsDe(true);
        actionCtrl.put(requete(null, "{\"id\":3,\"label\":\"x\",\"abbreviation\":\"X\",\"hidden\":false}", false, "A"));
        verify(actions).put(any(), any());
    }
    @Test public void modificationTypeDActionSansIdentifiantRefusee() {
        SecureHttpServerRequest r = requete(null, "{\"label\":\"x\",\"abbreviation\":\"X\",\"hidden\":false}", false, "A");
        actionCtrl.put(r);
        assert400(r);
        verify(actions, never()).put(any(), any());
    }
    @Test public void suppressionTypeDActionHorsEtablissementRefusee() {
        actionsDe(false);
        SecureHttpServerRequest r = requete("3", null, false, "A");
        actionCtrl.delete(r);
        verify(actions, never()).delete(anyInt(), any());
        assert401(r);
    }
    @Test public void suppressionTypeDActionDansSonEtablissementAcceptee() {
        actionsDe(true);
        actionCtrl.delete(requete("3", null, false, "A"));
        verify(actions).delete(eq(3), any());
    }
    @Test public void suppressionTypeDActionIdentifiantNonNumeriqueRefusee() {
        SecureHttpServerRequest r = requete("abc", null, false, "A");
        actionCtrl.delete(r);
        assert400(r);
        verifyZeroInteractions(actions);
    }

    // ── POST /events/actions : le type d'action doit être celui de l'établissement des évènements ──
    private static final String ACTION = "{\"eventId\":[7,8],\"actionId\":3,\"owner\":\"u1\",\"comment\":\"c\"}";
    @Test public void actionDUnAutreEtablissementRefusee() {
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.actionDansEtablissementDesEvenements(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete(null, ACTION, false, "A");
        eventCtrl.postAction(r);
        verify(events).actionDansEtablissementDesEvenements(3L, Arrays.asList(7L, 8L));
        verify(events, never()).createAction(any(), any());
        assert401(r);
    }
    @Test public void actionDeLEtablissementAcceptee() {
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.actionDansEtablissementDesEvenements(any(), any())).thenReturn(Future.succeededFuture(true));
        eventCtrl.postAction(requete(null, ACTION, false, "A"));
        verify(events).createAction(any(), any());
    }
    @Test public void actionSuperAdminAUnTypeDUnAutreEtablissementRefusee() {
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.actionDansEtablissementDesEvenements(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete(null, ACTION, true, "A");
        eventCtrl.postAction(r);
        verify(events, never()).createAction(any(), any());
        assert401(r);
    }
    @Test public void actionSansActionIdRefusee() {
        SecureHttpServerRequest r = requete(null, "{\"eventId\":[7],\"owner\":\"u1\"}", false, "A");
        eventCtrl.postAction(r);
        assert400(r);
        verify(events, never()).createAction(any(), any());
    }
    @Test public void actionIdNonNumeriqueRefusee() {
        SecureHttpServerRequest r = requete(null, "{\"eventId\":[7],\"actionId\":\"3\",\"owner\":\"u1\"}", false, "A");
        eventCtrl.postAction(r);
        assert400(r);
        verify(events, never()).actionDansEtablissementDesEvenements(any(), any());
        verify(events, never()).createAction(any(), any());
    }

    // ── assistant ──
    @Test public void assistantIdentifiantsNumeriques() {
        assertEquals(Arrays.asList(7L, 8L), fr.openent.presences.helper.EcrituresEtablissementHelper.idsNumeriques(new JsonArray().add(7).add(8L)));
        assertNull(fr.openent.presences.helper.EcrituresEtablissementHelper.idsNumeriques(new JsonArray().add("7")));
        assertNull(fr.openent.presences.helper.EcrituresEtablissementHelper.idsNumeriques(new JsonArray()));
        assertNull(fr.openent.presences.helper.EcrituresEtablissementHelper.idsNumeriques(null));
        assertNull(fr.openent.presences.helper.EcrituresEtablissementHelper.idsNumeriques(7));
        assertEquals(Long.valueOf(7), fr.openent.presences.helper.EcrituresEtablissementHelper.idNumerique("7"));
        assertNull(fr.openent.presences.helper.EcrituresEtablissementHelper.idNumerique("7a"));
        assertNull(fr.openent.presences.helper.EcrituresEtablissementHelper.idNumerique(null));
    }
    /** Sans session : usager null, refusé (401) sans interroger le service. */
    @Test public void usagerNullRefuse() {
        HttpServerRequest sous = mock(HttpServerRequest.class, RETURNS_DEEP_STUBS);
        SecureHttpServerRequest r = new SecureHttpServerRequest(sous);
        r.setSession(null);
        fr.openent.presences.helper.EcrituresEtablissementHelper.controler(null, r, "refus", st -> absences.absencesDansEtablissements(Collections.singletonList(7L), st),
                u -> fail("ne doit pas être appelé"));
        verify(sous.response()).setStatusCode(401);
        verifyZeroInteractions(absences);
    }

    // ── PUT /events/reason : élève et établissement du corps = ceux des évènements ──
    private static final String MOTIF = "{\"events\":[{\"id\":7}],\"reasonId\":3,\"student_id\":\"E2\",\"structure_id\":\"F\"}";
    @Test public void motifAvecEleveOuEtablissementDuCorpsEtrangerRefuse() {
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.evenementsDeLEleveDansEtablissement(any(), any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete(null, MOTIF, false, "A");
        eventCtrl.changeReasonEvents(r);
        verify(events).evenementsDeLEleveDansEtablissement(Collections.singletonList(7L), "E2", "F");
        verify(events, never()).changeReasonEvents(any(JsonObject.class), any(), any());
        assert401(r);
    }
    @Test public void motifAvecEleveEtEtablissementCoherentsAccepte() {
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.evenementsDeLEleveDansEtablissement(any(), any(), any())).thenReturn(Future.succeededFuture(true));
        eventCtrl.changeReasonEvents(requete(null, MOTIF, false, "A"));
        verify(events).changeReasonEvents(any(JsonObject.class), any(), any());
    }
    @Test public void motifSansMotifNeCreeAucuneAbsenceDoncSansControleEleve() {
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        eventCtrl.changeReasonEvents(requete(null, "{\"events\":[{\"id\":7}],\"reasonId\":-1}", false, "A"));
        verify(events, never()).evenementsDeLEleveDansEtablissement(any(), any(), any());
        verify(events).changeReasonEvents(any(JsonObject.class), any(), any());
    }

    // ── PUT /events/reason : corps de l'écran React (sans student_id ni structure_id) ──
    private static final String MOTIF_REACT = "{\"events\":[{\"id\":7}],\"reasonId\":3}";
    /** Se comporte comme la requête SQL : « permis » seulement si élève ET établissement sont donnés (null ne correspond à rien). */
    private void sqlEleveEtablissement() {
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(true));
        when(events.evenementsDeLEleveDansEtablissement(any(), any(), any())).thenAnswer(inv ->
                Future.succeededFuture(inv.getArgument(1) != null && inv.getArgument(2) != null));
    }
    private void evenementsDe(String[] eleves, String[] etablissements) {
        when(events.elevesEtEtablissementsDesEvenements(any())).thenReturn(Future.succeededFuture(new JsonObject()
                .put("students", new JsonArray(Arrays.asList(eleves))).put("structures", new JsonArray(Arrays.asList(etablissements)))));
    }
    private JsonObject corpsTransmis() {
        org.mockito.ArgumentCaptor<JsonObject> c = org.mockito.ArgumentCaptor.forClass(JsonObject.class);
        verify(events).changeReasonEvents(c.capture(), any(), any());
        return c.getValue();
    }
    @Test public void motifDuReactSansEleveNiEtablissementAccepteAvecValeursDeLaBase() {
        sqlEleveEtablissement();
        evenementsDe(new String[]{"E1"}, new String[]{"A"});
        SecureHttpServerRequest r = requete(null, MOTIF_REACT, false, "A");
        eventCtrl.changeReasonEvents(r);
        JsonObject transmis = corpsTransmis();
        assertEquals("E1", transmis.getString("student_id"));
        assertEquals("A", transmis.getString("structure_id"));
    }
    @Test public void motifSansEleveNiEtablissementIgnoreLesValeursDuCorpsPourLesAbsences() {
        // élève et établissement du corps forgés : comparés à la base (refus), jamais utilisés tels quels
        sqlEleveEtablissement();
        evenementsDe(new String[]{"E1"}, new String[]{"A"});
        SecureHttpServerRequest r = requete(null, "{\"events\":[{\"id\":7}],\"reasonId\":3,\"student_id\":\"E2\"}", false, "A");
        eventCtrl.changeReasonEvents(r);
        verify(events, never()).changeReasonEvents(any(JsonObject.class), any(), any());
        assert401(r);
    }
    @Test public void motifAvecEtablissementSeulIncoherentRefuse() {
        sqlEleveEtablissement();
        evenementsDe(new String[]{"E1"}, new String[]{"A"});
        SecureHttpServerRequest r = requete(null, "{\"events\":[{\"id\":7}],\"reasonId\":3,\"structure_id\":\"F\"}", false, "A");
        eventCtrl.changeReasonEvents(r);
        verify(events, never()).changeReasonEvents(any(JsonObject.class), any(), any());
        assert401(r);
    }
    @Test public void motifAvecEtablissementSeulCoherentAccepteEtEleveDeLaBase() {
        sqlEleveEtablissement();
        evenementsDe(new String[]{"E1"}, new String[]{"A"});
        eventCtrl.changeReasonEvents(requete(null, "{\"events\":[{\"id\":7}],\"reasonId\":3,\"structure_id\":\"A\"}", false, "A"));
        JsonObject transmis = corpsTransmis();
        assertEquals("E1", transmis.getString("student_id"));
        assertEquals("A", transmis.getString("structure_id"));
    }
    @Test public void motifSurPlusieursElevesSansCorpsPoseLeMotifSansAbsence() {
        // élève non unique : student_id null transmis → le service ne crée ni ne modifie d'absence
        sqlEleveEtablissement();
        evenementsDe(new String[]{"E1", "E2"}, new String[]{"A"});
        eventCtrl.changeReasonEvents(requete(null, "{\"events\":[{\"id\":7},{\"id\":8}],\"reasonId\":3}", false, "A"));
        JsonObject transmis = corpsTransmis();
        assertNull(transmis.getString("student_id"));
        assertEquals("A", transmis.getString("structure_id"));
    }
    @Test public void motifSurPlusieursElevesAvecEleveDuCorpsRefuse() {
        sqlEleveEtablissement();
        evenementsDe(new String[]{"E1", "E2"}, new String[]{"A"});
        SecureHttpServerRequest r = requete(null, "{\"events\":[{\"id\":7},{\"id\":8}],\"reasonId\":3,\"student_id\":\"E1\"}", false, "A");
        eventCtrl.changeReasonEvents(r);
        verify(events, never()).changeReasonEvents(any(JsonObject.class), any(), any());
        assert401(r);
    }
    @Test public void motifNullSansEleveNiEtablissementAccepteSansLecture() {
        sqlEleveEtablissement();
        eventCtrl.changeReasonEvents(requete(null, "{\"events\":[{\"id\":7}],\"reasonId\":null}", false, "A"));
        verify(events, never()).elevesEtEtablissementsDesEvenements(any());
        verify(events).changeReasonEvents(any(JsonObject.class), any(), any());
    }
    @Test public void motifEvenementDHorsEtablissementRefuseSansLireLaBase() {
        when(events.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(false));
        SecureHttpServerRequest r = requete(null, MOTIF_REACT, false, "A");
        eventCtrl.changeReasonEvents(r);
        verify(events, never()).elevesEtEtablissementsDesEvenements(any());
        verify(events, never()).changeReasonEvents(any(JsonObject.class), any(), any());
        assert401(r);
    }
}
