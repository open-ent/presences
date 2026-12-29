package fr.openent.incidents.helper;

import fr.openent.incidents.Incidents;
import fr.openent.incidents.enums.SummonsState;
import fr.openent.incidents.model.SummonsFilter;
import fr.openent.incidents.model.SummonsRequest;
import io.vertx.core.json.JsonArray;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;

/** Requêtes SQL des convocations : texte et paramètres, sans accès à la base (donc testables). */
public final class SummonsQueryHelper {
    /** Fuseau de l'établissement. Le module ne connaît pas de fuseau par établissement : celui de la métropole par défaut. */
    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Europe/Paris");
    private static final DateTimeFormatter SQL_DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss");
    private static final String TEXT_DATE = "'YYYY-MM-DD\"T\"HH24:MI:SS'";

    private SummonsQueryHelper() {
    }

    /** Requête préparée et ses paramètres, dans l'ordre des « ? ». */
    public static final class Query {
        public final String sql;
        public final JsonArray params;

        Query(String sql, JsonArray params) {
            this.sql = sql;
            this.params = params;
        }
    }

    private static String table() {
        return Incidents.dbSchema + ".summons";
    }

    /** Instant enregistré → heure de l'établissement. Exemple : 13:30 UTC en janvier → « 2027-01-12T14:30:00 ». */
    private static String local(String column) {
        return "to_char(" + column + " AT TIME ZONE '" + DEFAULT_ZONE.getId() + "', " + TEXT_DATE + ") AS " + column;
    }

    private static String columns() {
        return "id, structure_id, student_id, to_char(summoned_at, " + TEXT_DATE + ") AS date, place, reason, convener_id, " +
                "origin_type, origin_id, state, " + local("student_read_at") + ", " + local("family_read_at") + ", family_read_by, " +
                local("created_at") + ", " + local("updated_at");
    }

    private static String marks(int count) {
        return String.join(", ", Collections.nCopies(count, "?"));
    }

    /** Une ligne par élève, en une seule instruction : tout est créé ou rien ne l'est. */
    public static Query create(String structureId, String convenerId, SummonsRequest request) {
        JsonArray params = new JsonArray();
        for (String studentId : request.getStudentIds()) {
            params.add(structureId).add(studentId).add(request.getDate().format(SQL_DATE)).add(request.getPlace())
                    .add(request.getReason()).add(convenerId);
            if (request.getOriginType() == null) params.addNull();
            else params.add(request.getOriginType().name());
            if (request.getOriginId() == null) params.addNull();
            else params.add(request.getOriginId());
        }
        String values = String.join(", ", Collections.nCopies(request.getStudentIds().size(), "(?, ?, ?::timestamp, ?, ?, ?, ?, ?)"));
        return new Query("INSERT INTO " + table() + " (structure_id, student_id, summoned_at, place, reason, convener_id, " +
                "origin_type, origin_id) VALUES " + values + " RETURNING " + columns(), params);
    }

    public static Query find(long id) {
        return new Query("SELECT " + columns() + " FROM " + table() + " WHERE id = ?", new JsonArray().add(id));
    }

    /** convenerId null = convocations de tous les collègues. */
    public static Query count(String structureId, String convenerId, SummonsFilter filter) {
        JsonArray params = new JsonArray();
        return new Query("SELECT COUNT(*) AS count FROM " + table() + staffWhere(structureId, convenerId, filter, params), params);
    }

    public static Query list(String structureId, String convenerId, SummonsFilter filter) {
        JsonArray params = new JsonArray();
        String where = staffWhere(structureId, convenerId, filter, params);
        return page(where, params, filter);
    }

    private static String staffWhere(String structureId, String convenerId, SummonsFilter filter, JsonArray params) {
        StringBuilder where = new StringBuilder(" WHERE structure_id = ?");
        params.add(structureId);
        if (convenerId != null) {
            where.append(" AND convener_id = ?");
            params.add(convenerId);
        }
        if (!filter.getStudentIds().isEmpty()) in(where, "student_id", filter.getStudentIds(), params);
        filter(where, filter, params);
        return where.toString();
    }

