package fr.openent.presences.helper;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Purge périodique des documents de dispense ABANDONNÉS : déposés (formulaire fermé, fichier retiré avant l'enregistrement)
 * mais jamais rattachés à une dispense. Le dépôt doit être plus vieux que le délai (24 h par défaut) et aucune dispense
 * (ponctuelle ou récurrente) ne doit le référencer ; si le comptage échoue, le fichier est GARDÉ.
 * Exemple : dépôt de 30 h non référencé -> retiré du stockage et de la table ; dépôt de 2 h -> gardé ;
 * dépôt de 30 h joint à une dispense -> gardé.
 */
public class AbandonedExemptionAttachmentPurger {
    private static final Logger LOGGER = LoggerFactory.getLogger(AbandonedExemptionAttachmentPurger.class);

    public static final String CONFIG_DELAY_HOURS = "attachment-purge-delay-hours";
    public static final String CONFIG_PERIOD_MINUTES = "attachment-purge-period-minutes";
    public static final long DEFAULT_DELAY_HOURS = 24;
    public static final long DEFAULT_PERIOD_MINUTES = 60;
    public static final String AGE_MS = "age_ms";

    private AbandonedExemptionAttachmentPurger() {
    }

    /** Identifiants des dépôts datés (age_ms renseigné) et strictement plus vieux que le délai ; un dépôt sans date est ignoré. */
    public static List<String> selectStale(List<JsonObject> deposits, long maxAgeMs) {
        List<String> ids = new ArrayList<>();
        if (deposits == null) return ids;
        for (JsonObject deposit : deposits) {
            Object age = deposit.getValue(AGE_MS);
            String id = deposit.getString("id");
            if (id == null || !(age instanceof Number)) continue;
            if (((Number) age).longValue() > maxAgeMs) ids.add(id);
        }
        return ids;
    }

    /** Démarre la tâche périodique (config optionnelle : délai en heures et période en minutes). */
    public static void schedule(Vertx vertx, JsonObject config, ExemptionAttachmentStore store) {
        long delayMs = Math.max(1, config.getLong(CONFIG_DELAY_HOURS, DEFAULT_DELAY_HOURS)) * 3_600_000L;
        long periodMs = Math.max(1, config.getLong(CONFIG_PERIOD_MINUTES, DEFAULT_PERIOD_MINUTES)) * 60_000L;
        vertx.setPeriodic(periodMs, timer -> purge(store, delayMs));
    }

    static Future<List<String>> purge(ExemptionAttachmentStore store, long delayMs) {
        return store.findDepositsOlderThan(delayMs)
                .compose(deposits -> store.removeUnreferenced(selectStale(deposits, delayMs)))
                .onSuccess(removed -> {
                    if (!removed.isEmpty()) LOGGER.info("[Presences@AbandonedExemptionAttachmentPurger::purge] Removed " + removed.size() + " abandoned file(s)");
                })
                .onFailure(error -> LOGGER.error("[Presences@AbandonedExemptionAttachmentPurger::purge] Failed: " + error.getMessage()));
    }
}
