package fr.openent.presences.service.impl;

import fr.openent.presences.Presences;
import fr.openent.presences.common.helper.FutureHelper;
import fr.openent.presences.common.service.GroupService;
import fr.openent.presences.helper.ConfidentialReasonHelper;
import fr.openent.presences.helper.MissedHoursHelper;
import fr.openent.presences.service.MissedHoursService;
import fr.wseduc.webutils.Either;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.common.sql.Sql;
import org.entcore.common.sql.SqlResult;

import java.util.*;

public class DefaultMissedHoursService implements MissedHoursService {

    private static final Logger log = LoggerFactory.getLogger(DefaultMissedHoursService.class);

    /** États d'un registre d'appel : 1 à faire, 2 en cours, 3 terminé. Un appel non commencé n'est pas compté. */
    static final String STARTED_STATES = "(2, 3)";

    private final EventBus eb;
    private final GroupService groupService;

    public DefaultMissedHoursService(EventBus eb, GroupService groupService) {
        this.eb = eb;
        this.groupService = groupService;
    }

    @Override
    public Future<JsonObject> get(String structureId, String studentId, String start, String end) {
        String from = start + " 00:00:00";
        String to = end + " 23:59:59";
        return groupIds(structureId, studentId).compose(groups -> {
            Future<JsonArray> classRows = groups.isEmpty() ? Future.succeededFuture(new JsonArray()) : classMinutes(structureId, groups, from, to);
            Future<JsonArray> missedRows = missedMinutes(structureId, studentId, from, to);
            return Future.all(classRows, missedRows).compose(done ->
                    subjectNames(subjectIds(classRows.result(), missedRows.result())).map(names ->
                            MissedHoursHelper.build(classRows.result(), missedRows.result(), names)));
        });
    }

    private Future<List<String>> groupIds(String structureId, String studentId) {
        Promise<JsonArray> promise = Promise.promise();
        groupService.getUserGroups(Collections.singletonList(studentId), structureId, FutureHelper.handlerEitherPromise(promise));
        return promise.future().map(rows -> {
            List<String> ids = new ArrayList<>();
            for (Object o : rows) ids.add(((JsonObject) o).getString("id"));
            return ids;
        });
    }

    /** Durée des appels commencés des groupes de l'élève ; un registre rattaché à deux groupes de l'élève compte une fois. */
    private Future<JsonArray> classMinutes(String structureId, List<String> groups, String from, String to) {
        String query = "SELECT register.subject_id, COALESCE(SUM(EXTRACT(EPOCH FROM (register.end_date - register.start_date)) / 60), 0)::bigint AS minutes"
                + " FROM " + Presences.dbSchema + ".register"
                + " WHERE register.structure_id = ? AND register.state_id IN " + STARTED_STATES
                + " AND register.start_date >= ?::timestamp AND register.end_date <= ?::timestamp"
                + " AND register.id IN (SELECT register_id FROM " + Presences.dbSchema + ".rel_group_register WHERE group_id IN "
                + Sql.listPrepared(groups) + ")"
                + " GROUP BY register.subject_id";
        JsonArray params = new JsonArray().add(structureId).add(from).add(to).addAll(new JsonArray(groups));
        return run(query, params);
    }

    /**
     * Durée des absences (type 1) de l'élève, bornée à celle du cours de leur registre. Une absence à motif
     * confidentiel est écartée (ex. « Rendez-vous infirmière » : la famille ne la voit pas).
     */
    String missedQuery() {
        return "SELECT register.subject_id, COALESCE(SUM(GREATEST(0, EXTRACT(EPOCH FROM (LEAST(event.end_date, register.end_date)"
                + " - GREATEST(event.start_date, register.start_date))) / 60)), 0)::bigint AS minutes"
                + " FROM " + Presences.dbSchema + ".event"
                + " INNER JOIN " + Presences.dbSchema + ".register ON register.id = event.register_id"
                + " LEFT JOIN " + Presences.dbSchema + ".reason ON reason.id = event.reason_id"
                + " WHERE event.type_id = 1 AND event.student_id = ? AND register.structure_id = ?"
                + " AND register.start_date >= ?::timestamp AND register.end_date <= ?::timestamp"
                + ConfidentialReasonHelper.EXCLUDE_CONFIDENTIAL_SQL
                + " GROUP BY register.subject_id";
    }

    private Future<JsonArray> missedMinutes(String structureId, String studentId, String from, String to) {
        return run(missedQuery(), new JsonArray().add(studentId).add(structureId).add(from).add(to));
    }

    private Future<JsonArray> run(String query, JsonArray params) {
        Promise<JsonArray> promise = Promise.promise();
        Sql.getInstance().prepared(query, params, SqlResult.validResultHandler(FutureHelper.handlerEitherPromise(promise)));
        return promise.future();
    }

    private static List<String> subjectIds(JsonArray... rowSets) {
        Set<String> ids = new LinkedHashSet<>();
        for (JsonArray rows : rowSets) {
            for (Object o : rows) {
                String id = ((JsonObject) o).getString("subject_id");
                if (id != null && !id.isEmpty()) ids.add(id);
            }
        }
        return new ArrayList<>(ids);
    }

    /** Libellés des matières par le module vie scolaire ; en cas d'échec le tableau reste affiché, matières sans libellé. */
    private Future<Map<String, String>> subjectNames(List<String> ids) {
        if (ids.isEmpty()) return Future.succeededFuture(new HashMap<>());
        Promise<Map<String, String>> promise = Promise.promise();
        JsonObject action = new JsonObject().put("action", "matiere.getMatieres").put("idMatieres", new JsonArray(ids));
        eb.request("viescolaire", action, reply -> {
            Map<String, String> names = new HashMap<>();
            if (reply.failed() || !(reply.result().body() instanceof JsonObject)
                    || "error".equals(((JsonObject) reply.result().body()).getString("status"))) {
                log.error("[Presences@DefaultMissedHoursService::subjectNames] Libellés des matières indisponibles");
            } else {
                JsonArray results = fr.openent.presences.common.bus.BusResultHandler.getResults(reply);
                if (results == null) results = new JsonArray();
                for (Object o : results) {
                    JsonObject subject = (JsonObject) o;
                    names.put(subject.getString("id"), subject.getString("name", ""));
                }
            }
            promise.complete(names);
        });
        return promise.future();
    }
}
