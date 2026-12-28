package fr.openent.incidents.helper;

import fr.openent.incidents.service.impl.DefaultPunishmentService;
import fr.openent.presences.core.constants.Field;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.common.storage.Storage;

import java.util.ArrayList;
import java.util.List;

/**
 * Purge périodique des fichiers joints ABANDONNÉS : déposés (formulaire fermé, fichier retiré avant l'enregistrement)
 * mais jamais rattachés à une punition. Le dépôt doit être plus vieux que le délai (24 h par défaut) et aucune punition
 * ne doit le référencer ; si le comptage échoue, le fichier est GARDÉ. Exemple : dépôt de 30 h non référencé -> retiré
 * du stockage et de la collection ; dépôt de 2 h -> gardé ; dépôt de 30 h joint à une punition -> gardé.
 */
public class AbandonedAttachmentPurger {
    private static final Logger LOGGER = LoggerFactory.getLogger(AbandonedAttachmentPurger.class);

    public static final String CONFIG_DELAY_HOURS = "attachment-purge-delay-hours";
    public static final String CONFIG_PERIOD_MINUTES = "attachment-purge-period-minutes";
    public static final long DEFAULT_DELAY_HOURS = 24;
    public static final long DEFAULT_PERIOD_MINUTES = 60;

    private AbandonedAttachmentPurger() {
    }

    /** Identifiants des dépôts datés et plus vieux que le délai ; un dépôt sans date (ancien format) n'est jamais sélectionné. */
    public static List<String> selectStale(List<JsonObject> deposits, long nowMs, long maxAgeMs) {
        List<String> ids = new ArrayList<>();
        if (deposits == null) return ids;
        for (JsonObject deposit : deposits) {
            Object date = deposit.getValue(PunishmentAttachmentDeposits.DEPOSITED_AT);
            String id = deposit.getString(Field._ID);
            if (id == null || !(date instanceof Number)) continue;
            if (nowMs - ((Number) date).longValue() > maxAgeMs) ids.add(id);
        }
        return ids;
    }

    /** Démarre la tâche périodique (config : délai et période, valeurs par défaut 24 h / 60 min). */
    public static void schedule(Vertx vertx, JsonObject config, Storage storage, EventBus eb) {
        long delayMs = Math.max(1, config.getLong(CONFIG_DELAY_HOURS, DEFAULT_DELAY_HOURS)) * 3_600_000L;
        long periodMs = Math.max(1, config.getLong(CONFIG_PERIOD_MINUTES, DEFAULT_PERIOD_MINUTES)) * 60_000L;
        PunishmentHelper helper = new PunishmentHelper(eb);
        PunishmentAttachmentCleaner cleaner = new PunishmentAttachmentCleaner(storage,
                id -> DefaultPunishmentService.countAttachmentReferences(helper, id), PunishmentAttachmentDeposits::remove);
        vertx.setPeriodic(periodMs, timer -> purge(cleaner, delayMs));
    }

    static Future<List<String>> purge(PunishmentAttachmentCleaner cleaner, long delayMs) {
        long now = System.currentTimeMillis();
        return PunishmentAttachmentDeposits.findDepositedBefore(now - delayMs)
                .compose(deposits -> cleaner.removeUnreferenced(selectStale(deposits, now, delayMs)))
                .onSuccess(removed -> {
                    if (!removed.isEmpty()) LOGGER.info("[Incidents@AbandonedAttachmentPurger::purge] Removed " + removed.size() + " abandoned file(s)");
                })
                .onFailure(error -> LOGGER.error("[Incidents@AbandonedAttachmentPurger::purge] Failed: " + error.getMessage()));
    }
}
