package fr.openent.incidents.helper;

import fr.openent.incidents.enums.WorkflowActions;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.common.neo4j.Neo4j;
import org.entcore.common.neo4j.Neo4jResult;
import org.entcore.common.notification.TimelineHelper;
import org.entcore.common.user.UserInfos;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Avertit l'élève et ses responsables dans le fil de nouveautés de l'ENT. Aucun courriel : l'envoi par courriel est
 * désactivé sur chaque notification. Le motif n'y figure pas, il se lit dans la vue famille.
 * Un responsable sans le droit d'ouvrir cette vue n'est pas averti : le lien lui serait refusé.
 */
public class SummonsNotifier {
    public static final String CREATED = "incidents.summons-creation";
    public static final String UPDATED = "incidents.summons-update";
    public static final String CANCELLED = "incidents.summons-cancellation";
    /** Page ouverte à la famille sans le droit d'accès au module Incidents. */
    public static final String FAMILY_URI = "/incidents/summons/view#/mes-convocations";

    /** Même règle que {@link SummonsAccessHelper#canOpenFamilyView} : responsable dont un groupe donne le droit de suivi des enfants. */
    static final String RELATIVES_QUERY = "MATCH (u:User)-[:RELATED]->(r:User)-[:IN]->(:Group)-[:AUTHORIZED]->(:Role)-[:AUTHORIZE]->(a:Action) " +
            "WHERE u.id IN $students AND a.displayName = $right RETURN DISTINCT u.id as student_id, r.id as relative_id";

    private static final Logger LOGGER = LoggerFactory.getLogger(SummonsNotifier.class);

    private final TimelineHelper timeline;

    public SummonsNotifier(TimelineHelper timeline) {
        this.timeline = timeline;
    }

    /**
     * Une notification par convocation. Un échec est journalisé sans annuler l'enregistrement déjà fait : si les responsables ne peuvent
     * pas être lus, l'élève est averti seul.
     *
     * @return noms des élèves dont aucun responsable n'est averti, à signaler au personnel. Exemple : [« Robin Mattéo »]
     */
    public Future<JsonArray> notify(String notification, UserInfos sender, JsonArray summonsList) {
        Set<String> students = new LinkedHashSet<>();
        for (int i = 0; i < summonsList.size(); i++) students.add(summonsList.getJsonObject(i).getString("student_id"));
        return relatives(new ArrayList<>(students)).recover(error -> {
            LOGGER.error("[Incidents@SummonsNotifier::notify] " + error.getMessage());
            return Future.succeededFuture(new JsonArray());
        }).map(relatives -> {
            for (int i = 0; i < summonsList.size(); i++) {
                JsonObject summons = summonsList.getJsonObject(i);
                timeline.notifyTimeline(null, notification, sender, recipients(summons.getString("student_id"), relatives),
                        String.valueOf(summons.getValue("id")), params(summons));
            }
            return withoutGuardian(summonsList, relatives);
        });
    }

    /** Noms, sans doublon, des élèves qui sont les seuls destinataires de leur convocation. */
    static JsonArray withoutGuardian(JsonArray summonsList, JsonArray relatives) {
        Set<String> names = new LinkedHashSet<>();
        for (int i = 0; i < summonsList.size(); i++) {
            JsonObject summons = summonsList.getJsonObject(i);
            if (recipients(summons.getString("student_id"), relatives).size() == 1) names.add(summons.getString("student_name", ""));
        }
        return new JsonArray(new ArrayList<>(names));
    }

    /** L'élève puis ses responsables qui peuvent ouvrir la convocation, sans doublon. relatives : [{ student_id, relative_id }]. */
    static List<String> recipients(String studentId, JsonArray relatives) {
        Set<String> ids = new LinkedHashSet<>();
        ids.add(studentId);
        for (int i = 0; i < relatives.size(); i++) {
            JsonObject link = relatives.getJsonObject(i);
            if (studentId.equals(link.getString("student_id")) && link.getString("relative_id") != null) ids.add(link.getString("relative_id"));
        }
        return new ArrayList<>(ids);
    }

    /** Exemple : date « 2027-01-12T14:30:00 » → day « 12/01/2027 », time « 14:30 ». */
    static JsonObject params(JsonObject summons) {
        String date = summons.getString("date");
        return new JsonObject()
                .put("resourceUri", FAMILY_URI)
                .put("studentName", summons.getString("student_name", ""))
                .put("day", date.substring(8, 10) + "/" + date.substring(5, 7) + "/" + date.substring(0, 4))
                .put("time", date.substring(11, 16))
                .put("place", summons.getString("place"))
                .put("disableMailNotification", true)
                // Sans cela, le fil ignore une modification faite juste après la création par la même personne.
                .put("disableAntiFlood", true);
    }

    static JsonObject relativesParams(List<String> studentIds) {
        return new JsonObject().put("students", new JsonArray(studentIds)).put("right", WorkflowActions.STUDENT_EVENTS_VIEW.toString());
    }

    private static Future<JsonArray> relatives(List<String> studentIds) {
        Promise<JsonArray> promise = Promise.promise();
        Neo4j.getInstance().execute(RELATIVES_QUERY, relativesParams(studentIds), Neo4jResult.validResultHandler(result -> {
            if (result.isLeft()) promise.fail(result.left().getValue());
            else promise.complete(result.right().getValue());
        }));
        return promise.future();
    }
}
