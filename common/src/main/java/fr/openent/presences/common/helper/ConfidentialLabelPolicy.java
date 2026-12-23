package fr.openent.presences.common.helper;

import fr.wseduc.webutils.I18n;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/**
 * Règle d'affichage du libellé d'un motif d'absence confidentiel.
 * <p>Le personnel voit toute absence, mais le libellé d'un motif confidentiel n'est montré qu'à celui qui porte le droit
 * de gestion des motifs (vie scolaire, direction). Les autres voient « Motif confidentiel ». Ex. : un enseignant lit
 * « Motif confidentiel » à la place de « Rendez-vous chez l'infirmière scolaire ».</p>
 * <p>Sûr par défaut : {@link #hidden()} est la règle des appels internes et des exports sans utilisateur.</p>
 */
public final class ConfidentialLabelPolicy {
    /** Clé de traduction du libellé de remplacement (fr : « Motif confidentiel », en : « Confidential reason »). */
    public static final String MASKED_LABEL_KEY = "presences.reason.confidential.masked";
    private static final String FALLBACK_LABEL = "Motif confidentiel";

    private static final ConfidentialLabelPolicy VISIBLE = new ConfidentialLabelPolicy(true, null);
    private static final ConfidentialLabelPolicy HIDDEN = new ConfidentialLabelPolicy(false, MASKED_LABEL_KEY);

    private final boolean canSeeConfidentialLabel;
    private final String maskedLabel;

    private ConfidentialLabelPolicy(boolean canSeeConfidentialLabel, String maskedLabel) {
        this.canSeeConfidentialLabel = canSeeConfidentialLabel;
        this.maskedLabel = maskedLabel;
    }

    /** Le libellé réel est montré (droit de gestion des motifs). */
    public static ConfidentialLabelPolicy visible() {
        return VISIBLE;
    }

    /** Le libellé est remplacé par la clé de traduction (exports qui traduisent eux-mêmes, appels internes). */
    public static ConfidentialLabelPolicy hidden() {
        return HIDDEN;
    }

    /** Le libellé est remplacé par ce texte déjà traduit. */
    public static ConfidentialLabelPolicy hidden(String maskedText) {
        return new ConfidentialLabelPolicy(false, maskedText == null ? FALLBACK_LABEL : maskedText);
    }

    /**
     * Règle d'un appelant dont le droit est connu, avec le texte traduit dans sa langue.
     * Ex. : {@code of(false, "ent.exemple.fr", "fr")} remplace par « Motif confidentiel ».
     */
    public static ConfidentialLabelPolicy of(boolean canSeeConfidentialLabel, String domain, String locale) {
        if (canSeeConfidentialLabel) return VISIBLE;
        String text = null;
        try {
            text = I18n.getInstance().translate(MASKED_LABEL_KEY, domain, locale);
        } catch (RuntimeException ignored) {
            // traduction indisponible (démarrage, test) : texte français par défaut
        }
        return hidden(text == null || MASKED_LABEL_KEY.equals(text) ? FALLBACK_LABEL : text);
    }

    public boolean canSeeConfidentialLabel() {
        return canSeeConfidentialLabel;
    }

    /** Libellé à montrer pour un motif dont on connaît le libellé et le caractère confidentiel. */
    public String label(String label, Boolean confidential) {
        return !canSeeConfidentialLabel && Boolean.TRUE.equals(confidential) ? maskedLabel : label;
    }

    /** Remplace, dans une ligne de motif (champs {@code label} et {@code confidential}), le libellé si besoin. */
    public JsonObject apply(JsonObject reason) {
        if (reason != null && reason.containsKey("label")) {
            reason.put("label", label(reason.getString("label"), reason.getBoolean("confidential")));
        }
        return reason;
    }

    /** Applique la règle à chaque motif d'une liste. */
    public JsonArray applyAll(JsonArray reasons) {
        if (reasons != null) {
            for (Object o : reasons) {
                if (o instanceof JsonObject) apply((JsonObject) o);
            }
        }
        return reasons;
    }

    /** Applique la règle au motif imbriqué dans {@code parent[field]} (objet motif). */
    public JsonObject applyToField(JsonObject parent, String field) {
        if (parent != null && parent.getValue(field) instanceof JsonObject) {
            apply(parent.getJsonObject(field));
        }
        return parent;
    }
}
