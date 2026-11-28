package fr.openent.presences.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.enums.WorkflowActions;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Gestion des absences (consulter, modifier, régulariser, supprimer) : c'est AGIR sur la vie scolaire, comme un conseiller
 * principal d'éducation. Le super-administrateur n'y a pas accès sans rôle ({@link WorkflowHelper#hasRightStrict}), contrairement
 * au paramétrage ({@link Manage}).
 */
public class ManageAbsence implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        handler.handle(WorkflowHelper.hasRightStrict(user, WorkflowActions.MANAGE.toString()));
    }
}
