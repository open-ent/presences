package fr.openent.presences.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.enums.WorkflowActions;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Droit d'imprimer la feuille d'appel : même droit de lecture des appels que l'écran du registre.
 * La route ne porte pas d'identifiant d'établissement (seulement l'identifiant du registre) : le rattachement de
 * l'utilisateur à l'établissement du registre est vérifié par le contrôleur, une fois le registre lu.
 */
public class RegisterSheetRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        handler.handle(WorkflowHelper.hasRight(user, WorkflowActions.READ_REGISTER.toString()));
    }

    /**
     * L'utilisateur appartient à l'établissement du registre (le super-administrateur est exempté).
     * Exemple : utilisateur de l'établissement « s1 », registre de « s2 » → refusé.
     */
    public static boolean canSeeStructure(UserInfos user, String structureId) {
        return user.isADMC() || (structureId != null && user.getStructures() != null && user.getStructures().contains(structureId));
    }
}
