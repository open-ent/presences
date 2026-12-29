package fr.openent.incidents.controller;

import fr.openent.incidents.model.InvalidPunishmentException;
import fr.openent.incidents.constants.Actions;
import fr.openent.incidents.enums.*;
import fr.openent.incidents.export.PunishmentsCSVExport;
import fr.openent.incidents.helper.PunishmentAttachmentDeposits;
import fr.openent.incidents.helper.PunishmentAttachmentHelper;
import fr.openent.incidents.helper.PunishmentAcknowledgementHelper;
import fr.openent.incidents.helper.PunishmentAcknowledgements;
import fr.openent.incidents.security.punishment.PunishmentAcknowledgeFamilyRight;
import fr.openent.incidents.security.punishment.PunishmentAcknowledgeStaffRight;
import fr.openent.incidents.security.punishment.PunishmentAttachmentViewRight;
import fr.openent.incidents.security.punishment.PunishmentsManageRight;
import fr.openent.incidents.security.punishment.PunishmentsViewRight;
import fr.openent.incidents.service.*;
import fr.openent.incidents.service.impl.DefaultPunishmentService;
import fr.openent.incidents.worker.*;
import fr.openent.presences.common.export.*;
import fr.openent.presences.common.helper.*;
import fr.openent.presences.core.constants.*;
import fr.openent.presences.enums.*;
import fr.wseduc.rs.*;
import fr.wseduc.security.ActionType;
import fr.wseduc.security.SecuredAction;
import fr.wseduc.webutils.*;
import fr.wseduc.webutils.http.*;
import fr.wseduc.webutils.request.RequestUtils;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.controller.ControllerHelper;
import org.entcore.common.http.filter.ResourceFilter;
import org.entcore.common.http.filter.Trace;
import org.entcore.common.storage.Storage;
import org.entcore.common.user.UserUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class PunishmentController extends ControllerHelper {

    private final PunishmentService punishmentService;
    private final ExportData exportData;

    private final Storage storage;

    public PunishmentController(CommonIncidentsServiceFactory serviceFactory, Storage storage) {
        super();
        this.storage = storage;
        this.punishmentService = serviceFactory.punishmentService();
        this.exportData = serviceFactory.exportData();
    }

    @Get("/punishments")
    @ApiDoc("Retrieve punishments types")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentsViewRight.class)
    public void get(final HttpServerRequest request) {
        if (!request.params().contains("structure_id")) {
            badRequest(request);
            return;
        }
        UserUtils.getUserInfos(eb, request, user -> {
            String id = request.params().get(Field.ID);
            String groupedPunishmentId = request.params().get(Field.GROUPED_PUNISHMENT_ID);
            String structureId = request.params().get(Field.STRUCTURE_ID);
            String startAt = request.params().get(Field.START_AT);
            String endAt = request.params().get(Field.END_AT);
            List<String> studentIds = request.params().getAll(Field.STUDENT_ID);
            List<String> groupIds = request.params().getAll(Field.GROUP_ID);
            List<String> typeIds = request.params().getAll(Field.TYPEID);
            List<String> processStates = request.params().getAll(Field.PROCESS);
            String order = request.params().contains(Field.ORDER) ? request.getParam(Field.ORDER) : Field.DATE;
            boolean reverse = request.params().contains(Field.REVERSE) && Boolean.parseBoolean(request.getParam(Field.REVERSE));
            String page = request.params().get(Field.PAGE);
            String limit = request.params().get(Field.LIMIT);
            String offset = request.params().get(Field.OFFSET);

            punishmentService.get(user, id, groupedPunishmentId, structureId, startAt, endAt, studentIds, groupIds, typeIds,
                            processStates, false, order, reverse, page, limit, offset)
                    .onFailure(error -> renderError(request))
                    .onSuccess(result -> renderJson(request, result));
        });
    }

    @Post("/punishments/attachments")
    @ApiDoc("Upload a file attached to a duty punishment (max 10 MB)")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentsManageRight.class)
    public void uploadAttachment(final HttpServerRequest request) {
        UserUtils.getUserInfos(eb, request, user -> storage.writeUploadFile(request, PunishmentAttachmentHelper.MAX_SIZE, upload -> {
            if (!"ok".equals(upload.getString("status"))) {
                log.error("[Incidents@PunishmentController::uploadAttachment] Failed to save file: " + upload.getString("message"));
                badRequest(request, "Le fichier n'a pas pu être enregistré (taille maximale "
                        + (PunishmentAttachmentHelper.MAX_SIZE / (1024 * 1024)) + " Mo).");
                return;
            }
            String fileId = upload.getString("_id");
            JsonObject metadata = upload.getJsonObject("metadata", new JsonObject());
            // Taille RÉELLE lue dans le stockage, jamais celle annoncée par le client. Exemple : 12 Mo déposés -> refusé et retiré.
            storage.fileStats(fileId, stats -> {
                if (stats.failed() || stats.result().getSizeInBytes() > PunishmentAttachmentHelper.MAX_SIZE) {
                    storage.removeFile(fileId, removed -> { });
                    badRequest(request, "Le fichier dépasse la taille maximale de "
                            + (PunishmentAttachmentHelper.MAX_SIZE / (1024 * 1024)) + " Mo.");
                    return;
                }
                JsonObject file = new JsonObject()
                        .put(Field.ID, fileId)
                        .put(PunishmentAttachmentHelper.NAME, metadata.getString("filename", metadata.getString("name", "fichier")))
                        .put(PunishmentAttachmentHelper.CONTENT_TYPE, metadata.getString("content-type"))
                        .put(PunishmentAttachmentHelper.SIZE, stats.result().getSizeInBytes());
                // Trace du dépôt : seul un fichier déposé ici (par cet utilisateur) pourra être joint à une punition.
                PunishmentAttachmentDeposits.register(file.copy().put(Field._ID, fileId).put(PunishmentAttachmentDeposits.USER_ID, user.getUserId()))
                        .onSuccess(registered -> renderJson(request, file))
                        .onFailure(error -> {
                            storage.removeFile(fileId, removed -> { });
                            log.error("[Incidents@PunishmentController::uploadAttachment] Failed to register deposit: " + error.getMessage());
                            renderError(request);
                        });
            });
        }));
    }

    @Get("/punishments/:id/attachments/:fileId")
    @ApiDoc("Download a file attached to a duty punishment")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentAttachmentViewRight.class)
    public void getAttachment(final HttpServerRequest request) {
        String fileId = request.params().get("fileId");
        PunishmentAttachmentViewRight.findPunishment(request.params().get(Field.ID))
                .onFailure(error -> notFound(request))
                .onSuccess(punishment -> {
                    JsonObject file = PunishmentAttachmentHelper.find(punishment, fileId);
                    if (file == null) {
                        notFound(request);
                        return;
                    }
                    String name = file.getString(PunishmentAttachmentHelper.NAME, "fichier");
                    JsonObject metadata = new JsonObject()
                            .put("content-type", file.getString(PunishmentAttachmentHelper.CONTENT_TYPE))
                            .put("filename", name)
                            .put("name", name)
                            .put("size", file.getLong(PunishmentAttachmentHelper.SIZE));
                    storage.sendFile(fileId, name, request, false, metadata);
                });
    }

    @Put("/punishments/:id/acknowledge")
    @ApiDoc("Acknowledge receipt of a punishment (student or one of his/her guardians); the first acknowledgement is kept")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentAcknowledgeFamilyRight.class)
    // Pas de @Trace ici : sur une requête sans corps (PUT), le filtre de trace relit le corps déjà lu et lève « Request has already been read » ;
    // la réponse n'est alors jamais envoyée (refus comme succès). L'accusé garde sa propre trace : qui, quand, au nom de qui (acknowledged_*).
    public void acknowledge(final HttpServerRequest request) {
        acknowledge(request, false);
    }

    @Put("/punishments/:id/acknowledge/staff")
    @ApiDoc("Record the acknowledgement of a punishment on behalf of the family (staff with the acknowledge right)")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentAcknowledgeStaffRight.class)
    // Pas de @Trace ici : sur une requête sans corps (PUT), le filtre de trace relit le corps déjà lu et lève « Request has already been read » ;
    // la réponse n'est alors jamais envoyée (refus comme succès). L'accusé garde sa propre trace : qui, quand, au nom de qui (acknowledged_*).
    public void acknowledgeOnBehalf(final HttpServerRequest request) {
        acknowledge(request, true);
    }

    private void acknowledge(HttpServerRequest request, boolean onBehalf) {
        String punishmentId = request.params().get(Field.ID);
        UserUtils.getUserInfos(eb, request, user -> PunishmentAcknowledgements
                .record(punishmentId, PunishmentAcknowledgementHelper.build(user, onBehalf, new java.util.Date()))
                .onSuccess(result -> renderJson(request, result))
                .onFailure(error -> {
                    log.error("[Incidents@PunishmentController::acknowledge] " + error.getMessage());
                    renderError(request);
                }));
    }

    @Post("/punishments")
    @ApiDoc("Create punishment")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentsManageRight.class)
    @Trace(Actions.INCIDENT_PUNISHMENT_CREATION)
    public void post(final HttpServerRequest request) {
        RequestUtils.bodyToJson(request, body -> {
            UserUtils.getUserInfos(eb, request, user -> {
                punishmentService.create(user, body, result -> {
                    if (result.failed()) {
                        log.error(result.cause().getMessage());
                        if (result.cause() instanceof InvalidPunishmentException) {
                            badRequest(request, result.cause().getMessage());
                            return;
                        }
                        renderError(request);
                        return;
                    }
                    renderJson(request, result.result());
                });
            });
        });
    }

    @Put("/punishments")
    @ApiDoc("Update punishment")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentsManageRight.class)
    @Trace(Actions.INCIDENT_PUNISHMENT_UPDATE)
    public void put(final HttpServerRequest request) {
        RequestUtils.bodyToJson(request, body -> {
            UserUtils.getUserInfos(eb, request, user -> {
                punishmentService.update(user, body, result -> {
                    if (result.failed()) {
                        log.error(result.cause().getMessage());
                        if (result.cause() instanceof InvalidPunishmentException) {
                            badRequest(request, result.cause().getMessage());
                            return;
                        }
                        renderError(request);
                        return;
                    }
                    renderJson(request, result.result());
                });
            });
        });
    }

    @Delete("/punishments")
    @ApiDoc("Delete punishment")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentsManageRight.class)
    @Trace(Actions.INCIDENT_PUNISHMENT_DELETE)
    public void delete(final HttpServerRequest request) {
        if ((!request.params().contains("id") || !request.params().contains("grouped_punishment_id")) && !request.params().contains("structureId")) {
            badRequest(request);
            return;
        }

        String structureId = request.params().get(Field.STRUCTUREID);
        String punishmentId = request.params().get(Field.ID);
        String groupedPunishmentId = request.params().get(Field.GROUPED_PUNISHMENT_ID);

        UserUtils.getUserInfos(eb, request, user -> {
            request.pause();
            punishmentService.delete(user, structureId, punishmentId, groupedPunishmentId)
                    .onSuccess(result -> {
                        request.resume();
                        renderJson(request, result);
                    })
                    .onFailure(error -> {
                        request.resume();
                        log.error(error.getMessage());
                        renderError(request);
                    });
        });
    }

    @Get("/punishments/export")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentsViewRight.class)
    @ApiDoc("Export punishments")
    public void exportPunishments(HttpServerRequest request) {
        if (!request.params().contains(Field.STRUCTURE_ID)) {
            badRequest(request);
            return;
        }
        UserUtils.getUserInfos(eb, request, user -> {

            String domain = Renders.getHost(request);
            String locale = I18n.acceptLanguage(request);

            JsonObject params = new JsonObject()
                    .put(Field.STRUCTURE_ID, request.params().get(Field.STRUCTURE_ID))
                    .put(Field.START_AT, request.params().get(Field.START_AT))
                    .put(Field.END_AT, request.params().get(Field.END_AT))
                    .put(Field.STUDENT_ID, request.params().getAll(Field.STUDENT_ID))
                    .put(Field.GROUP_ID, request.params().getAll(Field.GROUP_ID))
                    .put(Field.TYPE_ID, request.params().getAll(Field.TYPE_ID))
                    .put(Field.PROCESS, request.params().getAll(Field.PROCESS))
                    .put(Field.ORDER, request.params().get(Field.ORDER))
                    .put(Field.REVERSE, request.params().get(Field.REVERSE))
                    .put(Field.USER, UserInfosHelper.toJSON(user))
                    .put(Field.LOCALE, locale)
                    .put(Field.DOMAIN, domain);

            exportData.export(IncidentsExportWorker.class.getName(), ExportActions.EXPORT_PUNISHMENTS,
                    ExportType.CSV.type(), params);

            punishmentService.get(user, request.params(), false, result -> {
                if (result.failed()) {
                    log.error("[PunishmentsController@exportPunishments] Failed to export Punishments" + result.cause().getMessage());
                    renderError(request);
                    return;
                }
                JsonArray punishments = result.result().getJsonArray("all");


                List<String> csvHeaders = new ArrayList<>(Arrays.asList(
                        "incidents.punishments.csv.header.student.lastName",
                        "incidents.punishments.csv.header.student.firstName",
                        "incidents.punishments.csv.header.classname",
                        "incidents.punishments.csv.header.type",
                        "incidents.punishments.csv.header.start.date",
                        "incidents.punishments.csv.header.end.date",
                        "incidents.punishments.csv.header.slots",
                        "incidents.punishments.csv.header.suspended",
                        "incidents.punishments.csv.header.description",
                        "incidents.punishments.csv.header.owner",
                        "incidents.punishments.csv.header.processed",
                        "incidents.punishments.csv.header.acknowledgement"));
                PunishmentsCSVExport pce = new PunishmentsCSVExport(punishments, domain, locale);
                pce.setRequest(request);
                pce.setHeader(csvHeaders);
                pce.export();
            });
        });
    }

    @Post("/punishments/students/absences")
    @SuppressWarnings("unchecked")
    @SecuredAction(value = "", type = ActionType.RESOURCE)
    @ResourceFilter(PunishmentsViewRight.class)
    @ApiDoc("Get students absences in a period")
    public void getStudentsAbsences(HttpServerRequest request) {
        RequestUtils.bodyToJson(request, pathPrefix + "punishmentAbsence", event -> {
            String starDate = event.getString("startAt");
            String endDate = event.getString("endAt");
            List<String> studentIds = event.getJsonArray("studentIds", new JsonArray()).getList();
            punishmentService.getAbsencesByStudentIds(studentIds, starDate, endDate, result -> {
                if (result.failed()) {
                    renderError(request);
                    return;
                }

                renderJson(request, new JsonObject().put("all", result.result()));
            });
        });
    }


}
