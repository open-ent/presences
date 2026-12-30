package fr.openent.incidents.controller;

import fr.openent.incidents.constants.Actions;
import fr.openent.incidents.enums.SummonsState;
import fr.openent.incidents.helper.SummonsAccessHelper;
import fr.openent.incidents.helper.SummonsNotifier;
import fr.openent.incidents.helper.SummonsQueryHelper;
import fr.openent.incidents.model.ForbiddenSummonsException;
import fr.openent.incidents.model.InvalidSummonsException;
import fr.openent.incidents.model.SummonsFilter;
import fr.openent.incidents.model.SummonsRequest;
import fr.openent.incidents.security.summons.SummonsFamilyViewRight;
import fr.openent.incidents.security.summons.SummonsManageRight;
import fr.openent.incidents.security.summons.SummonsReadRight;
import fr.openent.incidents.security.summons.SummonsResource;
import fr.openent.incidents.security.summons.SummonsStructureRight;
import fr.openent.incidents.service.SummonsService;
import fr.openent.presences.core.constants.UserType;
import fr.wseduc.rs.ApiDoc;
import fr.wseduc.rs.Get;
import fr.wseduc.rs.Post;
import fr.wseduc.rs.Put;
import fr.wseduc.security.ActionType;
import fr.wseduc.security.SecuredAction;
import fr.wseduc.webutils.request.RequestUtils;
import io.vertx.core.Future;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.controller.ControllerHelper;
import org.entcore.common.http.filter.ResourceFilter;
import org.entcore.common.http.filter.Trace;
import org.entcore.common.user.UserInfos;
import org.entcore.common.user.UserUtils;

import java.util.List;
import java.util.function.Supplier;

/** Convocations d'élèves : gestion par le personnel habilité, lecture et accusé par l'élève et ses responsables. */
public class SummonsController extends ControllerHelper {
    /** Élèves dont aucun responsable n'a pu être averti : le personnel doit joindre la famille autrement. */
    private static final String WITHOUT_GUARDIAN = "without_guardian";

    private final SummonsService summonsService;
    private final SummonsNotifier notifier;

    public SummonsController(SummonsService summonsService, SummonsNotifier notifier) {
        super();
        this.summonsService = summonsService;
        this.notifier = notifier;
    }

    @Get("/summons/view")
    @ApiDoc("Render the summons page for a student or a guardian")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(SummonsFamilyViewRight.class)
    public void familyView(HttpServerRequest request) {
        renderView(request, new JsonObject(), "incidents-react.html", null);
    }

    @Get("/structures/:structureId/summons")
    @ApiDoc("List the summons of a structure")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(SummonsStructureRight.class)
    public void list(HttpServerRequest request) {
        UserUtils.getUserInfos(eb, request, user -> answer(request, () ->
                summonsService.list(user, request.params().get("structureId"), SummonsFilter.from(request.params()))));
    }

    @Get("/summons/mine")
    @ApiDoc("List the summons of the connected student, or of the children of the connected guardian")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(SummonsFamilyViewRight.class)
    public void mine(HttpServerRequest request) {
        // Les élèves viennent de la session : un student_id ajouté à l'adresse est sans effet.
        UserUtils.getUserInfos(eb, request, user -> answer(request, () ->
                summonsService.listForStudents(SummonsAccessHelper.familyStudentIds(user), SummonsFilter.from(request.params()))));
    }

    @Post("/structures/:structureId/summons")
    @ApiDoc("Summon one or several students")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(SummonsStructureRight.class)
    @Trace(Actions.INCIDENT_SUMMONS_CREATION)
    public void create(HttpServerRequest request) {
        RequestUtils.bodyToJson(request, body -> UserUtils.getUserInfos(eb, request, user -> answer(request, () ->
                summonsService.create(user, request.params().get("structureId"), SummonsRequest.creation(body, SummonsQueryHelper.now()))
                        .compose(created -> notifier.notify(SummonsNotifier.CREATED, user, created)
                                .map(names -> new JsonObject().put("all", created).put(WITHOUT_GUARDIAN, names))))));
    }

    @Put("/summons/:id")
    @ApiDoc("Update the date, place and reason of a planned summons")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(SummonsManageRight.class)
    @Trace(Actions.INCIDENT_SUMMONS_UPDATE)
    public void update(HttpServerRequest request) {
        RequestUtils.bodyToJson(request, body -> UserUtils.getUserInfos(eb, request, user -> answer(request, () ->
                summonsService.update(id(request), SummonsRequest.update(body)).compose(updated -> {
                    // Seul un changement de date ou de lieu avertit la famille ; corriger le motif, non.
                    if (Boolean.TRUE.equals(updated.getBoolean("moved"))) {
                        return notifyOne(SummonsNotifier.UPDATED, user, updated);
                    }
                    return Future.succeededFuture(updated);
                }))));
    }

    @Put("/summons/:id/state")
    @ApiDoc("Change the state of a summons: PLANNED, HONORED, NOT_HONORED or CANCELLED")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(SummonsManageRight.class)
    @Trace(Actions.INCIDENT_SUMMONS_STATE)
    public void changeState(HttpServerRequest request) {
        RequestUtils.bodyToJson(request, body -> UserUtils.getUserInfos(eb, request, user -> answer(request, () -> {
            Object value = body.getValue("state");
            SummonsState target = value instanceof String ? SummonsState.of((String) value) : null;
            if (target == null) {
                throw new InvalidSummonsException("L'état demandé est inconnu. Valeurs possibles : PLANNED, HONORED, NOT_HONORED, CANCELLED.");
            }
            return summonsService.changeState(id(request), target).compose(changed -> target == SummonsState.CANCELLED
                    ? notifyOne(SummonsNotifier.CANCELLED, user, changed) : Future.succeededFuture(changed));
        })));
    }

    @Put("/summons/:id/read")
    @ApiDoc("Acknowledge reading a summons (student or guardian); the first acknowledgement is kept")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(SummonsReadRight.class)
    // Pas de @Trace : cette requête n'a pas de corps et le filtre de trace bloquerait la réponse une fois sur deux.
    public void read(HttpServerRequest request) {
        UserUtils.getUserInfos(eb, request, user -> answer(request, () ->
                summonsService.read(id(request), user.getUserId(), UserType.STUDENT.equals(user.getType()))));
    }

    /** Avertit la famille puis complète la convocation renvoyée avec « without_guardian » (vide si un responsable est averti). */
    private Future<JsonObject> notifyOne(String notification, UserInfos user, JsonObject summons) {
        return notifier.notify(notification, user, new JsonArray().add(summons)).map(names -> summons.put(WITHOUT_GUARDIAN, names));
    }

    private static long id(HttpServerRequest request) {
        Long id = SummonsResource.id(request);
        if (id == null) throw new InvalidSummonsException("L'identifiant de la convocation est invalide.");
        return id;
    }

    /** Exécute l'action et répond : 200, 400 (demande invalide), 403 (hors périmètre), 500 sinon. */
    private void answer(HttpServerRequest request, Supplier<Future<JsonObject>> action) {
        Future<JsonObject> result;
        try {
            result = action.get();
        } catch (RuntimeException e) {
            result = Future.failedFuture(e);
        }
        result.onSuccess(body -> renderJson(request, body)).onFailure(error -> {
            if (error instanceof InvalidSummonsException) {
                badRequest(request, error.getMessage());
            } else if (error instanceof ForbiddenSummonsException) {
                forbidden(request, error.getMessage());
            } else {
                log.error("[Incidents@SummonsController] " + request.path(), error);
                renderError(request);
            }
        });
    }
}
