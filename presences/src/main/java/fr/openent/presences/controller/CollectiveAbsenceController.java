package fr.openent.presences.controller;

import fr.openent.presences.common.helper.ConfidentialLabelPolicy;
import fr.openent.presences.common.helper.WorkflowHelper;
import org.entcore.common.user.UserInfos;
import fr.wseduc.webutils.http.Renders;
import fr.wseduc.webutils.I18n;
import fr.openent.presences.Presences;
import fr.openent.presences.constants.Actions;
import fr.openent.presences.export.CollectiveAbsencesCSVExport;
import fr.openent.presences.helper.EcrituresEtablissementHelper;
import fr.openent.presences.security.ManageCollectiveAbsences;
import fr.openent.presences.service.AbsenceService;
import fr.openent.presences.service.CollectiveAbsenceService;
import fr.openent.presences.service.impl.DefaultAbsenceService;
import fr.openent.presences.service.impl.DefaultCollectiveAbsenceService;
import fr.wseduc.rs.*;
import fr.wseduc.security.ActionType;
import fr.wseduc.security.SecuredAction;
import fr.wseduc.webutils.request.RequestUtils;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonObject;
import org.entcore.common.controller.ControllerHelper;
import org.entcore.common.http.filter.ResourceFilter;
import org.entcore.common.http.filter.Trace;
import org.entcore.common.user.UserUtils;

import java.util.List;

public class CollectiveAbsenceController extends ControllerHelper {

    private final CollectiveAbsenceService collectiveService;
    private final AbsenceService absenceService;

    public CollectiveAbsenceController() {
        super();
        this.collectiveService = new DefaultCollectiveAbsenceService(eb);
        this.absenceService = new DefaultAbsenceService(eb);
    }

    /** Pour les tests : services fournis. */
    CollectiveAbsenceController(CollectiveAbsenceService collectiveService, AbsenceService absenceService) {
        super();
        this.collectiveService = collectiveService;
        this.absenceService = absenceService;
    }

    /**
     * Le motif « reasonId » d'une absence collective se répercute sur les absences de ses élèves (création ET mise à jour) : il doit
     * être de l'établissement de l'URL ou global. Exemple : motif 3 de F sur /structures/A/absences/collectives → 401, rien n'est écrit ;
     * reasonId absent ou null → permis.
     */
    public void avecMotifDeLEtablissement(HttpServerRequest request, JsonObject corps, String structureId, Runnable suite) {
        EcrituresEtablissementHelper.controlerMotifDeCreation(request, corps.getValue("reasonId"), structureId, absenceService, suite);
    }

    @SecuredAction(value = Presences.MANAGE_COLLECTIVE_ABSENCES)
    public void manageCollectiveAbsences(final HttpServerRequest request) {
        request.response().setStatusCode(501).end();
    }

