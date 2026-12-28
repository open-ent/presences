package fr.openent.presences.helper;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.*;

/**
 * Agrégation du tableau « Heures manquées / heures de la classe » côté famille : fusionne, par matière, les minutes
 * de cours suivies par la classe et les minutes manquées par l'élève.
 * Ex. : Mathématiques 8 h 00 de classe, 1 h 30 manquées → {class_minutes: 480, missed_minutes: 90}.
 */
public final class MissedHoursHelper {

    public static final String SUBJECT_ID = "subject_id";
    public static final String NAME = "name";
    public static final String CLASS_MINUTES = "class_minutes";
    public static final String MISSED_MINUTES = "missed_minutes";

    private MissedHoursHelper() {
    }

    /**
     * @param classRows  lignes {subject_id, minutes} : durée des appels de la classe par matière
     * @param missedRows lignes {subject_id, minutes} : durée des absences de l'élève par matière
     * @param names      libellé de chaque matière par identifiant (absent : matière inconnue, libellé vide)
     * @return {subjects: [{subject_id, name, class_minutes, missed_minutes}], total: {class_minutes, missed_minutes}},
     * matières triées par libellé (matière inconnue ou sans libellé en dernier)
     */
    public static JsonObject build(JsonArray classRows, JsonArray missedRows, Map<String, String> names) {
        // Clé vide pour un cours sans matière (cours exceptionnel) : LinkedHashMap n'accepte pas null comme étiquette utile
        Map<String, long[]> bySubject = new LinkedHashMap<>();
        accumulate(bySubject, classRows, 0);
        accumulate(bySubject, missedRows, 1);

        List<JsonObject> subjects = new ArrayList<>();
        long totalClass = 0;
        long totalMissed = 0;
        for (Map.Entry<String, long[]> entry : bySubject.entrySet()) {
            long missed = entry.getValue()[1];
            // Une absence ne peut pas dépasser les heures de la classe (ex. appel retiré après coup) : on relève la classe
            long classMinutes = Math.max(entry.getValue()[0], missed);
            if (classMinutes == 0) continue;
            String id = entry.getKey().isEmpty() ? null : entry.getKey();
            String name = id == null ? "" : names.getOrDefault(id, "");
            subjects.add(new JsonObject()
                    .put(SUBJECT_ID, id)
                    .put(NAME, name)
                    .put(CLASS_MINUTES, classMinutes)
                    .put(MISSED_MINUTES, missed));
            totalClass += classMinutes;
            totalMissed += missed;
        }
        subjects.sort(Comparator
                .comparing((JsonObject s) -> s.getString(NAME).isEmpty())
                .thenComparing(s -> s.getString(NAME).toLowerCase(Locale.FRENCH)));
        return new JsonObject()
                .put("subjects", new JsonArray(subjects))
                .put("total", new JsonObject().put(CLASS_MINUTES, totalClass).put(MISSED_MINUTES, totalMissed));
    }

    private static void accumulate(Map<String, long[]> bySubject, JsonArray rows, int index) {
        if (rows == null) return;
        for (Object o : rows) {
            JsonObject row = (JsonObject) o;
            String id = row.getString(SUBJECT_ID, "");
            long minutes = row.getNumber("minutes") == null ? 0 : Math.max(0, row.getNumber("minutes").longValue());
            bySubject.computeIfAbsent(id == null ? "" : id, k -> new long[2])[index] += minutes;
        }
    }
}
