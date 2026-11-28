package fr.openent.presences.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.core.constants.Field;
import fr.openent.presences.enums.WorkflowActions;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

public class RegisterViewRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        String structure = request.getParam(Field.STRUCTUREID);
        structure = structure != null ? structure : request.getParam(Field.STRUCTURE_ID);
        structure = structure != null ? structure : request.getParam(Field.STRUCTURE);
        // Le super-admin plateforme n'est pas forcément rattaché à l'établissement consulté ;
        // sans ce contournement, le dashboard Pilotage lui est inaccessible.
        handler.handle(
                user.isADMC() ||
                        (fr.openent.presences.common.helper.WorkflowHelper.hasStructure(user, structure) &&
                                WorkflowHelper.hasRight(user, WorkflowActions.READ_REGISTER.toString()))
        );
    }
}
