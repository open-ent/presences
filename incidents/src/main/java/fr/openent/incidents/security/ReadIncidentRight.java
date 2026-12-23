package fr.openent.incidents.security;

import fr.openent.incidents.enums.WorkflowActions;
import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.common.security.StructureParam;
import fr.openent.presences.core.constants.*;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

public class ReadIncidentRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        // Les routes envoient « structureId » (ex. ?structureId=abc) ; GET /punishments/type accepte aussi « structure_id »
        // (front Angular), lu par PunishmentTypeController.structureDemandee avec la même règle.
        // Le contrôle doit porter sur la valeur réellement traitée. Exemple : structureId=A&structure_id=B est refusé
        // (contrôle sur A, traitement sur B).
        String structure = StructureParam.resolve(request.getParam(Field.STRUCTUREID), request.getParam(Field.STRUCTURE_ID));
        // Le super-admin plateforme n'est pas forcément rattaché (user.getStructures()) à
        // l'établissement consulté ; sans ce contournement, le dashboard Pilotage lui est
        // inaccessible pour tout établissement hors de son propre rattachement.
        handler.handle(user.isADMC() ||
                (fr.openent.presences.common.helper.WorkflowHelper.hasStructure(user, structure) &&
                        WorkflowHelper.hasRight(user, WorkflowActions.READ_INCIDENT.toString())));
    }
}