    @Get("/structures/:structureId/absences/collectives")
    @ApiDoc("Get all collective absences")
    @ResourceFilter(ManageCollectiveAbsences.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    public void getCollectives(final HttpServerRequest request) {

        String structureId = request.getParam("structureId");
        String startAt = request.getParam("startDate");
        String endAt = request.getParam("endDate");
        Long reasonId = request.getParam("reasonId") != null ? Long.parseLong(request.getParam("reasonId")) : null;
        Boolean regularized = request.getParam("regularized") != null ? Boolean.getBoolean(request.getParam("regularized")) : null;
        Integer page = request.getParam("page") != null ? Integer.parseInt(request.getParam("page")) : null;
        List<String> audienceNames = request.params().getAll("audienceName");

        UserUtils.getUserInfos(eb, request, user -> collectiveService.getCollectives(structureId, startAt, endAt, reasonId, regularized, audienceNames, page,
                labelPolicy(request, user), result -> {
            if (result.failed()) {
                log.error("[Presences@CollectiveAbsenceController::getCollectives] failed to get collectives", result.cause());
                renderError(request);
            } else {
                renderJson(request, result.result());
            }
        }));
    }

    @Get("/structures/:structureId/absences/collectives/:id")
    @ApiDoc("Get collective absence from id")
    @ResourceFilter(ManageCollectiveAbsences.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    public void get(final HttpServerRequest request) {

        String structureId = request.getParam("structureId");
        Long collectiveId = Long.parseLong(request.getParam("id"));

        collectiveService.get(structureId, collectiveId, result -> {
            if (result.failed()) {
                log.error("[Presences@CollectiveAbsenceController::getCollectives] failed to get collectives", result.cause());
                renderError(request);
            } else {
                renderJson(request, result.result());
            }
        });
    }

    @Post("/structures/:structureId/absences/isAbsent")
    @ApiDoc("Get absence status by concerned students on a period")
    @ResourceFilter(ManageCollectiveAbsences.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @SuppressWarnings("unchecked")
    public void getAbsencesStatus(final HttpServerRequest request) {
        RequestUtils.bodyToJson(request, event -> {
            String structureId = request.getParam("structureId");
            String starDate = event.getString("startDate");
            String endDate = event.getString("endDate");
            Long collectiveId = event.getLong("collectiveId");
            List<String> studentIds = event.getJsonArray("studentIds").getList();

            collectiveService.getAbsencesStatus(structureId, studentIds, starDate, endDate,
                    collectiveId,
                    result -> {
                        if (result.failed()) {
                            log.error("[Presences@CollectiveAbsenceController::getAbsencesStatus] failed to get status", result.cause());
                            renderError(request);
                        } else {
                            renderJson(request, result.result());
                        }
                    });
        });
    }


    @Post("/structures/:structureId/absences/collectives")
    @ApiDoc("Create collective absence")
    @ResourceFilter(ManageCollectiveAbsences.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @Trace(Actions.COLLECTIVE_ABSENCE_CREATION)
    public void post(HttpServerRequest request) {
        RequestUtils.bodyToJson(request, pathPrefix + "collectiveAbsence", event -> {
            String structureId = request.getParam("structureId");

            avecMotifDeLEtablissement(request, event, structureId, () -> UserUtils.getUserInfos(eb, request, user -> collectiveService.create(event, user, structureId, result -> {
                if (result.failed()) {
                    log.error("[Presences@AbsenceCollectiveController] failed to create collective absence", result.cause());
                    renderError(request);
                } else {
                    renderJson(request, result.result(), 201);
                }
            })));
        });
    }

    @Put("/structures/:structureId/absences/collectives/:id")
    @ApiDoc("Update collective absence")
    @ResourceFilter(ManageCollectiveAbsences.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @Trace(Actions.COLLECTIVE_ABSENCE_UPDATE)
    public void update(final HttpServerRequest request) {
        Long id = Long.parseLong(request.getParam("id"));
        String structureId = request.getParam("structureId");

        RequestUtils.bodyToJson(request, absence -> avecMotifDeLEtablissement(request, absence, structureId,
                () -> UserUtils.getUserInfos(eb, request, user -> collectiveService.update(absence, user, structureId, id, result -> {
                    if (result.failed()) {
                        log.error("[Presences@CollectiveAbsenceController] failed to update collective absence", result.cause());
                        renderError(request);
                    } else {
                        renderJson(request, result.result());
                    }
                }))));
    }


    @Put("/structures/:structureId/absences/collectives/:id/students")
    @ApiDoc("Delete absence from collective absence")
    @ResourceFilter(ManageCollectiveAbsences.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @Trace(Actions.COLLECTIVE_ABSENCE_UPDATE)
    public void removeAbsenceFromCollectiveAbsence(final HttpServerRequest request) {

        if (!request.params().contains("structureId") || !request.params().contains("id")) {
            badRequest(request);
            return;
        }

        Long id = Long.parseLong(request.getParam("id"));
        String structureId = request.getParam("structureId");


        RequestUtils.bodyToJson(request, students -> UserUtils.getUserInfos(eb, request,
                user -> collectiveService.removeAbsenceFromCollectiveAbsence(students, structureId, id, result -> {
                    if (result.failed()) {
                        log.error("[Presences@CollectiveAbsenceController] failed to remove absence from collective absence",
                                result.cause());
                        renderError(request);
                    } else {
                        renderJson(request, result.result());
                    }
                })));


    }

    @Delete("/structures/:structureId/absences/collectives/:id")
    @ApiDoc("Delete collective absence")
    @ResourceFilter(ManageCollectiveAbsences.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @Trace(Actions.COLLECTIVE_ABSENCE_DELETION)
    public void deleteCollectiveAbsence(final HttpServerRequest request) {

        if (!request.params().contains("id") || !request.params().contains("structureId")) {
            badRequest(request);
            return;
        }

        Long id = Long.parseLong(request.getParam("id"));
        String structureId = request.getParam("structureId");

        collectiveService.delete(id, structureId, result -> {
            if (result.failed()) {
                log.error("[Presences@CollectiveAbsenceController::deleteCollectiveAbsence] failed to " +
                        "remove collective absence", result.cause());
                renderError(request);
            } else {
                renderJson(request, result.result());
            }
        });
    }

    @Get("/structures/:structureId/absences/collectives/export")
    @ApiDoc("Export collective absence")
    @ResourceFilter(ManageCollectiveAbsences.class)
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    public void exportCollectiveAbsences(final HttpServerRequest request) {

        if (!request.params().contains("structureId") || !request.params().contains("startDate") ||
                !request.params().contains("endDate")) {
            badRequest(request);
            return;
        }

        String structureId = request.getParam("structureId");
        String startDate = request.getParam("startDate");
        String endDate = request.getParam("endDate");

        UserUtils.getUserInfos(eb, request, user -> collectiveService.getCSV(structureId, startDate, endDate, labelPolicy(request, user), result -> {

            if (result.failed()) {
                log.error("[CollectiveAbsenceController@exportCollectiveAbsences] Failed to export " +
                        "collective absences", result.cause());
                renderError(request);
                return;
            }

            CollectiveAbsencesCSVExport cce = new CollectiveAbsencesCSVExport(result.result());
            cce.setRequest(request);
            cce.export();
        }));
    }

    /** Libellé réel des motifs confidentiels seulement pour qui a le droit de gestion des motifs. */
    private static ConfidentialLabelPolicy labelPolicy(HttpServerRequest request, UserInfos user) {
        return ConfidentialLabelPolicy.of(WorkflowHelper.hasRight(user, "presences.manage"), Renders.getHost(request), I18n.acceptLanguage(request));
    }
}
