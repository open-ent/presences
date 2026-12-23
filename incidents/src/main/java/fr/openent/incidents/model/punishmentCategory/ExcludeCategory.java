package fr.openent.incidents.model.punishmentCategory;

import io.vertx.core.json.JsonObject;

import java.util.Arrays;

public class ExcludeCategory extends PunishmentCategory {
    private String start_at;
    private String end_at;
    private String mandatory_presence;
    /** Exclusion avec sursis (null = non renseigné, comme pour les exclusions saisies avant cette fonction). */
    private Boolean suspended;
    /** Durée du sursis en jours, renseignée seulement si suspended = true. Exemple : 3 pour « 3 jours avec sursis ». */
    private Integer suspended_days;

    public ExcludeCategory() {
        fillables.put("start_at", Arrays.asList("CREATE", "UPDATE"));
        fillables.put("end_at", Arrays.asList("CREATE", "UPDATE"));
        fillables.put("mandatory_presence", Arrays.asList("CREATE", "UPDATE"));
        // Liste blanche : sans ces deux lignes, les champs envoyés par l'écran seraient ignorés sans erreur.
        fillables.put("suspended", Arrays.asList("CREATE", "UPDATE"));
        fillables.put("suspended_days", Arrays.asList("CREATE", "UPDATE"));
    }

    @Override
    public void formatDates() {
        if (start_at != null) start_at = start_at.replace("/", "-");
        if (end_at != null) end_at = end_at.replace("/", "-");
    }

    /**
     * Un sursis doit avoir une durée d'au moins 1 jour ; sans sursis, aucune durée n'est attendue.
     * Exemples : (true, 3) valide ; (true, null) ou (true, 0) invalide ; (false, 5) invalide ; (null, null) valide (ancienne saisie).
     */
    public boolean isSuspensionValid() {
        if (Boolean.TRUE.equals(suspended)) {
            return suspended_days != null && suspended_days >= 1;
        }
        return suspended_days == null;
    }

    /** Les champs de sursis non renseignés ne sont pas écrits : une exclusion sans sursis garde exactement ses champs d'avant. */
    @Override
    public JsonObject toJsonObject() {
        JsonObject result = super.toJsonObject();
        if (suspended == null) result.remove("suspended");
        if (suspended_days == null) result.remove("suspended_days");
        return result;
    }

    public Boolean getSuspended() {
        return suspended;
    }

    public Integer getSuspendedDays() {
        return suspended_days;
    }

    @Override
    public String getLabel() {
        return PunishmentCategory.EXCLUDE;
    }

    public String getStartAt() {
        return start_at;
    }

    public String getEndAt() {
        return end_at;
    }
}
