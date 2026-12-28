package fr.openent.incidents.helper;

import fr.openent.incidents.security.punishment.PunishmentAttachmentViewRight;
import fr.openent.presences.core.constants.Field;
import fr.wseduc.mongodb.MongoDb;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonObject;

/**
 * Écriture de l'accusé de réception d'une punition dans MongoDB.
 * Le premier accusé gagne : la mise à jour ne s'applique que si la punition n'a pas encore d'accusé (critère
 * « acknowledged_at absent », atomique côté base). Un second accusé, même d'une autre personne, ne remplace rien.
 */
public final class PunishmentAcknowledgements {
    private static final String TABLE = "presences.punishments";

    private PunishmentAcknowledgements() {
    }

    /**
     * Pose {@code ack} sur la punition. Renvoie la réponse de la route : l'accusé retenu (le nouveau, ou l'ancien s'il
     * existait déjà) et « already ».
     */
    public static Future<JsonObject> record(String punishmentId, JsonObject ack) {
        Promise<JsonObject> promise = Promise.promise();
        JsonObject criteria = new JsonObject().put(Field._ID, punishmentId)
                .put(PunishmentAcknowledgementHelper.ACKNOWLEDGED_AT, new JsonObject().put("$exists", false));
        MongoDb.getInstance().update(TABLE, criteria, new JsonObject().put("$set", ack), message -> {
            JsonObject body = message.body();
            if (body == null || !"ok".equals(body.getString("status"))) {
                promise.fail("failed to acknowledge punishment " + punishmentId);
                return;
            }
            boolean written = body.getInteger("number", 0) > 0;
            if (written) {
                promise.complete(PunishmentAcknowledgementHelper.response(punishmentId, ack, false));
                return;
            }
            // Rien d'écrit : un accusé existe déjà (ou la punition a disparu entre-temps) -> on renvoie l'accusé conservé.
            PunishmentAttachmentViewRight.findPunishment(punishmentId)
                    .onFailure(promise::fail)
                    .onSuccess(punishment -> promise.complete(PunishmentAcknowledgementHelper.response(
                            punishmentId, PunishmentAcknowledgementHelper.existing(punishment), true)));
        });
        return promise.future();
    }
}