    /** Vue famille : studentIds vient de la session et n'est jamais vide (contrôlé par l'appelant). */
    public static Query countForStudents(List<String> studentIds, SummonsFilter filter) {
        JsonArray params = new JsonArray();
        return new Query("SELECT COUNT(*) AS count FROM " + table() + familyWhere(studentIds, filter, params), params);
    }

    public static Query listForStudents(List<String> studentIds, SummonsFilter filter) {
        JsonArray params = new JsonArray();
        String where = familyWhere(studentIds, filter, params);
        return page(where, params, filter);
    }

    private static String familyWhere(List<String> studentIds, SummonsFilter filter, JsonArray params) {
        StringBuilder where = new StringBuilder(" WHERE student_id IN (").append(marks(studentIds.size())).append(")");
        studentIds.forEach(params::add);
        filter(where, filter, params);
        return where.toString();
    }

    private static void in(StringBuilder where, String column, List<String> values, JsonArray params) {
        where.append(" AND ").append(column).append(" IN (").append(marks(values.size())).append(")");
        values.forEach(params::add);
    }

    private static void filter(StringBuilder where, SummonsFilter filter, JsonArray params) {
        if (filter.getStart() != null) {
            where.append(" AND summoned_at >= ?::date");
            params.add(filter.getStart().toString());
        }
        if (filter.getEnd() != null) {
            // Jour de fin compris : « jusqu'au 12 » garde une convocation du 12 à 17 h.
            where.append(" AND summoned_at < (?::date + interval '1 day')");
            params.add(filter.getEnd().toString());
        }
        if (!filter.getStates().isEmpty()) in(where, "state", filter.getStates(), params);
    }

    private static Query page(String where, JsonArray params, SummonsFilter filter) {
        params.add(filter.getLimit()).add((long) filter.getPage() * filter.getLimit());
        return new Query("SELECT " + columns() + " FROM " + table() + where + " ORDER BY summoned_at DESC, id DESC LIMIT ? OFFSET ?", params);
    }

    /**
     * Modifie une convocation encore prévue. Si la date ou le lieu change, les accusés de lecture sont effacés : ils portaient
     * sur l'ancien rendez-vous. Aucune ligne renvoyée = la convocation n'est plus « prévue ».
     */
    public static Query update(long id, SummonsRequest request, boolean moved) {
        return new Query("UPDATE " + table() + " SET summoned_at = ?::timestamp, place = ?, reason = ?, updated_at = now()" +
                (moved ? ", student_read_at = NULL, family_read_at = NULL, family_read_by = NULL" : "") +
                " WHERE id = ? AND state = 'PLANNED' RETURNING " + columns(),
                new JsonArray().add(request.getDate().format(SQL_DATE)).add(request.getPlace()).add(request.getReason()).add(id));
    }

    /** La condition sur l'état courant rend la transition sûre si deux personnes agissent en même temps. */
    public static Query changeState(long id, SummonsState target) {
        List<String> from = SummonsState.names(target.allowedFrom());
        JsonArray params = new JsonArray().add(target.name()).add(id);
        from.forEach(params::add);
        return new Query("UPDATE " + table() + " SET state = ?, updated_at = now() WHERE id = ? AND state IN (" + marks(from.size()) +
                ") RETURNING " + columns(), params);
    }

    /** Accusé de lecture : COALESCE garde le premier. Exemple : la mère lit le 3, le père le 5 → la date du 3 reste. */
    public static Query read(long id, String userId, boolean asStudent) {
        if (asStudent) {
            return new Query("UPDATE " + table() + " SET student_read_at = COALESCE(student_read_at, now()) WHERE id = ? RETURNING " + columns(),
                    new JsonArray().add(id));
        }
        return new Query("UPDATE " + table() + " SET family_read_by = COALESCE(family_read_by, ?), " +
                "family_read_at = COALESCE(family_read_at, now()) WHERE id = ? RETURNING " + columns(), new JsonArray().add(userId).add(id));
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(DEFAULT_ZONE);
    }
}
