package fr.openent.presences.security;

import fr.openent.presences.common.security.StructureParam;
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
        // Les traitements lisent « structure » (GET /courses) ou « structureId » (GET /structures/:structureId/registers/forgotten) :
        // le contrôle doit porter sur la même valeur. Exemple : structureId=A&structure=B est refusé (contrôle sur A, traitement sur B).
        // « structure_id » n'est lu par aucun traitement de ces routes ni envoyé par un appelant : il n'est plus pris en compte.
        String structure = StructureParam.resolve(request.getParam(Field.STRUCTUREID), request.getParam(Field.STRUCTURE));
        // Le super-admin plateforme n'est pas forcément rattaché à l'établissement consulté ;
        // sans ce contournement, le dashboard Pilotage lui est inaccessible.
        handler.handle(
                user.isADMC() ||
                        (fr.openent.presences.common.helper.WorkflowHelper.hasStructure(user, structure) &&
                                WorkflowHelper.hasRight(user, WorkflowActions.READ_REGISTER.toString()))
        );
    }
}
