package fr.openent.presences.common.helper;

import org.entcore.common.user.UserInfos;

import java.util.List;

public class WorkflowHelper {

    private WorkflowHelper() {
    }

    /** Le super-administrateur n'est rattaché à aucun établissement et n'a aucun rôle : il a tous les droits, sur tous les établissements. */
    public static boolean isSuperAdmin(UserInfos user) {
        return user != null && user.getFunctions() != null && user.getFunctions().containsKey(org.entcore.common.user.DefaultFunctions.SUPER_ADMIN);
    }

    /** Vrai si l'usager est rattaché à l'établissement, ou s'il est super-administrateur (qui accède à tous). */
    public static boolean hasStructure(UserInfos user, String structureId) {
        return isSuperAdmin(user) || (user != null && user.getStructures() != null && user.getStructures().contains(structureId));
    }

    public static boolean hasRight(UserInfos user, String action) {
        if (isSuperAdmin(user)) {
            return true;
        }
        List<UserInfos.Action> actions = user.getAuthorizedActions();
        for (UserInfos.Action userAction : actions) {
            if (action.equals(userAction.getDisplayName())) {
                return true;
            }
        }
        return false;
    }
}
