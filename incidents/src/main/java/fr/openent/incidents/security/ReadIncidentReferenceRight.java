package fr.openent.incidents.security;

import fr.openent.incidents.enums.WorkflowActions;
import fr.openent.presences.common.helper.WorkflowHelper;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Lecture d'une table de référence GLOBALE (ex. catégories de punitions) : la requête ne porte aucun
 * identifiant d'établissement, seul le droit de lecture des incidents est donc exigé.
 * Avec {@link ReadIncidentRight}, un personnel (non super-administrateur) recevait toujours 401.
 */
public class ReadIncidentReferenceRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        handler.handle(user.isADMC() || WorkflowHelper.hasRight(user, WorkflowActions.READ_INCIDENT.toString()));
    }
}
