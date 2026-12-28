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
 * GET /courses/export : droit d'export ET appartenance à l'établissement dont les cours sont exportés. Sans ce contrôle,
 * tout titulaire du droit d'export obtenait les cours de n'importe quel établissement (ex. /courses/export?structure=B
 * pour un gestionnaire de A).
 */
public class CourseExportRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        // Le traitement lit « structure » ; en cas de « structureId » divergent, resolve refuse (contrôle et traitement
        // doivent porter sur la même valeur). Le super-admin plateforme conserve son accès à tous les établissements.
        String structure = StructureParam.resolve(request.getParam(Field.STRUCTUREID), request.getParam(Field.STRUCTURE));
        handler.handle(WorkflowHelper.hasStructure(user, structure)
                && WorkflowHelper.hasRight(user, WorkflowActions.EXPORT.toString()));
    }
}
