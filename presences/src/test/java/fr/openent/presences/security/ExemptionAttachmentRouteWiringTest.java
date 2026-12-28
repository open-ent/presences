package fr.openent.presences.security;

import fr.openent.presences.controller.ExemptionController;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Branchement des deux routes du document joint des dispenses, tel que le framework le lit : déposer exige le droit de gestion
 * des dispenses, ouvrir exige le filtre du document (droit registre/dispenses + établissement). Une route sans @SecuredAction de
 * type ressource n'exécuterait jamais son filtre.
 */
public class ExemptionAttachmentRouteWiringTest {
    private static final String CTRL = ExemptionController.class.getName();

    @Test public void depotRouteDeTypeRessourceAvecLeDroitDeGestion() throws Exception {
        RouteWiring depot = new RouteWiring(CTRL, "POST", "/exemptions/attachments");
        assertNotNull(depot.action());
        assertEquals("RESOURCE", depot.action().getString("type"));
        assertEquals(ManageExemptionRight.class.getName(), depot.filtre());
    }

    @Test public void lectureRouteDeTypeRessourceAvecLeFiltreDuDocument() throws Exception {
        RouteWiring lecture = new RouteWiring(CTRL, "GET", "/exemptions/attachments/:fileId");
        assertNotNull(lecture.action());
        assertEquals("RESOURCE", lecture.action().getString("type"));
        assertEquals(ExemptionAttachmentViewRight.class.getName(), lecture.filtre());
    }

    /** Le dépôt n'est pas confondu avec la création de dispense (POST /exemptions, droit workflow). */
    @Test public void creationDeDispenseResteEnWorkflow() throws Exception {
        assertEquals("WORKFLOW", new RouteWiring(CTRL, "POST", "/exemptions").action().getString("type"));
    }
}
