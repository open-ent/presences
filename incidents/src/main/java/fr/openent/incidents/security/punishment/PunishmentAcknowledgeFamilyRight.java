package fr.openent.incidents.security.punishment;

import fr.openent.incidents.enums.WorkflowActions;
import fr.openent.incidents.helper.PunishmentAcknowledgementHelper;
import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.core.constants.Field;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/** Accusé de réception pour la famille (PUT /punishments/:id/acknowledge) : l'élève puni ou l'un de ses responsables, pour SA punition. */
public class PunishmentAcknowledgeFamilyRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        PunishmentAttachmentViewRight.findPunishment(request.params().get(Field.ID))
                .onFailure(error -> handler.handle(false))
                .onSuccess(punishment -> handler.handle(PunishmentAcknowledgementHelper.canAcknowledgeAsFamily(user, punishment,
                        WorkflowHelper.hasRight(user, WorkflowActions.STUDENT_EVENTS_VIEW.toString()))));
    }
}
