package fr.openent.presences.security;

import fr.openent.presences.Presences;
import org.entcore.common.user.UserInfos;
import org.junit.Assert;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

public class RegisterSheetRightTest {

    private UserInfos user(String actionName, String... structures) {
        UserInfos user = new UserInfos();
        UserInfos.Action action = new UserInfos.Action();
        action.setDisplayName(actionName);
        user.setAuthorizedActions(Collections.singletonList(action));
        user.setStructures(java.util.Arrays.asList(structures));
        return user;
    }

    private Boolean authorize(UserInfos user) {
        final Boolean[] result = new Boolean[1];
        new RegisterSheetRight().authorize(null, null, user, b -> result[0] = b);
        return result[0];
    }

    @Test
    public void autoriseAvecDroitDeLectureDesAppels() {
        Assert.assertTrue(authorize(user(Presences.READ_REGISTER, "s1")));
    }

    @Test
    public void refuseSansDroitDeLectureDesAppels() {
        Assert.assertFalse(authorize(user("presences.autre.droit", "s1")));
    }

    @Test
    public void refuseUnAutreEtablissement() {
        UserInfos u = user(Presences.READ_REGISTER, "s1");
        Assert.assertTrue(RegisterSheetRight.canSeeStructure(u, "s1"));
        Assert.assertFalse(RegisterSheetRight.canSeeStructure(u, "s2"));
        Assert.assertFalse(RegisterSheetRight.canSeeStructure(u, null));
    }
}
