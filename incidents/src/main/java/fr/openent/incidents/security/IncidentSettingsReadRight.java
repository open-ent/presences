package fr.openent.incidents.security;

import fr.openent.incidents.enums.WorkflowActions;
import fr.openent.presences.common.helper.WorkflowHelper;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Lecture d'une liste de référence des incidents et punitions (ex. catégories de punitions), nécessaire à l'écran de paramétrage :
 * mêmes bénéficiaires que {@link ManageIncidentRight}, plus le super-administrateur (qui lit et paramètre, sans agir : la saisie d'un
 * incident ou d'une punition reste soumise à {@link ManageIncidentRight}).
 */
public class IncidentSettingsReadRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        handler.handle(WorkflowHelper.hasRight(user, WorkflowActions.MANAGE_INCIDENT.toString()));
    }
}
