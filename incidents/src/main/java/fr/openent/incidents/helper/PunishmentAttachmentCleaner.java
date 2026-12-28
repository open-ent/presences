package fr.openent.incidents.helper;

import io.vertx.core.Future;
import io.vertx.core.Promise;
import org.entcore.common.storage.Storage;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Retire du stockage les fichiers joints qui ne sont plus référencés par aucune punition.
 * Un même fichier peut être partagé par plusieurs punitions (une par élève d'une punition collective) : il n'est retiré
 * qu'avec la dernière. Exemple : fichier partagé par 3 élèves ; on supprime la punition du 1er -> il reste 2 références,
 * fichier gardé ; on supprime les deux autres -> 0 référence, fichier retiré.
 */
public class PunishmentAttachmentCleaner {
    private static final Logger LOGGER = LoggerFactory.getLogger(PunishmentAttachmentCleaner.class);

    private final Storage storage;
    /** Nombre de punitions qui référencent encore le fichier dont l'identifiant est donné. */
    private final Function<String, Future<Long>> referenceCounter;

    /** Appelé pour chaque fichier retiré, afin d'effacer aussi sa trace de dépôt. */
    private final Consumer<String> onRemoved;

    public PunishmentAttachmentCleaner(Storage storage, Function<String, Future<Long>> referenceCounter) {
        this(storage, referenceCounter, id -> { });
    }

    public PunishmentAttachmentCleaner(Storage storage, Function<String, Future<Long>> referenceCounter, Consumer<String> onRemoved) {
        this.storage = storage;
        this.referenceCounter = referenceCounter;
        this.onRemoved = onRemoved;
    }

    /** À appeler APRÈS la suppression / la modification en base. Retourne les identifiants réellement retirés du stockage. */
    public Future<List<String>> removeUnreferenced(Collection<String> fileIds) {
        if (storage == null || fileIds == null || fileIds.isEmpty()) return Future.succeededFuture(new ArrayList<>());
        List<Future<String>> checks = new ArrayList<>();
        for (String fileId : fileIds) {
            checks.add(removeIfUnreferenced(fileId));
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
    private Future<String> removeIfUnreferenced(String fileId) {
        return referenceCounter.apply(fileId).compose(count -> {
            if (count != null && count > 0) return Future.<String>succeededFuture(null);
            Promise<String> promise = Promise.promise();
            storage.removeFile(fileId, result -> {
                if (result != null && "ok".equals(result.getString("status"))) {
                    onRemoved.accept(fileId);
                    promise.complete(fileId);
                } else {
                    LOGGER.error("[Incidents@PunishmentAttachmentCleaner::removeIfUnreferenced] Failed to remove file " + fileId);
                    promise.complete(null);
                }
            });
            return promise.future();
        }).recover(error -> {
            LOGGER.error("[Incidents@PunishmentAttachmentCleaner::removeIfUnreferenced] Failed to count references of " + fileId
                    + " : " + error.getMessage());
            return Future.succeededFuture(null);
        });
    }
}
