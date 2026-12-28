package fr.openent.presences.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.core.constants.Field;
import fr.openent.presences.enums.WorkflowActions;
import fr.openent.presences.helper.RemarkAcknowledgementHelper;
import fr.openent.presences.helper.RemarkAcknowledgements;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/** Accusé d'une observation pour la famille (PUT /events/:id/acknowledge) : l'élève concerné ou l'un de ses responsables. */
public class RemarkAcknowledgeFamilyRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        RemarkAcknowledgements.find(request.params().get(Field.ID))
                .onFailure(error -> handler.handle(false))
                .onSuccess(event -> handler.handle(RemarkAcknowledgementHelper.canAcknowledgeAsFamily(user, event,
                        WorkflowHelper.hasRight(user, WorkflowActions.STUDENT_EVENTS_VIEW.toString()))));
    }
}
