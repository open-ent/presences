package fr.openent.incidents.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.incidents.enums.WorkflowActions;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Paramétrage des référentiels d'incidents (lieux, partenaires, gravités, types d'incident, de protagoniste
 * et de punition). Contrairement à {@link ManageIncidentRight} (déclaration d'un incident, action réservée à
 * ceux qui portent le droit), le super-administrateur peut paramétrer ces listes : il ne déclare pas d'incident.
 * Exemple : le super-admin crée le type de punition « Retenue » pour un établissement, mais ne peut pas déclarer
 * un incident à la place d'un conseiller principal d'éducation.
 */
public class ManageIncidentSettingsRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        handler.handle(WorkflowHelper.hasRight(user, WorkflowActions.MANAGE_INCIDENT.toString()));
    }
}
