package fr.openent.presences.helper;

import fr.openent.presences.Presences;
import fr.openent.presences.core.constants.Field;
import fr.wseduc.webutils.Either;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.common.sql.Sql;
import org.entcore.common.sql.SqlResult;
import org.entcore.common.storage.Storage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Accès base et stockage du document joint des dispenses : traces de dépôt, recherche du document, comptage des références et
 * retrait des fichiers qui ne sont plus référencés. Une dispense créée pour N élèves (ou récurrente, donc générée en plusieurs
 * dispenses ponctuelles) partage le même fichier : il n'est retiré qu'avec la dernière dispense qui le référence.
 * Exemple : fichier partagé par 3 élèves ; on supprime la dispense du 1er -> 2 références, fichier gardé ; les deux autres -> 0, retiré.
 */
public class ExemptionAttachmentStore {
    private static final Logger LOGGER = LoggerFactory.getLogger(ExemptionAttachmentStore.class);
    private static final String DEPOSIT = Presences.dbSchema + ".exemption_attachment_deposit";
    private static final String EXEMPTION = Presences.dbSchema + ".exemption";
    private static final String RECURSIVE = Presences.dbSchema + ".exemption_recursive";

    /** Âge calculé côté base (même fuseau que created_at, « timestamp sans fuseau » rempli par now()). Exemple : dépôt de 30 h -> age_ms = 108000000. */
    static final String STALE_DEPOSITS_QUERY = "SELECT id, (extract(epoch FROM (now()::timestamp - created_at)) * 1000)::bigint AS age_ms FROM "
            + DEPOSIT + " WHERE created_at IS NOT NULL AND created_at < now()::timestamp - (? * interval '1 millisecond')";

    private final Storage storage;

    public ExemptionAttachmentStore(Storage storage) {
        this.storage = storage;
    }

    public Storage storage() {
        return storage;
    }

    /** Enregistre un dépôt ; échoue si l'écriture échoue (le fichier doit alors être retiré par l'appelant). */
    public Future<Void> registerDeposit(String fileId, String userId, JsonObject file) {
        Promise<Void> promise = Promise.promise();
        String query = "INSERT INTO " + DEPOSIT + " (id, user_id, name, content_type, size) VALUES (?, ?, ?, ?, ?)";
        JsonArray values = new JsonArray().add(fileId).add(userId).add(file.getString(ExemptionAttachmentHelper.NAME))
                .add(file.getString(ExemptionAttachmentHelper.CONTENT_TYPE)).add(file.getLong(ExemptionAttachmentHelper.SIZE));
        Sql.getInstance().prepared(query, values, SqlResult.validUniqueResultHandler(result -> {
            if (result.isLeft()) promise.fail(result.left().getValue());
            else promise.complete();
        }));
        return promise.future();
    }

    /** Dépôt connu (colonnes id, user_id, name, content_type, size) ; null si l'identifiant est inconnu. */
    public Future<JsonObject> findDeposit(String fileId) {
        Promise<JsonObject> promise = Promise.promise();
        String query = "SELECT id, user_id, name, content_type, size FROM " + DEPOSIT + " WHERE id = ?";
        Sql.getInstance().prepared(query, new JsonArray().add(fileId), SqlResult.validUniqueResultHandler(result -> {
            if (result.isLeft()) promise.fail(result.left().getValue());
            else promise.complete(result.right().getValue().isEmpty() ? null : result.right().getValue());
        }));
        return promise.future();
    }

    /** Identifiant du document actuellement joint à la dispense (ponctuelle ou récurrente) ; null s'il n'y en a pas. */
    public Future<String> previousAttachmentId(boolean recursive, Integer exemptionId) {
        Promise<String> promise = Promise.promise();
        String query = "SELECT attachment_id FROM " + (recursive ? RECURSIVE : EXEMPTION) + " WHERE id = ?";
        Sql.getInstance().prepared(query, new JsonArray().add(exemptionId), SqlResult.validUniqueResultHandler(result -> {
            if (result.isLeft()) promise.fail(result.left().getValue());
            else promise.complete(result.right().getValue().getString("attachment_id"));
        }));
        return promise.future();
    }

    /** Document d'une dispense, avec son établissement : { structure_id, attachment_id, attachment_name, … } ; null si aucune dispense ne le référence. */
    public Future<JsonObject> findReferenced(String fileId) {
        Promise<JsonObject> promise = Promise.promise();
        if (fileId == null || fileId.isEmpty()) return Future.succeededFuture(null);
        String columns = "structure_id, attachment_id, attachment_name, attachment_content_type, attachment_size";
        String query = "SELECT " + columns + " FROM " + EXEMPTION + " WHERE attachment_id = ? " +
                "UNION ALL SELECT " + columns + " FROM " + RECURSIVE + " WHERE attachment_id = ? LIMIT 1";
        Sql.getInstance().prepared(query, new JsonArray().add(fileId).add(fileId), SqlResult.validUniqueResultHandler(result -> {
            if (result.isLeft()) promise.fail(result.left().getValue());
            else promise.complete(result.right().getValue().isEmpty() ? null : result.right().getValue());
        }));
        return promise.future();
    }

