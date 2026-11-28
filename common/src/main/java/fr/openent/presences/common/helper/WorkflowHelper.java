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
        return isSuperAdmin(user) || hasStructureStrict(user, structureId);
    }

    /** Vrai seulement si l'usager est réellement rattaché à l'établissement (le super-administrateur ne l'est à aucun). */
    public static boolean hasStructureStrict(UserInfos user, String structureId) {
        return user != null && user.getStructures() != null && user.getStructures().contains(structureId);
    }

    /**
     * Droit de lecture ou de paramétrage : le super-administrateur l'a toujours. Pour les droits d'AGIR comme un enseignant ou la vie
     * scolaire (faire l'appel, saisir une absence, un incident, une punition), utiliser {@link #hasRightStrict}.
     */
    public static boolean hasRight(UserInfos user, String action) {
        return isSuperAdmin(user) || hasRightStrict(user, action);
    }

    /** Droit porté réellement par un rôle de l'usager : le statut de super-administrateur ne suffit pas. */
    public static boolean hasRightStrict(UserInfos user, String action) {
        List<UserInfos.Action> actions = user.getAuthorizedActions();
        for (UserInfos.Action userAction : actions) {
            if (action.equals(userAction.getDisplayName())) {
                return true;
            }
        }
        return false;
    }
}
