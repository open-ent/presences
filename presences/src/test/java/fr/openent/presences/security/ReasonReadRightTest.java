package fr.openent.presences.security;

import fr.openent.presences.core.constants.Field;
import fr.openent.presences.enums.WorkflowActions;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.user.DefaultFunctions;
import org.entcore.common.user.UserInfos;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ReasonReadRightTest {

    private static UserInfos user(List<String> structures, WorkflowActions... rights) {
        UserInfos user = new UserInfos();
        user.setStructures(structures);
        List<UserInfos.Action> actions = new ArrayList<>();
        for (WorkflowActions right : rights) {
            UserInfos.Action a = new UserInfos.Action();
            a.setDisplayName(right.toString());
            a.setName(right.toString());
            a.setType("WORKFLOW");
            actions.add(a);
        }
        user.setAuthorizedActions(actions);
        return user;
    }

    private static boolean run(String structureId, String structure, UserInfos user) {
        HttpServerRequest request = mock(HttpServerRequest.class);
        when(request.getParam(Field.STRUCTUREID)).thenReturn(structureId);
        when(request.getParam(Field.STRUCTURE)).thenReturn(structure);
        AtomicReference<Boolean> result = new AtomicReference<>();
        new ReasonReadRight().authorize(request, null, user, result::set);
        return result.get();
    }

    @Test public void gestionnaireAutoriseDansSonEtablissement() {
        assertTrue(run("A", null, user(Arrays.asList("A"), WorkflowActions.MANAGE)));
    }
    @Test public void gestionnaireRefuseDansUnAutreEtablissement() {
        // mesuré en local : chef d'établissement de A, /presences/reasons?structureId=B
        assertFalse(run("B", null, user(Arrays.asList("A"), WorkflowActions.MANAGE)));
    }
    @Test public void gestionnaireRefuseSiNomsDivergents() {
        assertFalse(run("A", "B", user(Arrays.asList("A"), WorkflowActions.MANAGE)));
        assertFalse(run("B", "A", user(Arrays.asList("A"), WorkflowActions.MANAGE)));
    }
    @Test public void gestionnaireSansEtablissementDemandeRefuse() {
        assertFalse(run(null, null, user(Arrays.asList("A"), WorkflowActions.MANAGE)));
    }
    @Test public void gestionnaireMultiEtablissementsAutoriseSurChacun() {
        UserInfos multi = user(Arrays.asList("A", "B"), WorkflowActions.MANAGE);
        assertTrue(run("A", null, multi));
        assertTrue(run("B", null, multi));
        assertFalse(run("C", null, multi));
    }
    @Test public void droitAbsenceInchangeDansSonEtablissementEtRefuseAilleurs() {
        UserInfos teacher = user(Arrays.asList("A"), WorkflowActions.CALENDAR_VIEW);
        assertTrue(run("A", null, teacher));
        assertFalse(run("B", null, teacher));
    }
    @Test public void sansAucunDroitRefuse() {
        assertFalse(run("A", null, user(Arrays.asList("A"))));
    }
    @Test public void superAdminConserveSonAccesATousLesEtablissements() {
        UserInfos admc = user(Collections.emptyList());
        admc.setFunctions(Collections.singletonMap(DefaultFunctions.SUPER_ADMIN, new UserInfos.Function()));
        assertTrue(run("Z", null, admc));
    }
}
