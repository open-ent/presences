package fr.openent.presences.security;

import fr.openent.presences.core.constants.Field;
import fr.openent.presences.enums.WorkflowActions;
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

public class CourseExportRightTest {

    private static UserInfos user(List<String> structures, boolean withRight) {
        UserInfos user = new UserInfos();
        user.setStructures(structures);
        UserInfos.Action action = new UserInfos.Action();
        action.setDisplayName(WorkflowActions.EXPORT.toString());
        action.setName(WorkflowActions.EXPORT.toString());
        action.setType("WORKFLOW");
        user.setAuthorizedActions(withRight ? Collections.singletonList(action) : Collections.emptyList());
        return user;
    }

    private static boolean run(String structureId, String structure, UserInfos user) {
        HttpServerRequest request = mock(HttpServerRequest.class);
        when(request.getParam(Field.STRUCTUREID)).thenReturn(structureId);
        when(request.getParam(Field.STRUCTURE)).thenReturn(structure);
        AtomicReference<Boolean> result = new AtomicReference<>();
        new CourseExportRight().authorize(request, null, user, result::set);
        return result.get();
    }

    // GET /courses/export?structure=A : « structure » est le paramètre réellement traité
    @Test public void structureSeulAutorise() { assertTrue(run(null, "A", user(Arrays.asList("A"), true))); }
    @Test public void lesDeuxIdentiquesAutorise() { assertTrue(run("A", "A", user(Arrays.asList("A"), true))); }
    @Test public void aucunDesDeuxRefuse() { assertFalse(run(null, null, user(Arrays.asList("A"), true))); }
    @Test public void etablissementEtrangerRefuse() {
        // exemple : un gestionnaire de A demande /courses/export?structure=B
        assertFalse(run(null, "B", user(Arrays.asList("A"), true)));
    }
    @Test public void sansDroitExportRefuseDansSonEtablissement() { assertFalse(run(null, "A", user(Arrays.asList("A"), false))); }
    @Test public void contournementDeuxNomsDivergentsRefuse() {
        assertFalse(run("A", "B", user(Arrays.asList("A"), true)));
        assertFalse(run("B", "A", user(Arrays.asList("A"), true)));
    }
    @Test public void utilisateurMultiEtablissementsAutoriseSurChacun() {
        UserInfos multi = user(Arrays.asList("A", "B"), true);
        assertTrue(run(null, "A", multi));
        assertTrue(run(null, "B", multi));
        assertFalse(run(null, "C", multi));
    }
    @Test public void superAdminConserveSonAccesATousLesEtablissements() {
        UserInfos admc = user(Collections.emptyList(), false);
        admc.setFunctions(Collections.singletonMap(DefaultFunctions.SUPER_ADMIN, new UserInfos.Function()));
        assertTrue(run(null, "Z", admc));
    }
}
