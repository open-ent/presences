package fr.openent.presences.helper;

import fr.openent.presences.core.constants.Field;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/**
 * Motifs d'absence confidentiels : l'absence reste connue du personnel mais ne doit apparaître ni côté élève ni côté
 * parent, ni dans le bulletin et les récapitulatifs (ex. absence « Rendez-vous infirmière »).
 */
public final class ConfidentialReasonHelper {

    /**
     * Condition SQL à ajouter à une requête qui joint la table des motifs sous l'alias {@code reason}.
     * Une absence sans motif (jointure vide, colonne nulle) est conservée.
     * Ex. : une absence au motif « Rendez-vous infirmière » (confidential = true) est écartée.
     */
    public static final String EXCLUDE_CONFIDENTIAL_SQL = " AND reason.confidential IS NOT TRUE ";

    private ConfidentialReasonHelper() {
    }

    /** Vrai si le motif (ligne de la table des motifs) est marqué confidentiel. */
    public static boolean isConfidential(JsonObject reason) {
        return reason != null && Boolean.TRUE.equals(reason.getBoolean(Field.CONFIDENTIAL));
    }

    /** Copie de la liste de motifs sans les motifs confidentiels. */
    public static JsonArray withoutConfidential(JsonArray reasons) {
        JsonArray kept = new JsonArray();
        if (reasons == null) return kept;
        for (Object o : reasons) {
            JsonObject reason = (JsonObject) o;
            if (!isConfidential(reason)) kept.add(reason);
        }
        return kept;
    }
}
