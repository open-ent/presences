package fr.openent.presences.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.enums.WorkflowActions;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Lecture de la liste des disciplines (lieux, autres) : nécessaire à ceux qui déclarent des présences ({@code CREATE_PRESENCE}, droit
 * d'AGIR, strict) et à ceux qui paramètrent le module ({@code MANAGE}, que le super-administrateur possède).
 */
public class DisciplineReadRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        handler.handle(WorkflowHelper.hasRightStrict(user, WorkflowActions.CREATE_PRESENCE.toString())
                || WorkflowHelper.hasRight(user, WorkflowActions.MANAGE.toString()));
    }
}
