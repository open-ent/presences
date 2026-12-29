package fr.openent.incidents.helper;

import fr.openent.incidents.Incidents;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.DefaultFunctions;
import org.entcore.common.user.UserInfos;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

public class SummonsAccessHelperTest {

    private static UserInfos user(String id, String type, String structure, String... rights) {
        UserInfos user = new UserInfos();
        user.setUserId(id);
        user.setType(type);
        user.setStructures(Collections.singletonList(structure));
        user.setAuthorizedActions(Arrays.stream(rights).map(right -> {
            UserInfos.Action action = new UserInfos.Action();
            action.setDisplayName(right);
            return action;
        }).collect(Collectors.toList()));
        return user;
    }

    private static JsonObject summons(String structure, String student, String convener) {
        return new JsonObject().put("structure_id", structure).put("student_id", student).put("convener_id", convener);
    }

    @Test
    public void gestionReserveeAuPersonnelHabiliteDeLEtablissement() {
        assertTrue(SummonsAccessHelper.canManage(user("p", "Personnel", "A", Incidents.PUNISHMENT_CREATE), "A"));
        assertTrue(SummonsAccessHelper.canManage(user("p", "Personnel", "A", Incidents.SANCTION_CREATE), "A"));
        assertFalse(SummonsAccessHelper.canManage(user("p", "Personnel", "A", Incidents.PUNISHMENT_CREATE), "B"));
        assertFalse(SummonsAccessHelper.canManage(user("p", "Personnel", "A"), "A"));
        assertFalse(SummonsAccessHelper.canManage(user("p", "Personnel", "A", Incidents.PUNISHMENT_CREATE), (String) null));
        // Un parent ou un élève à qui le droit aurait été donné par erreur reste refusé
        assertFalse(SummonsAccessHelper.canManage(user("r", "Relative", "A", Incidents.PUNISHMENT_CREATE), "A"));
        assertFalse(SummonsAccessHelper.canManage(user("e", "Student", "A", Incidents.PUNISHMENT_CREATE), "A"));
    }

    @Test
    public void superAdministrateurSansRoleNeConvoquePas() {
        UserInfos admin = user("s", "Personnel", "A");
        admin.setFunctions(Collections.singletonMap(DefaultFunctions.SUPER_ADMIN, new UserInfos.Function()));
        assertFalse(SummonsAccessHelper.canManage(admin, "A"));
    }

    @Test
    public void convocationDUnCollegue() {
        UserInfos teacher = user("t", "Teacher", "A", Incidents.PUNISHMENT_CREATE, Incidents.PUNISHMENTS_VIEW);
        assertTrue(SummonsAccessHelper.canManage(teacher, summons("A", "e1", "t")));
        assertFalse(SummonsAccessHelper.canManage(teacher, summons("A", "e1", "autre")));
        UserInfos cpe = user("c", "Personnel", "A", Incidents.PUNISHMENT_CREATE, Incidents.PUNISHMENTS_VIEW, Incidents.SANCTIONS_VIEW);
        assertTrue(SummonsAccessHelper.canManage(cpe, summons("A", "e1", "autre")));
        assertFalse(SummonsAccessHelper.canManage(cpe, summons("B", "e1", "c")));
        assertFalse(SummonsAccessHelper.canManage(cpe, (JsonObject) null));
    }

    @Test
    public void famille() {
        UserInfos student = user("e1", "Student", "A");
        assertTrue(SummonsAccessHelper.canReadAsFamily(student, summons("A", "e1", "c")));
        assertFalse(SummonsAccessHelper.canReadAsFamily(student, summons("A", "e2", "c")));

        UserInfos parent = user("r", "Relative", "A", Incidents.STUDENT_EVENTS_VIEW);
        parent.setChildrenIds(Arrays.asList("e1", "e3"));
        assertTrue(SummonsAccessHelper.canReadAsFamily(parent, summons("A", "e3", "c")));
        assertFalse(SummonsAccessHelper.canReadAsFamily(parent, summons("A", "e2", "c")));

        UserInfos parentWithoutRight = user("r", "Relative", "A");
        parentWithoutRight.setChildrenIds(Collections.singletonList("e1"));
        assertFalse(SummonsAccessHelper.canReadAsFamily(parentWithoutRight, summons("A", "e1", "c")));
        assertFalse(SummonsAccessHelper.canOpenFamilyView(user("t", "Teacher", "A", Incidents.STUDENT_EVENTS_VIEW)));
    }

    @Test
    public void enseignantLimiteASesClasses() {
        assertTrue(SummonsAccessHelper.limitedToOwnClasses(user("t", "Teacher", "A", "presences.search.restricted")));
        assertFalse(SummonsAccessHelper.limitedToOwnClasses(user("t", "Teacher", "A", "presences.search", "presences.search.restricted")));
        assertFalse(SummonsAccessHelper.limitedToOwnClasses(user("c", "Personnel", "A", "presences.search.restricted")));
    }
}
