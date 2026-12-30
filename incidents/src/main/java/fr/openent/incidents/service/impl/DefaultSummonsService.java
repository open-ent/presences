package fr.openent.incidents.service.impl;

import fr.openent.incidents.enums.SummonsState;
import fr.openent.incidents.helper.SummonsAccessHelper;
import fr.openent.incidents.helper.SummonsQueryHelper;
import fr.openent.incidents.model.ForbiddenSummonsException;
import fr.openent.incidents.model.InvalidSummonsException;
import fr.openent.incidents.model.SummonsFilter;
import fr.openent.incidents.model.SummonsRequest;
import fr.openent.incidents.security.punishment.PunishmentAttachmentViewRight;
import fr.openent.incidents.service.SummonsService;
import fr.openent.presences.common.service.UserService;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.sql.Sql;
import org.entcore.common.sql.SqlResult;
import org.entcore.common.user.UserInfos;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public class DefaultSummonsService implements SummonsService {
    private static final String NOT_FOUND = "Cette convocation n'existe plus.";

    private final UserService userService;
    private final Function<String, Future<JsonObject>> punishmentFinder;

    public DefaultSummonsService(UserService userService) {
        this(userService, PunishmentAttachmentViewRight::findPunishment);
    }

    /** punishmentFinder : lecture d'une punition par identifiant (remplaçable dans les tests). */
    DefaultSummonsService(UserService userService, Function<String, Future<JsonObject>> punishmentFinder) {
        this.userService = userService;
        this.punishmentFinder = punishmentFinder;
    }

    @Override
    public Future<JsonArray> create(UserInfos user, String structureId, SummonsRequest request) {
        return checkStudents(user, structureId, request.getStudentIds())
                .compose(checked -> checkOrigin(structureId, request))
                .compose(checked -> rows(SummonsQueryHelper.create(structureId, user.getUserId(), request)))
                .compose(this::withNames);
    }

    /** Chaque élève doit être inscrit dans l'établissement et, pour un enseignant limité à ses classes, dans l'une d'elles. */
    private Future<Void> checkStudents(UserInfos user, String structureId, List<String> studentIds) {
        return userService.getStudents(structureId, studentIds, null, null).compose(found -> {
            if (!ids(found).containsAll(studentIds)) {
                return Future.failedFuture(new ForbiddenSummonsException("Au moins un élève choisi n'est pas inscrit dans cet établissement."));
            }
            if (!SummonsAccessHelper.limitedToOwnClasses(user)) return Future.succeededFuture();
            return userService.getStudentsFromTeacher(user.getUserId(), structureId).compose(own -> new HashSet<>(own).containsAll(studentIds)
                    ? Future.<Void>succeededFuture()
                    : Future.<Void>failedFuture(new ForbiddenSummonsException("Au moins un élève choisi n'est dans aucune de vos classes.")));
        });
    }

    /** Punition ou sanction d'origine : elle doit exister, dans cet établissement, pour l'élève convoqué. */
    private Future<Void> checkOrigin(String structureId, SummonsRequest request) {
        if (request.getOriginId() == null || !request.getOriginType().isPunishment()) return Future.succeededFuture();
        ForbiddenSummonsException refusal = new ForbiddenSummonsException("La punition ou la sanction d'origine ne correspond pas à cet élève.");
        return punishmentFinder.apply(request.getOriginId())
                .recover(error -> Future.failedFuture(refusal))
                .compose(punishment -> structureId.equals(punishment.getString("structure_id"))
                        && request.getStudentIds().get(0).equals(punishment.getString("student_id"))
                        ? Future.<Void>succeededFuture() : Future.<Void>failedFuture(refusal));
    }

    @Override
    public Future<JsonObject> list(UserInfos user, String structureId, SummonsFilter filter) {
        String convenerId = SummonsAccessHelper.seesAll(user) ? null : user.getUserId();
        return page(SummonsQueryHelper.count(structureId, convenerId, filter), SummonsQueryHelper.list(structureId, convenerId, filter), filter);
    }

    @Override
    public Future<JsonObject> listForStudents(List<String> studentIds, SummonsFilter filter) {
        if (studentIds.isEmpty()) return Future.succeededFuture(pageOf(filter, 0, new JsonArray()));
        return page(SummonsQueryHelper.countForStudents(studentIds, filter), SummonsQueryHelper.listForStudents(studentIds, filter), filter);
    }

    private Future<JsonObject> page(SummonsQueryHelper.Query count, SummonsQueryHelper.Query list, SummonsFilter filter) {
        return rows(count).compose(total -> rows(list).compose(this::withNames)
                .map(all -> pageOf(filter, total.getJsonObject(0).getLong("count"), all)));
    }

    /** Exemple : 41 convocations par pages de 20 → page_count = 3. */
    private static JsonObject pageOf(SummonsFilter filter, long total, JsonArray all) {
        return new JsonObject().put("page", filter.getPage()).put("page_count", (total + filter.getLimit() - 1) / filter.getLimit())
                .put("total", total).put("all", all);
    }

    @Override
    public Future<JsonObject> find(long id) {
        return rows(SummonsQueryHelper.find(id)).map(rows -> rows.isEmpty() ? null : rows.getJsonObject(0));
    }

    @Override
    public Future<JsonObject> update(long id, SummonsRequest request) {
        return existing(id).compose(current -> {
            LocalDateTime before = SummonsRequest.parseDate(current.getString("date"));
            boolean rescheduled = !before.equals(request.getDate());
            boolean moved = rescheduled || !request.getPlace().equals(current.getString("place"));
            // Corriger le motif d'une convocation du matin reste possible ; la déplacer dans le passé, non.
            if (rescheduled) SummonsRequest.checkNotPast(request.getDate(), SummonsQueryHelper.now());
            return single(SummonsQueryHelper.update(id, request, moved), "Seule une convocation prévue peut être modifiée.")
                    .map(updated -> updated.put("moved", moved));
        });
    }

    @Override
    public Future<JsonObject> changeState(long id, SummonsState target) {
        return existing(id).compose(current -> {
            if (target == SummonsState.NOT_HONORED && SummonsRequest.parseDate(current.getString("date")).isAfter(SummonsQueryHelper.now())) {
                throw new InvalidSummonsException("L'heure de la convocation n'est pas encore passée : elle ne peut pas être « non honorée ».");
            }
            return single(SummonsQueryHelper.changeState(id, target), "Ce changement d'état n'est pas possible depuis l'état actuel de la convocation.");
        });
    }

    @Override
    public Future<JsonObject> read(long id, String userId, boolean asStudent) {
        return single(SummonsQueryHelper.read(id, userId, asStudent), NOT_FOUND);
    }

    private Future<JsonObject> existing(long id) {
        return find(id).compose(current -> current == null
                ? Future.failedFuture(new InvalidSummonsException(NOT_FOUND)) : Future.succeededFuture(current));
    }

    /** Écriture d'une ligne ; aucune ligne touchée = règle métier non respectée. */
    private Future<JsonObject> single(SummonsQueryHelper.Query query, String refusal) {
        return rows(query).compose(rows -> rows.isEmpty()
                ? Future.failedFuture(new InvalidSummonsException(refusal))
                : withNames(rows).map(named -> named.getJsonObject(0)));
    }

    private static Future<JsonArray> rows(SummonsQueryHelper.Query query) {
        Promise<JsonArray> promise = Promise.promise();
        Sql.getInstance().prepared(query.sql, query.params, SqlResult.validResultHandler(result -> {
            if (result.isLeft()) promise.fail(result.left().getValue());
            else promise.complete(result.right().getValue());
        }));
        return promise.future();
    }

    /** Ajoute student_name, class_name et convener_name (annuaire). Un compte supprimé donne un nom vide. */
    private Future<JsonArray> withNames(JsonArray rows) {
        if (rows.isEmpty()) return Future.succeededFuture(rows);
        Set<String> students = new HashSet<>();
        Set<String> users = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            students.add(rows.getJsonObject(i).getString("student_id"));
            users.add(rows.getJsonObject(i).getString("convener_id"));
        }
        users.addAll(students);
        return userService.getUsers(new ArrayList<>(users)).compose(people -> userService.getStudents(new ArrayList<>(students)).map(classes -> {
            Map<String, String> names = column(people, "displayName");
            Map<String, String> classNames = column(classes, "className");
            for (int i = 0; i < rows.size(); i++) {
                JsonObject row = rows.getJsonObject(i);
                row.put("student_name", names.getOrDefault(row.getString("student_id"), ""))
                        .put("class_name", classNames.getOrDefault(row.getString("student_id"), ""))
                        .put("convener_name", names.getOrDefault(row.getString("convener_id"), ""));
            }
            return rows;
        }));
    }

    private static Map<String, String> column(JsonArray people, String key) {
        Map<String, String> values = new HashMap<>();
        for (int i = 0; i < people.size(); i++) {
            JsonObject person = people.getJsonObject(i);
            if (person.getString(key) != null) values.putIfAbsent(person.getString("id"), person.getString(key));
        }
        return values;
    }

    private static Set<String> ids(JsonArray people) {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < people.size(); i++) ids.add(people.getJsonObject(i).getString("id"));
        return ids;
    }
}
