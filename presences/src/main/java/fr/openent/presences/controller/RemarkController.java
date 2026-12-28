package fr.openent.presences.controller;

import fr.openent.presences.core.constants.Field;
import fr.openent.presences.helper.RemarkAcknowledgementHelper;
import fr.openent.presences.helper.RemarkAcknowledgements;
import fr.openent.presences.security.RemarkAcknowledgeFamilyRight;
import fr.openent.presences.security.RemarkAcknowledgeStaffRight;
import fr.openent.presences.security.StudentEventsViewRight;
import fr.wseduc.rs.ApiDoc;
import fr.wseduc.rs.Get;
import fr.wseduc.rs.Put;
import fr.wseduc.security.ActionType;
import fr.wseduc.security.SecuredAction;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.controller.ControllerHelper;
import org.entcore.common.http.filter.ResourceFilter;
import org.entcore.common.user.UserUtils;

/** Observations d'un élève vues par la famille, et accusé de réception (famille, ou personnel au nom de la famille). */
public class RemarkController extends ControllerHelper {

    @Get("/students/:id/remarks")
    @ApiDoc("List the remarks (observations) of a student for the student or his/her guardians, with their acknowledgement")
    @ResourceFilter(StudentEventsViewRight.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    public void list(HttpServerRequest request) {
        RemarkAcknowledgements.list(request.params().get(Field.ID), request.params().get(Field.STRUCTURE_ID),
                        request.params().get(Field.START_AT), request.params().get(Field.END_AT))
                .onSuccess(rows -> renderJson(request, rows))
                .onFailure(error -> {
                    log.error("[Presences@RemarkController::list] " + error.getMessage());
                    renderError(request);
                });
    }

    @Put("/events/:id/acknowledge")
    @ApiDoc("Acknowledge receipt of a remark (student or one of his/her guardians); the first acknowledgement is kept")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(RemarkAcknowledgeFamilyRight.class)
    public void acknowledge(HttpServerRequest request) {
        acknowledge(request, false);
    }

    @Put("/events/:id/acknowledge/staff")
    @ApiDoc("Record the acknowledgement of a remark on behalf of the family (staff with the acknowledge right)")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(RemarkAcknowledgeStaffRight.class)
    public void acknowledgeOnBehalf(HttpServerRequest request) {
        acknowledge(request, true);
    }

    private void acknowledge(HttpServerRequest request, boolean onBehalf) {
        String eventId = request.params().get(Field.ID);
        UserUtils.getUserInfos(eb, request, user -> RemarkAcknowledgements.record(eventId, user, onBehalf)
                .onSuccess(result -> renderJson(request, result))
                .onFailure(error -> {
                    log.error("[Presences@RemarkController::acknowledge] " + error.getMessage());
                    renderError(request);
                }));
    }
}
