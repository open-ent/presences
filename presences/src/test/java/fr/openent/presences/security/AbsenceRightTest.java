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

public class AbsenceRightTest {

    private static UserInfos teacher(List<String> structures, boolean withRight) {
        UserInfos user = new UserInfos();
        user.setStructures(structures);
        user.setAuthorizedActions(withRight
                ? Collections.singletonList(action(WorkflowActions.CALENDAR_VIEW.toString()))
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

    private static boolean run(String structureId, String structure, UserInfos user) {
        HttpServerRequest request = mock(HttpServerRequest.class);
        when(request.getParam(Field.STRUCTUREID)).thenReturn(structureId);
        when(request.getParam(Field.STRUCTURE)).thenReturn(structure);
        AtomicReference<Boolean> result = new AtomicReference<>();
        new AbsenceRight().authorize(request, null, user, result::set);
        return result.get();
    }

    @Test public void structureIdSeulAutorise() { assertTrue(run("A", null, teacher(Arrays.asList("A"), true))); }
    @Test public void structureSeulAutorise() { assertTrue(run(null, "A", teacher(Arrays.asList("A"), true))); }
    @Test public void lesDeuxIdentiquesAutorise() { assertTrue(run("A", "A", teacher(Arrays.asList("A"), true))); }
    @Test public void aucunDesDeuxRefuse() { assertFalse(run(null, null, teacher(Arrays.asList("A"), true))); }
    @Test public void etablissementEtrangerRefuse() { assertFalse(run("B", null, teacher(Arrays.asList("A"), true))); }
    @Test public void etablissementEtrangerParStructureRefuse() { assertFalse(run(null, "B", teacher(Arrays.asList("A"), true))); }
    @Test public void sansDroitRefuseMemeDansSonEtablissement() { assertFalse(run("A", null, teacher(Arrays.asList("A"), false))); }
    @Test public void contournementDeuxNomsDivergentsRefuse() {
        // structureId=propre & structure=étranger : le traitement lirait l'étranger.
        assertFalse(run("A", "B", teacher(Arrays.asList("A"), true)));
        assertFalse(run("B", "A", teacher(Arrays.asList("A"), true)));
    }
    @Test public void resolveVideTraiteCommeAbsent() {
        assertNull(StructureParam.resolve("", ""));
        assertEquals("A", StructureParam.resolve("", "A"));
    }
}
