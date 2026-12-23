package fr.openent.incidents.model.punishmentCategory;

import io.vertx.core.json.JsonObject;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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

    /**
     * Durée de l'exclusion en jours CALENDAIRES, début et fin inclus (mêmes dates que celles affichées à l'écran).
     * Exemples : 2026-11-02 → 2026-11-06 = 5 ; 2026-11-02 → 2026-11-02 = 1 ; dates absentes ou illisibles ou fin avant début = 0.
     */
    public int periodDays() {
        try {
            LocalDate start = LocalDate.parse(start_at.substring(0, 10));
            LocalDate end = LocalDate.parse(end_at.substring(0, 10));
            long days = ChronoUnit.DAYS.between(start, end) + 1;
            return days < 1 ? 0 : (int) days;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /**
     * Exclusion définitive ? Aucun indicateur n'existe en base (identifiant de type différent par établissement, libellé
     * modifiable) : on reconnaît « définitive » dans le libellé du type, sans tenir compte des accents ni de la casse.
     * Exemples : « Exclusion définitive » → vrai ; « EXCLUSION DEFINITIVE » → vrai ; « Exclusion temporaire » → faux.
     */
    public static boolean isDefinitiveTypeLabel(String typeLabel) {
        if (typeLabel == null) return false;
        String plain = Normalizer.normalize(typeLabel, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
        return plain.contains("definitive");
    }

    /**
     * Message (en français, affichable) si le sursis est refusé, null s'il est accepté.
     * Règles : durée ≥ 1 jour ; jamais de sursis sur une exclusion définitive ; durée ≤ durée de l'exclusion.
     * Exemples : exclusion de 5 jours → sursis de 1 à 5 accepté, 8 refusé ; exclusion d'un seul jour → seul 1 accepté.
     */
    public String suspensionError(String typeLabel) {
        if (!isSuspensionValid()) return "Le sursis doit durer au moins 1 jour (et être absent si l'exclusion est sans sursis).";
        if (!Boolean.TRUE.equals(suspended)) return null;
        if (isDefinitiveTypeLabel(typeLabel)) return "Une exclusion définitive ne peut pas être assortie d'un sursis.";
        int period = periodDays();
        if (suspended_days > period) {
            return "Le sursis (" + suspended_days + " jour" + (suspended_days > 1 ? "s" : "") + ") ne peut pas dépasser la durée de l'exclusion ("
                    + period + " jour" + (period > 1 ? "s" : "") + ").";
        }
        return null;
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
