package fr.openent.incidents.controller;

import fr.openent.incidents.security.presence.PresencesManage;
import fr.openent.presences.common.presences.Presences;
import fr.openent.presences.enums.ReasonType;
import fr.wseduc.rs.ApiDoc;
import fr.wseduc.rs.Get;
import fr.wseduc.security.ActionType;
import fr.wseduc.security.SecuredAction;
import io.vertx.core.http.HttpServerRequest;
import fr.openent.presences.common.helper.ConfidentialLabelPolicy;
import fr.openent.presences.common.helper.WorkflowHelper;
import fr.wseduc.webutils.I18n;
import fr.wseduc.webutils.http.Renders;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserUtils;
import org.entcore.common.controller.ControllerHelper;
import org.entcore.common.http.filter.ResourceFilter;

public class PresencesController extends ControllerHelper {

    @Get("/structures/:structureId/reasons")
    @ApiDoc("Get reasons")
    @ResourceFilter(PresencesManage.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    public void get(final HttpServerRequest request) {
        String structureId = request.getParam("structureId");
        // Libellé réel d'un motif confidentiel seulement pour qui a le droit de gestion des motifs (sinon « Motif confidentiel »)
        UserUtils.getUserInfos(eb, request, user -> {
            boolean canSee = WorkflowHelper.hasRight(user, "presences.manage");
            Presences.getInstance().getReasons(structureId, ReasonType.ABSENCE, canSee, result -> {
                if (result.isLeft()) {
                    renderError(request);
                    return;
                }
                JsonArray reasons = result.right().getValue();
                ConfidentialLabelPolicy translated = ConfidentialLabelPolicy.of(canSee, Renders.getHost(request), I18n.acceptLanguage(request));
                for (Object reason : reasons) {
                    JsonObject json = (JsonObject) reason;
                    if (!canSee && ConfidentialLabelPolicy.MASKED_LABEL_KEY.equals(json.getString("label"))) {
                        json.put("label", translated.label("", true));
                    }
                }
                renderJson(request, reasons);
            });
        });
    }
}
