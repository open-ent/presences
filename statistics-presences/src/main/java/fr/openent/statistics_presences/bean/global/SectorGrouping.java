package fr.openent.statistics_presences.bean.global;

import fr.openent.presences.core.constants.Field;
import fr.openent.statistics_presences.bean.User;
import fr.openent.statistics_presences.bean.Value;
import fr.openent.statistics_presences.utils.EventType;
import io.vertx.core.json.JsonObject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Regroupement des statistiques de l'indicateur Global par filière d'élève (attribut « sector » du graphe).
 * <p>
 * Une ligne par filière : nombre d'élèves, total par type d'événement et, pour les absences, taux d'absentéisme.
 * Le taux reprend la règle du taux global : (total / nombre de demi-journées) * 100 / nombre d'élèves. La moyenne des
 * taux de filières pondérée par leur nombre d'élèves retrouve donc le taux global de la période.
 * Les élèves sans filière sont regroupés dans une ligne dont la filière vaut null (« Non renseignée » côté écran).
 * </p>
 */
public final class SectorGrouping {
    private static final List<String> RATE_TYPES = Arrays.asList(EventType.NO_REASON.name(),
            EventType.UNREGULARIZED.name(), EventType.REGULARIZED.name(), Field.ABSENCE_TOTAL);

    private SectorGrouping() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * @param users         élèves retrouvés par la recherche, avec leurs statistiques déjà fusionnées
     * @param totalHalfDays nombre de demi-journées ouvertes de la période
     * @return une ligne par filière, triées par nom, la ligne « sans filière » en dernier
     */
    public static List<JsonObject> group(List<User> users, Double totalHalfDays) {
        Map<String, Integer> students = new HashMap<>();
        Map<String, Map<String, Long>> counts = new HashMap<>();
        for (User user : users) {
            String sector = normalize(user.sector());
            students.merge(key(sector), 1, Integer::sum);
            Map<String, Long> sectorCounts = counts.computeIfAbsent(key(sector), k -> new HashMap<>());
            Value value = user.value();
            if (value instanceof GlobalValue) {
                GlobalValue globalValue = (GlobalValue) value;
                for (String type : globalValue.keys()) {
                    Number count = globalValue.value(type).getInteger(Field.COUNT, 0);
                    sectorCounts.merge(type, count.longValue(), Long::sum);
                }
            }
        }

        List<String> keys = new ArrayList<>(students.keySet());
        // Ordre alphabétique sans tenir compte de la casse ; la filière non renseignée (clé vide) passe en dernier.
        keys.sort(Comparator.comparing((String k) -> k.isEmpty()).thenComparing(String.CASE_INSENSITIVE_ORDER));

        List<JsonObject> rows = new ArrayList<>();
        for (String key : keys) {
            int nbStudents = students.get(key);
            JsonObject statistics = new JsonObject();
            counts.get(key).forEach((type, count) -> {
                JsonObject stat = new JsonObject().put(Field.COUNT, count);
                if (RATE_TYPES.contains(type)) stat.put(Field.RATE, rate(count, totalHalfDays, nbStudents));
                statistics.put(type, stat);
            });
            JsonObject row = new JsonObject()
                    .put(Field.STUDENTS, nbStudents)
                    .put("statistics", statistics);
            if (key.isEmpty()) row.putNull("sector");
            else row.put("sector", key);
            rows.add(row);
        }
        return rows;
    }

    /** Taux = (total / demi-journées) * 100 / élèves, arrondi à 2 décimales ; 0 si le calcul n'a pas de sens. */
    static double rate(long count, Double totalHalfDays, int nbStudents) {
        if (totalHalfDays == null || totalHalfDays == 0 || nbStudents == 0) return 0.0;
        double result = ((count / totalHalfDays) * 100) / nbStudents;
        if (Double.isInfinite(result) || Double.isNaN(result)) return 0.0;
        return BigDecimal.valueOf(result).setScale(2, RoundingMode.HALF_DOWN).doubleValue();
    }

    private static String normalize(String sector) {
        return sector == null ? null : sector.trim();
    }

    private static String key(String sector) {
        return sector == null || sector.isEmpty() ? "" : sector;
    }
}
