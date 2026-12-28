package fr.openent.presences.helper;

import fr.openent.presences.core.constants.Field;
import fr.openent.presences.enums.EventTypeEnum;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;

import java.util.ArrayList;
import java.util.List;

/**
 * Accusé de réception d'une observation (événement de type remarque) : règles d'accès et requêtes SQL.
 * Colonnes de presences.event : acknowledged_at, acknowledged_by, acknowledged_by_name, acknowledged_on_behalf.
 * Exemple : la mère de l'élève A accuse l'observation de A -> acknowledged_on_behalf = false ; la vie scolaire saisit
 * l'accusé au nom de la famille -> acknowledged_on_behalf = true, avec le nom de l'agent. Le premier accusé est conservé.
 */
public final class RemarkAcknowledgementHelper {
    public static final String ACKNOWLEDGED_AT = "acknowledged_at";
    public static final String ACKNOWLEDGED_BY = "acknowledged_by";
    public static final String ACKNOWLEDGED_BY_NAME = "acknowledged_by_name";
    public static final String ACKNOWLEDGED_ON_BEHALF = "acknowledged_on_behalf";
    public static final String ALREADY = "already";

    private static final String ACK_COLUMNS = "e.acknowledged_at, e.acknowledged_by, e.acknowledged_by_name, e.acknowledged_on_behalf";

    private RemarkAcknowledgementHelper() {
    }

    private static boolean isRemark(JsonObject event) {
        return event != null && EventTypeEnum.REMARK.getType().equals(event.getInteger(Field.TYPE_ID));
    }

    /**
     * Qui voit les observations d'un élève et peut accuser pour la famille : l'élève lui-même ou l'un de ses responsables,
     * avec le droit de consultation des événements de l'élève. Exemple : parent de A -> A oui, B non.
     */
    public static boolean canActAsFamily(UserInfos user, String studentId, boolean viewRight) {
        if (user == null || studentId == null || !viewRight) return false;
        if (studentId.equals(user.getUserId())) return true;
        List<String> children = user.getChildrenIds() == null ? new ArrayList<>() : user.getChildrenIds();
        return children.contains(studentId);
    }

    /** Accusé de la famille : l'événement doit être une observation de CET élève (ou de l'enfant du responsable). */
    public static boolean canAcknowledgeAsFamily(UserInfos user, JsonObject event, boolean viewRight) {
        return isRemark(event) && canActAsFamily(user, event.getString(Field.STUDENT_ID), viewRight);
    }

    /**
     * Accusé saisi par le personnel au nom de la famille : droit dédié ET établissement de l'observation (ou
     * super-administrateur).
     */
    public static boolean canAcknowledgeAsStaff(UserInfos user, JsonObject event, boolean staffRight, boolean superAdmin) {
        if (user == null || !isRemark(event)) return false;
        if (superAdmin) return true;
        String structureId = event.getString(Field.STRUCTURE_ID);
        return staffRight && structureId != null && user.getStructures() != null && user.getStructures().contains(structureId);
    }

    /** Nom affiché de l'auteur de l'accusé (« Prénom Nom »). */
    public static String authorName(UserInfos user) {
        return ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
    }

    /** Lecture de l'observation avec son établissement (via le registre) et son accusé éventuel. */
    public static JsonObject lookupStatement(long eventId) {
        return statement("SELECT e.id, e.student_id, e.type_id, r.structure_id, " + ACK_COLUMNS
                + " FROM presences.event e JOIN presences.register r ON r.id = e.register_id WHERE e.id = ?",
                new JsonArray().add(eventId));
    }

    /**
     * Pose l'accusé : le premier gagne (« acknowledged_at IS NULL » évalué par la base, atomique). Une ligne renvoyée = écrit ;
     * aucune ligne = un accusé existait déjà. La date est celle du serveur de base de données.
     */
    public static JsonObject acknowledgeStatement(long eventId, UserInfos user, boolean onBehalf) {
        return statement("UPDATE presences.event SET acknowledged_at = now(), acknowledged_by = ?, acknowledged_by_name = ?,"
                        + " acknowledged_on_behalf = ? WHERE id = ? AND type_id = ? AND acknowledged_at IS NULL RETURNING id",
                new JsonArray().add(user.getUserId()).add(authorName(user)).add(onBehalf).add(eventId)
                        .add(EventTypeEnum.REMARK.getType()));
    }

    /**
     * Observations d'un élève pour la famille, les plus récentes d'abord ; observations vides écartées ;
     * filtres facultatifs : établissement, début, fin (dates « aaaa-mm-jj »).
     */
    public static JsonObject listStatement(String studentId, String structureId, String start, String end) {
        StringBuilder query = new StringBuilder("SELECT e.id, e.student_id, e.start_date, e.end_date, e.comment, e.owner, e.created,"
                + " r.structure_id, " + ACK_COLUMNS
                + " FROM presences.event e JOIN presences.register r ON r.id = e.register_id"
                + " WHERE e.student_id = ? AND e.type_id = ? AND e.comment IS NOT NULL AND e.comment <> ''");
        JsonArray values = new JsonArray().add(studentId).add(EventTypeEnum.REMARK.getType());
        if (structureId != null && !structureId.isEmpty()) {
            query.append(" AND r.structure_id = ?");
            values.add(structureId);
        }
        if (start != null && !start.isEmpty()) {
            query.append(" AND e.start_date >= ?::timestamp");
            values.add(start + "T00:00:00");
        }
        if (end != null && !end.isEmpty()) {
            query.append(" AND e.start_date <= ?::timestamp");
            values.add(end + "T23:59:59");
        }
        query.append(" ORDER BY e.start_date DESC, e.id DESC");
        return statement(query.toString(), values);
    }

    /** Accusé présent sur la ligne lue (vide si l'observation n'a pas été accusée). */
    public static JsonObject existing(JsonObject event) {
        JsonObject ack = new JsonObject();
        if (event == null || event.getString(ACKNOWLEDGED_AT) == null) return ack;
        for (String key : new String[]{ACKNOWLEDGED_AT, ACKNOWLEDGED_BY, ACKNOWLEDGED_BY_NAME, ACKNOWLEDGED_ON_BEHALF}) {
            if (event.getValue(key) != null) ack.put(key, event.getValue(key));
        }
        return ack;
    }

    /** Réponse des routes d'accusé : l'accusé retenu + « already » (true si un accusé plus ancien a été conservé). */
    public static JsonObject response(long eventId, JsonObject retained, boolean already) {
        return retained.copy().put(Field.ID, eventId).put(ALREADY, already);
    }

    private static JsonObject statement(String query, JsonArray values) {
        return new JsonObject().put("statement", query).put("values", values);
    }
}
