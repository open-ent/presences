package fr.openent.presences.helper;

import fr.openent.presences.core.constants.Field;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.sql.Sql;
import org.entcore.common.sql.SqlResult;
import org.entcore.common.user.UserInfos;

/** Accès base de l'accusé de réception des observations (requêtes construites par {@link RemarkAcknowledgementHelper}). */
public final class RemarkAcknowledgements {
    private RemarkAcknowledgements() {
    }

    private static Future<JsonArray> run(JsonObject statement) {
        Promise<JsonArray> promise = Promise.promise();
        Sql.getInstance().prepared(statement.getString("statement"), statement.getJsonArray("values"),
                SqlResult.validResultHandler(either -> {
                    if (either.isLeft()) promise.fail(either.left().getValue());
                    else promise.complete(either.right().getValue());
                }));
        return promise.future();
    }

    /** Observation (ligne presences.event + établissement) ; échoue si l'identifiant est invalide ou absent. */
    public static Future<JsonObject> find(String eventId) {
        long id;
        try {
            id = Long.parseLong(eventId);
        } catch (NumberFormatException | NullPointerException e) {
            return Future.failedFuture("invalid event id");
        }
        return run(RemarkAcknowledgementHelper.lookupStatement(id)).compose(rows -> rows.isEmpty()
                ? Future.failedFuture("event not found") : Future.succeededFuture(rows.getJsonObject(0)));
    }

    /** Observations d'un élève pour la famille. */
    public static Future<JsonArray> list(String studentId, String structureId, String start, String end) {
        return run(RemarkAcknowledgementHelper.listStatement(studentId, structureId, start, end));
    }

    /** Pose l'accusé (le premier est conservé) et renvoie l'accusé retenu + « already ». */
    public static Future<JsonObject> record(String eventId, UserInfos user, boolean onBehalf) {
        long id = Long.parseLong(eventId);
        return run(RemarkAcknowledgementHelper.acknowledgeStatement(id, user, onBehalf))
                .compose(written -> find(eventId).map(event -> RemarkAcknowledgementHelper.response(
                        id, RemarkAcknowledgementHelper.existing(event), written.isEmpty())));
    }
}
