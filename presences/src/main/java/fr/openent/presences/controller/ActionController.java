package fr.openent.presences.controller;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.constants.Actions;
import fr.openent.presences.helper.EcrituresEtablissementHelper;
import fr.openent.presences.security.*;
import fr.openent.presences.service.ActionService;
import fr.openent.presences.service.impl.DefaultActionService;
import fr.wseduc.rs.*;
import fr.wseduc.security.ActionType;
import fr.wseduc.security.SecuredAction;
import fr.wseduc.webutils.request.RequestUtils;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserUtils;

import java.util.Collections;
import org.entcore.common.controller.ControllerHelper;
import org.entcore.common.http.filter.ResourceFilter;
import org.entcore.common.http.filter.Trace;
import org.entcore.common.http.response.DefaultResponseHandler;

public class ActionController extends ControllerHelper {
    private final ActionService actionService;

    public ActionController() {
        this(new DefaultActionService());
    }

    public ActionController(ActionService actionService) {
        this.actionService = actionService;
    }

    @Get("/actions")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(ReadActionRight.class)
    @ApiDoc("Get given structure")
    public void get(final HttpServerRequest request) {
        String structureId = request.getParam("structureId");
        if (!request.params().contains("structureId")) {
            badRequest(request);
            return;
        }
        actionService.get(structureId, DefaultResponseHandler.arrayResponseHandler(request));
    }

    @Post("/action")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(Manage.class)
    @ApiDoc("Create action")
    @Trace(Actions.SETTING_ACTION_TYPE_CREATION)
    public void post(final HttpServerRequest request) {
        RequestUtils.bodyToJson(request, actionBody -> {
            // structureId, label et abbreviation sont obligatoires (colonnes NOT NULL) ; ex. {"label":"Appel"} → 400.
            if (!(actionBody.getValue("structureId") instanceof String) || !(actionBody.getValue("label") instanceof String)
                    || !(actionBody.getValue("abbreviation") instanceof String)) {
                badRequest(request);
                return;
            }
            UserUtils.getUserInfos(eb, request, user -> {
                // Le filtre ne lit pas le corps : l'établissement du corps doit être celui de l'usager (ex. usager de A, structureId = F : refusé).
                if (user == null || !WorkflowHelper.hasStructure(user, actionBody.getString("structureId"))) {
                    unauthorized(request, "presences.action.not.in.structure");
                    return;
                }
                actionService.create(actionBody, either -> {
                    if (either.isLeft()) {
                        log.error("[Presences@ActionController] failed to create action", either.left().getValue());
                        renderError(request);
                    } else {
                        renderJson(request, either.right().getValue());
                    }
                });
            });
        });
    }

    @Put("/action")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(Manage.class)
    @ApiDoc("Update action")
    @Trace(Actions.SETTING_ACTION_TYPE_UPDATE)
    public void put(final HttpServerRequest request) {
        RequestUtils.bodyToJson(request, actionBody -> {
            if (isActionBodyInvalid(actionBody) && !actionBody.containsKey("hidden") &&
                    !actionBody.containsKey("id")) {
                badRequest(request);
                return;
            }
            Object brut = actionBody.getValue("id");
            if (!(brut instanceof Integer || brut instanceof Long)) {
                badRequest(request);
                return;
            }
            // Modification complète : label, abbreviation et hidden obligatoires (colonnes NOT NULL ; sans COALESCE, un champ absent
            // n'est pas « inchangé »). Ex. {"id":3,"hidden":true} → 400 au lieu d'une erreur SQL 500.
            if (!(actionBody.getValue("label") instanceof String) || !(actionBody.getValue("abbreviation") instanceof String)
                    || !(actionBody.getValue("hidden") instanceof Boolean)) {
                badRequest(request, "presences.action.update.fields.required");
                return;
            }
            // Le type d'action doit être d'un établissement de l'usager (ex. type 3 de F : refusé à un usager de A).
            controlerActions(request, ((Number) brut).longValue(), user -> actionService.put(actionBody, either -> {
                if (either.isLeft()) {
                    log.error("[Presences@ActionController] failed to update action", either.left().getValue());
                    renderError(request);
                } else {
                    renderJson(request, either.right().getValue());
                }
            }));
        });
    }

    @Delete("/action")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(Manage.class)
    @ApiDoc("Delete action")
    @Trace(Actions.SETTING_ACTION_TYPE_DELETE)
    public void delete(final HttpServerRequest request) {
        Long id = EcrituresEtablissementHelper.idNumerique(request.getParam("id"));
        if (id == null || id > Integer.MAX_VALUE) {
            badRequest(request);
            return;
        }
        // Le type d'action doit être d'un établissement de l'usager (ex. type 3 de F : refusé à un usager de A).
        controlerActions(request, id, user -> actionService.delete(id.intValue(), either -> {
            if (either.isLeft()) {
                log.error("[Presences@ActionController] failed to delete action", either.left().getValue());
                renderError(request);
            } else {
                renderJson(request, either.right().getValue());
            }
        }));
    }

    /** Contrôle que le type d'action est d'un établissement de l'usager (sinon 401 « presences.action.not.in.structure »). */
    private void controlerActions(HttpServerRequest request, Long actionId, io.vertx.core.Handler<org.entcore.common.user.UserInfos> suite) {
        EcrituresEtablissementHelper.controler(eb, request, "presences.action.not.in.structure",
                structures -> actionService.actionsDansEtablissements(Collections.singletonList(actionId), structures), suite);
    }

    private boolean isActionBodyInvalid(JsonObject actionBody) {
        return !actionBody.containsKey("structureId") &&
                !actionBody.containsKey("label") &&
                !actionBody.containsKey("abbreviation") &&
                !(actionBody.getString("abbreviation") == null || actionBody.getString("abbreviation").length() <= 10);
    }
}
