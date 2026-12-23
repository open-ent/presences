package fr.openent.presences.security;

import fr.openent.presences.controller.AbsenceController;
import fr.openent.presences.controller.events.EventController;
import fr.openent.presences.enums.WorkflowActions;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.*;

/**
 * Branchement réel (AbstractActionFilter) de POST /absence et GET /events/:id/actions. Exemple : un élève sans le droit
 * « presences.event.create » ne doit pas créer une absence ; un titulaire du droit de A ne doit pas en créer dans F.
 */
public class EvenementsDroitsRouteWiringTest {
    private static final String ABS = AbsenceController.class.getName();
    private static final String EVT = EventController.class.getName();
    private static final String CREATE = WorkflowActions.CREATE_EVENT.toString();
    private static final String ACTION = WorkflowActions.CREATE_ACTION.toString();

    private final RouteWiring absence = new RouteWiring(ABS, "POST", "/absence");
    private final RouteWiring actions = new RouteWiring(EVT, "GET", "/events/:id/actions");

    // ── POST /absence ──
    @Test public void absenceRouteDeTypeRessourceAvecLeFiltre() throws Exception {
        assertNotNull("route sans @SecuredAction : son filtre n'est jamais exécuté", absence.action());
        assertEquals("RESOURCE", absence.action().getString("type"));
        assertEquals(CreateEventRight.class.getName(), absence.filtre());
    }
    private boolean creer(boolean droit) throws Exception {
        return absence.requete(Collections.emptyMap(), "{\"structure_id\":\"A\",\"student_id\":\"e1\"}", "A",
                droit ? new String[]{CREATE} : new String[0]);
    }
    @Test public void absenceSansLeDroitRefuseMemeDansSonEtablissement() throws Exception { assertFalse(creer(false)); }
    @Test public void absenceAvecLeDroitAccepte() throws Exception { assertTrue(creer(true)); }

    /** Le droit presences.event.create reste déclaré en workflow (par POST /events), nom technique inchangé. */
    @Test public void droitCreationEvenementResteDeclareEnWorkflow() throws Exception {
        JsonObject decl = RouteWiring.action(EVT, EVT + "|postEvent");
        assertNotNull(decl);
        assertEquals("WORKFLOW", decl.getString("type"));
        assertEquals(CREATE, decl.getString("displayName"));
    }

    // ── GET /events/:id/actions ──
    @Test public void actionsRouteDeTypeRessource() throws Exception {
        assertEquals("RESOURCE", actions.action().getString("type"));
        assertEquals(ActionRight.class.getName(), actions.filtre());
    }
    /** Le droit presences.action.create reste déclaré en workflow, sous son nom technique historique « EventController|get ». */
    @Test public void droitActionResteDeclareEnWorkflowSousSonNomTechnique() throws Exception {
        JsonObject decl = RouteWiring.action(EVT, EVT + "|get");
        assertNotNull("le droit presences.action.create a disparu de l'inventaire", decl);
        assertEquals("WORKFLOW", decl.getString("type"));
        assertEquals(ACTION, decl.getString("displayName"));
        assertNotEquals("get", actions.methodeDeLaRoute());
    }
    @Test public void actionsSansLeDroitRefuse() throws Exception {
        assertFalse(actions.requete(Collections.singletonMap("id", "1"), null, "A"));
    }
    @Test public void actionsAvecLeDroitAccepte() throws Exception {
        assertTrue(actions.requete(Collections.singletonMap("id", "1"), null, "A", ACTION));
    }
}
