package fr.openent.presences.service;

import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

/** Heures manquées par un élève, rapportées aux heures suivies par sa classe (vue famille). */
public interface MissedHoursService {

    /**
     * Par matière, sur une période : minutes de cours de la classe (appels commencés ou terminés des groupes de
     * l'élève) et minutes d'absence de l'élève. Les absences à motif confidentiel n'y figurent pas.
     *
     * @param structureId établissement
     * @param studentId   élève
     * @param start       début de période (AAAA-MM-JJ)
     * @param end         fin de période incluse (AAAA-MM-JJ)
     * @return {subjects: [{subject_id, name, class_minutes, missed_minutes}], total: {class_minutes, missed_minutes}}
     */
    Future<JsonObject> get(String structureId, String studentId, String start, String end);
}
