package fr.openent.presences.controller.events;

import fr.openent.presences.constants.Actions;
import fr.openent.presences.enums.EventTypeEnum;
import fr.openent.presences.model.Event.EventBody;
import fr.openent.presences.security.CreateEventRight;
import fr.openent.presences.service.CommonPresencesServiceFactory;
import fr.openent.presences.helper.EvenementsEtablissementHelper;
import fr.openent.presences.service.EventService;
import fr.openent.presences.service.LatenessEventService;
import fr.wseduc.rs.ApiDoc;
import fr.wseduc.rs.Post;
import fr.wseduc.rs.Put;
import fr.wseduc.security.ActionType;
import fr.wseduc.security.SecuredAction;
import fr.wseduc.webutils.request.RequestUtils;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.controller.ControllerHelper;
import org.entcore.common.http.filter.ResourceFilter;
import org.entcore.common.http.filter.Trace;
import org.entcore.common.http.response.DefaultResponseHandler;
import org.entcore.common.user.UserUtils;

import java.util.Collections;

public class LatenessEventController extends ControllerHelper {

    private final LatenessEventService latenessService;
    private final EventService eventService;

    public LatenessEventController(CommonPresencesServiceFactory commonPresencesServiceFactory) {
        super();
        this.latenessService = commonPresencesServiceFactory.latenessEventService();
        this.eventService = commonPresencesServiceFactory.eventService();
    }

    @Post("/events/:structureId/lateness")
    @ApiDoc("Create lateness event")
    @ResourceFilter(CreateEventRight.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @Trace(Actions.EVENT_CREATION)
    public void createLatenessEvent(final HttpServerRequest request) {
        String structureId = request.getParam("structureId");
        UserUtils.getUserInfos(eb, request, user -> {
            RequestUtils.bodyToJson(request, pathPrefix + "event", event -> {
                EventBody eventBody = new EventBody(event);
                this.latenessService.create(eventBody, user, structureId, DefaultResponseHandler.defaultResponseHandler(request));
            });
        });
    }

    @Put("/events/:id/lateness")
    @ApiDoc("Update lateness event")
    @ResourceFilter(CreateEventRight.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @Trace(Actions.EVENT_UPDATE)
    public void updateLatenessEvent(final HttpServerRequest request) {
        try {
            Integer eventId = Integer.parseInt(request.getParam("id"));
            RequestUtils.bodyToJson(request, pathPrefix + "event", event -> {
                EventBody eventBody = new EventBody(event);
                if (!EventTypeEnum.LATENESS.getType().equals(eventBody.getTypeId())) {
                    badRequest(request);
                    return;
                }
                // L'évènement doit être d'un établissement de l'usager (ex. retard 7 du registre de F : refusé à un usager de A).
                EvenementsEtablissementHelper.controler(eb, eventService, request, Collections.singletonList(eventId.longValue()), user ->
                        this.latenessService.update(eventId, eventBody, DefaultResponseHandler.defaultResponseHandler(request)));
            });
        } catch (ClassCastException | NumberFormatException e) {
            log.error("[Presences@LatenessController::updateLatenessEvent] Failed to cast lateness event identifier");
            badRequest(request);
        }
    }
}
