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

/** Accusé saisi par le personnel au nom de la famille (PUT /punishments/:id/acknowledge/staff) : droit dédié + même établissement que la punition. */
public class PunishmentAcknowledgeStaffRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        PunishmentAttachmentViewRight.findPunishment(request.params().get(Field.ID))
                .onFailure(error -> handler.handle(false))
                .onSuccess(punishment -> handler.handle(PunishmentAcknowledgementHelper.canAcknowledgeAsStaff(user, punishment,
                        WorkflowHelper.hasRightStrict(user, WorkflowActions.PUNISHMENT_ACKNOWLEDGE.toString()),
                        WorkflowHelper.isSuperAdmin(user))));
    }
}
