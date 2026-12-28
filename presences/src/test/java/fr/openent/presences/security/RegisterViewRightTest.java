package fr.openent.presences.security;

import fr.openent.presences.common.security.StructureParam;
import fr.openent.presences.core.constants.Field;
import fr.openent.presences.enums.WorkflowActions;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.user.UserInfos;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Le contrôle de RegisterViewRight doit porter sur l'établissement que le traitement lira :
 * GET /courses lit « structure », GET /structures/:structureId/registers/forgotten lit « structureId ».
 */
public class RegisterViewRightTest {

    private static UserInfos teacher(List<String> structures, boolean withRight) {
        UserInfos user = new UserInfos();
        user.setStructures(structures);
        user.setAuthorizedActions(withRight
                ? Collections.singletonList(action(WorkflowActions.READ_REGISTER.toString()))
                : Collections.emptyList());
        return user;
    }

    private static UserInfos.Action action(String name) {
        UserInfos.Action a = new UserInfos.Action();
        a.setDisplayName(name);
        a.setName(name);
        a.setType("WORKFLOW");
        return a;
    }

    private static boolean run(String structureId, String structureUnderscore, String structure, UserInfos user) {
        HttpServerRequest request = mock(HttpServerRequest.class);
        when(request.getParam(Field.STRUCTUREID)).thenReturn(structureId);
        when(request.getParam(Field.STRUCTURE_ID)).thenReturn(structureUnderscore);
        when(request.getParam(Field.STRUCTURE)).thenReturn(structure);
        AtomicReference<Boolean> result = new AtomicReference<>();
        new RegisterViewRight().authorize(request, null, user, result::set);
        return result.get();
    }

    private static final UserInfos DANS_A = teacher(Arrays.asList("A"), true);

    @Test public void structureSeulAutorise() { assertTrue(run(null, null, "A", DANS_A)); }
    @Test public void structureIdSeulAutorise() { assertTrue(run("A", null, null, DANS_A)); }
    @Test public void lesDeuxIdentiquesAutorise() { assertTrue(run("A", null, "A", DANS_A)); }
    @Test public void etablissementEtrangerRefuse() { assertFalse(run(null, null, "B", DANS_A)); }
    @Test public void sansDroitRefuse() { assertFalse(run(null, null, "A", teacher(Arrays.asList("A"), false))); }

    @Test public void contournementStructureIdPropreStructureEtrangerRefuse() {
        // /courses?structureId=A&structure=B : contrôle sur A, traitement sur B.
        assertFalse(run("A", null, "B", DANS_A));
        assertFalse(run("B", null, "A", DANS_A));
    }

    @Test public void contournementStructureUnderscorePropreStructureEtrangerRefuse() {
        // /courses?structure_id=A&structure=B : structure_id n'est lu par aucun traitement de ces routes,
        // il ne doit pas servir à décider du droit.
        assertFalse(run(null, "A", "B", DANS_A));
    }

    @Test public void structureUnderscoreSeulNEstPasAccepte() {
        // Aucun appelant (front, autres modules) n'envoie structure_id vers ces routes : refus faute d'établissement lisible.
        assertFalse(run(null, "A", null, DANS_A));
    }
}
