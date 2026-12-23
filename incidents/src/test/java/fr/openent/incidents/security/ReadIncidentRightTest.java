package fr.openent.incidents.security;

import fr.openent.incidents.enums.WorkflowActions;
import fr.openent.presences.core.constants.Field;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.user.DefaultFunctions;
import org.entcore.common.user.UserInfos;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ReadIncidentRightTest {

    private static UserInfos user(List<String> structures, boolean withRight) {
        UserInfos user = new UserInfos();
        user.setStructures(structures);
        UserInfos.Action action = new UserInfos.Action();
        action.setDisplayName(WorkflowActions.READ_INCIDENT.toString());
        action.setName(WorkflowActions.READ_INCIDENT.toString());
        action.setType("WORKFLOW");
        user.setAuthorizedActions(withRight ? Collections.singletonList(action) : Collections.emptyList());
        return user;
    }

    private static boolean run(String structureId, String structure_id, UserInfos user) {
        HttpServerRequest request = mock(HttpServerRequest.class);
        when(request.getParam(Field.STRUCTUREID)).thenReturn(structureId);
        when(request.getParam(Field.STRUCTURE_ID)).thenReturn(structure_id);
        AtomicReference<Boolean> result = new AtomicReference<>();
        new ReadIncidentRight().authorize(request, null, user, result::set);
        return result.get();
    }

    @Test public void structureIdSeulAutorise() { assertTrue(run("A", null, user(Arrays.asList("A"), true))); }
    // GET /punishments/type n'envoie que « structure_id »
    @Test public void structureUnderscoreIdSeulAutorise() { assertTrue(run(null, "A", user(Arrays.asList("A"), true))); }
    @Test public void lesDeuxIdentiquesAutorise() { assertTrue(run("A", "A", user(Arrays.asList("A"), true))); }
    @Test public void aucunDesDeuxRefuse() { assertFalse(run(null, null, user(Arrays.asList("A"), true))); }
    @Test public void etablissementEtrangerRefuse() { assertFalse(run("B", null, user(Arrays.asList("A"), true))); }
    @Test public void etablissementEtrangerParUnderscoreRefuse() { assertFalse(run(null, "B", user(Arrays.asList("A"), true))); }
    @Test public void sansDroitRefuseDansSonEtablissement() { assertFalse(run("A", null, user(Arrays.asList("A"), false))); }

    @Test public void contournementDeuxNomsDivergentsRefuse() {
        // ?structureId=A (propre) & structure_id=B (étranger) : GET /punishments/type traite B.
        assertFalse(run("A", "B", user(Arrays.asList("A"), true)));
        assertFalse(run("B", "A", user(Arrays.asList("A"), true)));
    }

    @Test public void utilisateurMultiEtablissementsAutoriseSurChacun() {
        UserInfos multi = user(Arrays.asList("A", "B"), true);
        assertTrue(run("A", null, multi));
        assertTrue(run(null, "B", multi));
        assertTrue(run("B", "B", multi));
        assertFalse(run("A", "C", multi));
    }

    @Test public void superAdminConserveSonAccesATousLesEtablissements() {
        UserInfos admc = user(Collections.emptyList(), false);
        admc.setFunctions(Collections.singletonMap(DefaultFunctions.SUPER_ADMIN, new UserInfos.Function()));
        assertTrue(run("Z", null, admc));
        assertTrue(run("Z", "Z", admc));
    }
}