    /** Nombre de dispenses (ponctuelles et récurrentes) qui référencent encore le fichier. */
    public Future<Long> countReferences(String fileId) {
        Promise<Long> promise = Promise.promise();
        String query = "SELECT (SELECT count(*) FROM " + EXEMPTION + " WHERE attachment_id = ?) + " +
                "(SELECT count(*) FROM " + RECURSIVE + " WHERE attachment_id = ?) AS count";
        Sql.getInstance().prepared(query, new JsonArray().add(fileId).add(fileId), SqlResult.validUniqueResultHandler(result -> {
            if (result.isLeft()) promise.fail(result.left().getValue());
            else promise.complete(result.right().getValue().getLong("count"));
        }));
        return promise.future();
    }

    /** Dépôts de plus de {@code delayMs} : { id, age_ms } ; ceux sans date de dépôt ne sont jamais retournés (created_at NULL ne satisfait pas le « < »). */
    public Future<List<JsonObject>> findDepositsOlderThan(long delayMs) {
        Promise<List<JsonObject>> promise = Promise.promise();
        Sql.getInstance().prepared(STALE_DEPOSITS_QUERY, new JsonArray().add(delayMs), SqlResult.validResultHandler(result -> {
            if (result.isLeft()) {
                promise.fail(result.left().getValue());
                return;
            }
            List<JsonObject> deposits = new ArrayList<>();
            for (Object row : result.right().getValue()) deposits.add((JsonObject) row);
            promise.complete(deposits);
        }));
        return promise.future();
    }

    /** Efface la trace d'un fichier retiré du stockage. */
    private void removeDeposit(String fileId) {
        Sql.getInstance().prepared("DELETE FROM " + DEPOSIT + " WHERE id = ?", new JsonArray().add(fileId), result -> { });
    }

    /** À appeler APRÈS la suppression / la modification en base. Retourne les identifiants réellement retirés du stockage. */
    public Future<List<String>> removeUnreferenced(Collection<String> fileIds) {
        return removeUnreferenced(fileIds, this::countReferences, this::removeDeposit);
    }

    /** {@code onRemoved} : appelé pour chaque fichier retiré, afin d'effacer aussi sa trace de dépôt. */
    Future<List<String>> removeUnreferenced(Collection<String> fileIds, Function<String, Future<Long>> referenceCounter, Consumer<String> onRemoved) {
        if (storage == null || fileIds == null || fileIds.isEmpty()) return Future.succeededFuture(new ArrayList<>());
        List<Future<String>> checks = new ArrayList<>();
        for (String fileId : fileIds) {
            if (fileId != null) checks.add(removeIfUnreferenced(fileId, referenceCounter, onRemoved));
        }
        return Future.join(checks).map(done -> {
            List<String> removed = new ArrayList<>();
            for (Future<String> check : checks) {
                if (check.result() != null) removed.add(check.result());
            }
            return removed;
        });
    }

    /** Retire le fichier s'il n'est plus référencé ; null si gardé (encore référencé, ou comptage impossible : on ne supprime jamais dans le doute). */
    private Future<String> removeIfUnreferenced(String fileId, Function<String, Future<Long>> referenceCounter, Consumer<String> onRemoved) {
        return referenceCounter.apply(fileId).compose(count -> {
            if (count == null || count > 0) return Future.<String>succeededFuture(null);
            Promise<String> promise = Promise.promise();
            storage.removeFile(fileId, result -> {
                if (result != null && "ok".equals(result.getString("status"))) {
                    onRemoved.accept(fileId);
                    promise.complete(fileId);
                } else {
                    LOGGER.error("[Presences@ExemptionAttachmentStore::removeIfUnreferenced] Failed to remove file " + fileId);
                    promise.complete(null);
                }
            });
            return promise.future();
        }).recover(error -> {
            LOGGER.error("[Presences@ExemptionAttachmentStore::removeIfUnreferenced] Failed to count references of " + fileId
                    + " : " + error.getMessage());
            return Future.succeededFuture(null);
        });
    }

    /** Identifiants de fichiers présents dans des lignes SQL de dispenses supprimées (colonne attachment_id). */
    public static List<String> attachmentIds(JsonArray rows) {
        List<String> ids = new ArrayList<>();
        if (rows == null) return ids;
        for (Object row : rows) {
            if (row instanceof JsonObject && ((JsonObject) row).getString("attachment_id") != null
                    && !ids.contains(((JsonObject) row).getString("attachment_id"))) {
                ids.add(((JsonObject) row).getString("attachment_id"));
            }
        }
        return ids;
    }
}
