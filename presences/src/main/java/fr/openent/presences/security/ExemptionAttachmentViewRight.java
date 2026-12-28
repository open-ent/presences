package fr.openent.presences.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.enums.WorkflowActions;
import fr.openent.presences.enums.WorkflowActionsCouple;
import fr.openent.presences.helper.ExemptionAttachmentHelper;
import fr.openent.presences.helper.ExemptionAttachmentStore;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Ouverture du document joint d'une dispense (GET /exemptions/attachments/:fileId) : le personnel qui a le droit de lire le
 * registre ou les dispenses, rattaché à l'établissement de la dispense. Le fichier doit être référencé par une dispense :
 * un identifiant de fichier d'un autre module est refusé. Un utilisateur sans droit sur le registre est refusé.
 */
public class ExemptionAttachmentViewRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        new ExemptionAttachmentStore(null).findReferenced(request.getParam("fileId"))
                .onFailure(error -> handler.handle(false))
                .onSuccess(file -> handler.handle(file != null && ExemptionAttachmentHelper.canRead(user,
                        file.getString("structure_id"),
                        WorkflowHelper.hasRight(user, WorkflowActions.READ_REGISTER.toString()),
                        WorkflowActionsCouple.READ_EXEMPTION.hasRight(user),
                        user != null && user.isADMC())));
    }
}
