package fr.openent.incidents.helper;

import fr.openent.presences.core.constants.Field;
import fr.wseduc.mongodb.MongoDb;
import fr.wseduc.webutils.Either;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.mongodb.MongoDbResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Trace des fichiers réellement déposés dans le stockage du module (collection Mongo « dépôts »).
 * Un identifiant de fichier n'est accepté dans une punition que s'il figure ici : impossible de joindre le fichier d'un
 * autre module en inventant ou en recopiant son identifiant. Chaque trace garde l'auteur du dépôt et la taille RÉELLE
 * mesurée dans le stockage. Exemple : { _id: "5f3a", user_id: "u1", name: "exercices.pdf", content_type: "application/pdf", size: 204800 }.
 */
public class PunishmentAttachmentDeposits {
    public static final String TABLE = "presences.punishment_attachment_deposits";
    public static final String USER_ID = "user_id";
    /** Date du dépôt en millisecondes (epoch). Les anciens dépôts n'en ont pas : la purge les ignore. */
    public static final String DEPOSITED_AT = "deposited_at";

    private PunishmentAttachmentDeposits() {
    }

    /** Enregistre un dépôt ; échoue si l'écriture en base échoue (le fichier doit alors être retiré par l'appelant). */
    public static Future<Void> register(JsonObject deposit) {
        Promise<Void> promise = Promise.promise();
        if (!deposit.containsKey(DEPOSITED_AT)) deposit.put(DEPOSITED_AT, System.currentTimeMillis());
        MongoDb.getInstance().save(TABLE, deposit, message -> {
            Either<String, JsonObject> result = MongoDbResult.validResult(message);
            if (result.isLeft()) promise.fail(result.left().getValue());
            else promise.complete();
        });
        return promise.future();
    }

    /** Dépôts connus parmi ces identifiants, indexés par identifiant ; un identifiant inconnu est absent du résultat. */
    public static Future<Map<String, JsonObject>> find(Collection<String> fileIds) {
        Promise<Map<String, JsonObject>> promise = Promise.promise();
        if (fileIds == null || fileIds.isEmpty()) return Future.succeededFuture(new HashMap<>());
        JsonObject query = new JsonObject().put(Field._ID, new JsonObject().put("$in", new JsonArray(new java.util.ArrayList<>(fileIds))));
        MongoDb.getInstance().find(TABLE, query, message -> {
            Either<String, JsonArray> result = MongoDbResult.validResults(message);
            if (result.isLeft()) {
                promise.fail(result.left().getValue());
                return;
            }
            Map<String, JsonObject> deposits = new HashMap<>();
            for (Object item : result.right().getValue()) {
                JsonObject deposit = (JsonObject) item;
                deposits.put(deposit.getString(Field._ID), deposit);
            }
            promise.complete(deposits);
        });
        return promise.future();
    }

    /** Dépôts datés d'avant la date limite (epoch ms) ; ceux sans date ne sont jamais retournés. */
    public static Future<List<JsonObject>> findDepositedBefore(long cutoffMs) {
        Promise<List<JsonObject>> promise = Promise.promise();
        JsonObject query = new JsonObject().put(DEPOSITED_AT, new JsonObject().put("$lt", cutoffMs));
        MongoDb.getInstance().find(TABLE, query, message -> {
            Either<String, JsonArray> result = MongoDbResult.validResults(message);
            if (result.isLeft()) {
                promise.fail(result.left().getValue());
                return;
            }
            List<JsonObject> deposits = new ArrayList<>();
            for (Object item : result.right().getValue()) deposits.add((JsonObject) item);
            promise.complete(deposits);
        });
        return promise.future();
    }

    /** Efface la trace d'un fichier retiré du stockage. */
    public static void remove(String fileId) {
        MongoDb.getInstance().delete(TABLE, new JsonObject().put(Field._ID, fileId), message -> { });
    }
}
