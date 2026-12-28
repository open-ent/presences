package fr.openent.presences.security;

import fr.openent.presences.controller.events.EventController;
import fr.openent.presences.controller.events.LatenessEventController;
import fr.openent.presences.service.CommonPresencesServiceFactory;
import fr.openent.presences.service.EventService;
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
import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Écritures sur des évènements désignés par identifiant (suppression, mise à jour, changement de motif, régularisation, création
 * d'action) : l'évènement doit appartenir à un établissement de l'usager (event.register_id → register.structure_id).
 * Exemple : usager de A, évènement 7 du registre de F → refus 401 et aucune écriture ; super-administrateur → sans limite.
 */
public class EcrituresEvenementsEtablissementTest {
    private EventService service;
    private EventController controleur;
    private LatenessEventController retards;

    @Before public void prepare() {
        service = mock(EventService.class);
        CommonPresencesServiceFactory f = mock(CommonPresencesServiceFactory.class);
        when(f.eventService()).thenReturn(service);
        controleur = new EventController(f);
        retards = new LatenessEventController(f);
        // Le motif est de l'établissement : contrôlé à part dans EcrituresMotifsEleveOwnerTest.
        when(service.motifDesEtablissementsDesEvenements(any(), any())).thenReturn(Future.succeededFuture(true));
    }

    // ── requête de périmètre ──
    @Test public void requeteLimiteAuxEtablissementsViaLeRegistre() {
        JsonObject st = DefaultEventService.perimetreStatement(Arrays.asList(7L, 8L), Arrays.asList("A", "B"));
        String q = st.getString("statement").replace(" ", "");
        assertTrue(q, q.contains(".registerasrON(r.id=e.register_id)"));
        assertTrue(q, q.contains("FILTER(WHEREr.structure_idIN(?,?))"));
        assertTrue(q, q.contains("e.idIN(?,?)"));
        assertEquals(Arrays.asList("A", "B", 7L, 8L), st.getJsonArray("values").getList());
    }
    @Test public void requeteSansEtablissementRienDePermis() {
        String q = DefaultEventService.perimetreStatement(Collections.singletonList(7L), Collections.emptyList()).getString("statement");
        assertTrue(q, q.contains("FILTER (WHERE FALSE)"));
    }

    // ── session et requêtes ──
    private static SecureHttpServerRequest requete(String id, String corps, boolean superAdmin, String structure) {
        HttpServerRequest sous = mock(HttpServerRequest.class, RETURNS_DEEP_STUBS);
        when(sous.getParam("id")).thenReturn(id);
        if (corps != null) {
            doAnswer(inv -> { ((Handler<Buffer>) inv.getArgument(0)).handle(Buffer.buffer(corps)); return sous; })
                    .when(sous).bodyHandler(any());
        }
        JsonObject session = new JsonObject().put("userId", "u1")
                .put("structures", new JsonArray().add(structure))
                .put("authorizedActions", new JsonArray())
                .put("functions", superAdmin ? new JsonObject().put("SUPER_ADMIN", new JsonObject()) : new JsonObject());
        SecureHttpServerRequest r = new SecureHttpServerRequest(sous);
        r.setSession(session);
        return r;
    }
    private static void assert401(SecureHttpServerRequest r) { verify(sousDe(r).response()).setStatusCode(401); }
    private static HttpServerRequest sousDe(SecureHttpServerRequest r) {
        try {
            java.lang.reflect.Field f = SecureHttpServerRequest.class.getDeclaredField("request");
            f.setAccessible(true);
            return (HttpServerRequest) f.get(r);
        } catch (Exception e) { throw new AssertionError(e); }
    }
    private void evenementsDe(boolean permis) {
        when(service.evenementsDansEtablissements(any(), any())).thenReturn(Future.succeededFuture(permis));
    }

    /** Sans session le service de session renvoie un usager null : refus, sans interroger la base. */
    @Test public void usagerNullRefuse() throws Exception {
        assertFalse(fr.openent.presences.helper.EvenementsEtablissementHelper.autorise(null, Collections.singletonList(7L), service)
                .result());
        verifyZeroInteractions(service);
    }

    // ── DELETE /events/:id ──
    @Test public void suppressionHorsEtablissementRefusee() {
        evenementsDe(false);
        SecureHttpServerRequest r = requete("7", null, false, "A");
        controleur.deleteEvent(r);
        verify(service).evenementsDansEtablissements(Collections.singletonList(7L), Collections.singletonList("A"));
        verify(service, never()).delete(anyInt(), any());
        assert401(r);
    }
    @Test public void suppressionDansSonEtablissementAcceptee() {
        evenementsDe(true);
        controleur.deleteEvent(requete("7", null, false, "A"));
        verify(service).delete(eq(7), any());
    }
    @Test public void suppressionSuperAdminSansLimite() {
        evenementsDe(true);
        controleur.deleteEvent(requete("7", null, true, "A"));
        verify(service).evenementsDansEtablissements(Collections.singletonList(7L), null);
        verify(service).delete(eq(7), any());
    }
    @Test public void suppressionIdentifiantNonNumeriqueRefuse() {
        SecureHttpServerRequest r = requete("abc", null, false, "A");
        controleur.deleteEvent(r);
        verify(service, never()).delete(anyInt(), any());
        verify(sousDe(r).response()).setStatusCode(400);
    }

    // ── PUT /events/reason et /events/regularized ──
    private static final String EVENTS = "{\"events\":[{\"id\":7},{\"id\":8}],\"reasonId\":3,\"regularized\":true}";
    @Test public void motifHorsEtablissementRefuse() {
        evenementsDe(false);
        SecureHttpServerRequest r = requete(null, EVENTS, false, "A");
        controleur.changeReasonEvents(r);
        verify(service).evenementsDansEtablissements(Arrays.asList(7L, 8L), Collections.singletonList("A"));
        verify(service, never()).changeReasonEvents(any(JsonObject.class), any(), any());
        assert401(r);
    }
    @Test public void motifDansSonEtablissementAccepte() {
        evenementsDe(true);
        // corps sans student_id ni structure_id (écran React) : élève et établissement lus en base
        when(service.elevesEtEtablissementsDesEvenements(any())).thenReturn(Future.succeededFuture(new JsonObject()
                .put("students", new io.vertx.core.json.JsonArray().add("E1")).put("structures", new io.vertx.core.json.JsonArray().add("A"))));
        controleur.changeReasonEvents(requete(null, EVENTS, false, "A"));
        verify(service).changeReasonEvents(any(JsonObject.class), any(), any());
    }
    @Test public void regularisationHorsEtablissementRefusee() {
        evenementsDe(false);
        SecureHttpServerRequest r = requete(null, EVENTS, false, "A");
        controleur.regularizedEvents(r);
        verify(service, never()).changeRegularizedEvents(any(), any(), any());
        assert401(r);
    }
    @Test public void regularisationDansSonEtablissementAcceptee() {
        evenementsDe(true);
        controleur.regularizedEvents(requete(null, EVENTS, false, "A"));
        verify(service).changeRegularizedEvents(any(), any(), any());
    }
    @Test public void motifSansEvenementsRefuse() {
        SecureHttpServerRequest r = requete(null, "{\"reasonId\":3}", false, "A");
        controleur.changeReasonEvents(r);
        verify(service, never()).changeReasonEvents(any(JsonObject.class), any(), any());
        verify(sousDe(r).response()).setStatusCode(400);
    }

    // ── POST /events/actions ──
    private static final String ACTION = "{\"eventId\":[7,8],\"actionId\":1,\"owner\":\"u1\",\"comment\":\"c\"}";
    @Test public void creationActionHorsEtablissementRefusee() {
        evenementsDe(false);
        SecureHttpServerRequest r = requete(null, ACTION, false, "A");
        controleur.postAction(r);
        verify(service).evenementsDansEtablissements(Arrays.asList(7L, 8L), Collections.singletonList("A"));
        verify(service, never()).createAction(any(), any());
        assert401(r);
    }
    @Test public void creationActionDansSonEtablissementAcceptee() {
        evenementsDe(true);
        when(service.actionDansEtablissementDesEvenements(any(), any())).thenReturn(Future.succeededFuture(true));
        controleur.postAction(requete(null, ACTION, false, "A"));
        verify(service).createAction(any(), any());
    }
    @Test public void creationActionSansEvenementRefusee() {
        SecureHttpServerRequest r = requete(null, "{\"actionId\":1,\"owner\":\"u1\"}", false, "A");
        controleur.postAction(r);
        verify(service, never()).createAction(any(), any());
        verify(sousDe(r).response()).setStatusCode(400);
    }
}
