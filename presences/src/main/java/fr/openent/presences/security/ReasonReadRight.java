package fr.openent.presences.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.common.security.StructureParam;
import fr.openent.presences.core.constants.Field;
import fr.openent.presences.enums.WorkflowActions;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Lecture des motifs : mêmes droits que {@link AbsenceRight}, plus le droit de gestion du module. Sans lui, un
 * gestionnaire pouvait créer un motif (route protégée par {@link Manage}) sans jamais le voir dans la liste.
 * Le gestionnaire est, comme les autres, limité à ses établissements : un chef d'établissement de A qui demande
 * /presences/reasons?structureId=B est refusé (il reçait 200). Le super-admin plateforme garde l'accès à tous.
 */
public class ReasonReadRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        String structure = StructureParam.resolve(request.getParam(Field.STRUCTUREID), request.getParam(Field.STRUCTURE));
        new AbsenceRight().authorize(request, binding, user, absenceAllowed -> handler.handle(absenceAllowed
                || (WorkflowHelper.hasStructure(user, structure)
                && WorkflowHelper.hasRight(user, WorkflowActions.MANAGE.toString()))));
    }
}
