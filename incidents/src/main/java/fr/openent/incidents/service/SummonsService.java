package fr.openent.incidents.service;

import fr.openent.incidents.enums.SummonsState;
import fr.openent.incidents.model.SummonsFilter;
import fr.openent.incidents.model.SummonsRequest;
import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;

import java.util.List;

/**
 * Convocations d'élèves. Une demande invalide échoue avec InvalidSummonsException (400), un élève ou une origine hors du
 * périmètre de l'appelant avec ForbiddenSummonsException (403).
 */
public interface SummonsService {
    /** Crée une convocation par élève, après avoir vérifié que chacun relève de l'établissement et de l'appelant. */
    Future<JsonArray> create(UserInfos user, String structureId, SummonsRequest request);

    /** Page de convocations de l'établissement : { page, page_count, total, all }. */
    Future<JsonObject> list(UserInfos user, String structureId, SummonsFilter filter);

    /** Page de convocations des élèves donnés (issus de la session de l'élève ou du responsable). */
    Future<JsonObject> listForStudents(List<String> studentIds, SummonsFilter filter);

    /** Convocation brute ; null si elle n'existe pas. */
    Future<JsonObject> find(long id);

    /** Modifie date, lieu et motif ; « moved » vaut true si la date ou le lieu a changé. */
    Future<JsonObject> update(long id, SummonsRequest request);

    Future<JsonObject> changeState(long id, SummonsState target);

    /** Accusé de lecture de l'élève (asStudent) ou d'un responsable ; le premier est conservé. */
    Future<JsonObject> read(long id, String userId, boolean asStudent);
}
