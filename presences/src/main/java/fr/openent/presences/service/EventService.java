package fr.openent.presences.service;

import fr.openent.presences.common.helper.ConfidentialLabelPolicy;
import fr.wseduc.webutils.Either;
import io.vertx.core.AsyncResult;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;

import java.util.List;

public interface EventService {

    /**
     * Get events
     *
     * @param structureId   structure identifier
     * @param startDate     startDate start date
     * @param endDate       endDate end date
     * @param eventType     event type
     * @param listReasonIds reasonId reason_id
     * @param noReason      noReason filter
     * @param userId        userId userId neo4j
     * @param regularized   regularized filter
     * @param followed      followed filter
     * @param page          page
     * @param handler       function handler returning data
     */

    void getEvents(String structureId, String startDate, String endDate,
                   List<String> eventType, List<String> listReasonIds, Boolean noReason, Boolean noReasonLateness, List<String> userId, JsonArray userIdFromClasses,
                   Boolean regularized, Boolean followed, Integer page, Handler<Either<String, JsonArray>> handler);

    Future<JsonObject> getEventsCount(String structureId, String startDate, String endDate,
                        List<String> eventType, List<String> listReasonIds, Boolean noReason, Boolean noReasonLateness, List<String> userId, JsonArray userIdFromClasses,
                        Boolean regularized, Boolean followed);

    void get(String structureId, String startDate, String endDate, String startTime, String endTime,
             List<String> eventType, List<String> listReasonIds, Boolean noAbsenceReason, Boolean noLatenessReason, List<String> userId, List<String> restrictedClasses,
             Boolean regularized, Boolean followed, Integer page, Handler<AsyncResult<JsonArray>> handler);

    /** Variante avec règle d'affichage du libellé des motifs confidentiels ; la version sans règle les masque. */
    void get(String structureId, String startDate, String endDate, String startTime, String endTime,
             List<String> eventType, List<String> listReasonIds, Boolean noAbsenceReason, Boolean noLatenessReason, List<String> userId, List<String> restrictedClasses,
             Boolean regularized, Boolean followed, Integer page, ConfidentialLabelPolicy policy, Handler<AsyncResult<JsonArray>> handler);

    Future<JsonArray> getEventsBetweenDates(String startDate, String endDate, List<String> users, List<Integer> eventType,
                                            String structureId);

    void getDayMainEvents(String structureId, String startDate, String endDate, String startTime, String endTime,
                          List<String> studentIds, List<String> typeIds, List<String> reasonIds, Boolean noAbsenceReason, Boolean noLateness,
                          Boolean regularized, Boolean followed, Integer page, Handler<AsyncResult<JsonArray>> handler);

    /**
     * Get events. Non paginated version. Used to display summary page
     *
     * @param startDate Start date
     * @param endDate   End date
     * @param eventType Event type list
     * @param users     User list
     * @param handler   Function handler returning data
     */
    void get(String startDate, String endDate, List<Number> eventType, List<String> users, Handler<Either<String, JsonArray>> handler);

    /** Variante avec règle d'affichage du libellé des motifs confidentiels ; la version sans règle les masque. */
    void get(String startDate, String endDate, List<Number> eventType, List<String> users, ConfidentialLabelPolicy policy,
             Handler<Either<String, JsonArray>> handler);

    /**
     * Get events page number
     *
     * @param structureId      structure identifier
     * @param startDate        startDate start date
     * @param endDate          endDate end date
     * @param eventType        event type
     * @param listReasonIds    reasonId reason_id
     * @param noAbsenceReason  noAbsenceReason filter
     * @param noLatenessReason noLatenessReason filter
     * @param userId           userId userId neo4j
     * @param regularized      filter regularized absence
     * @param followed         filter followed absence
     * @param handler          function handler returning data
     */
    void getPageNumber(String structureId, String startDate, String endDate, String startTime, String endTime,
                       List<String> eventType, List<String> listReasonIds, Boolean noAbsenceReason, Boolean noLatenessReason, List<String> userId,
                       Boolean regularized, Boolean followed, Handler<Either<String, JsonObject>> handler);


    /**
     * Get absence and absence events counts summary.
     *
     * @param structureId     structure identifier
     * @param startAt         start date
     * @param endAt           end date
     * @param requiredMarkers required makers
     * @return future with results
     */
    Future<JsonObject> getAbsencesCountSummary(String structureId, String startAt, String endAt, List<String> requiredMarkers);

    Future<JsonObject> getAbsencesCountSummary(String structureId, String startAt, String endAt);


    /**
     * Create event
     *
     * @param event   event
     * @param user    user that create event
     * @param handler function handler returning data
     */
    void create(JsonObject event, UserInfos user, Handler<Either<String, JsonObject>> handler);

    /**
     * Update given event
     *
     * @param id      event identifier
     * @param event   event
     * @param handler Function handler returning data
     */
    void update(Integer id, JsonObject event, Handler<Either<String, JsonObject>> handler);

    Future<JsonObject> update(Integer id, JsonObject event);

    void updateEvent(Integer id, JsonObject event, Handler<Either<String, JsonObject>> handler);

    /**
     * Update reason for each event
     *
     * @param eventBody Event body that can contain list of id's events and its reason_id retrieved
     * @param handler   Function handler returning data
     */
    void changeReasonEvents(JsonObject eventBody, UserInfos user, Handler<Either<String, JsonObject>> handler);

    Future<JsonObject> changeReasonEvents(List<Long> eventsIds, Integer reasonId);

    /**
     * Update regularized for each event
     *
     * @param event   Event body that can contain list of id's events and its reason_id retrieved
     * @param handler Function handler returning data
     */
    void changeRegularizedEvents(JsonObject event, UserInfos user, Handler<Either<String, JsonObject>> handler);


    /**
     * Delete given identifier
     *
     * @param id      event identifier
     * @param handler function handler returning data
     */
    void delete(Integer id, Handler<Either<String, JsonObject>> handler);

    /**
     * List events as strict values based parameters
     *
     * @param structureId Structure identifier
     * @param startDate   Event start date
     * @param endDate     event end date
     * @param eventType   Event type
     * @param userId      User identifiers
     * @param handler     Function handler return data
     */
    void list(String structureId, String startDate, String endDate, List<Integer> eventType, List<String> userId, Handler<Either<String, JsonArray>> handler);

    /**
     * Get count event type group by user
     *
     * @param eventType      Event type
     * @param students       Student list. Contains every students identifiers
     * @param structure      Structure identifier
     * @param justified      Justified events or not ? Can be null if justified event needs to be excluded (DEPRECATED, MUST USE REGULARIZED)
     * @param startAt        Start count at. Minimal number that student is retrieved
     * @param massmailed     Massmailed ? Use by massmailing module. When null, column is excluded
     * @param startDate      Range start date
     * @param endDate        Range end date
     * @param reasonsId      Reasons identifiers. Can be sorted by reasons identifiers
     * @param noReasons      Should retrieve no reasons event
     * @param recoveryMethod recovery method to fetch data used
     * @param regularized    filter regularized (replace justified)
     * @param handler        Function handler returning data
     */
    void getCountEventByStudent(Integer eventType, List<String> students, String structure, Boolean justified,
                                Integer startAt, List<Integer> reasonsId, Boolean massmailed, String startDate,
                                String endDate, boolean noReasons, String recoveryMethod, Boolean regularized,
                                Handler<Either<String, JsonArray>> handler);

    /**
     * Retrieve events by student
     *
     * @param eventType          Event Type list
     * @param students           Student list. Contains every students identifiers
     * @param structure          Structure identifier
     * @param massmailed         Massmailed ? Use by massmailing module. When null, column is excluded
     * @param startDate          Range start date
     * @param endDate            Range end date
     * @param reasonsId          Reasons identifiers. Can be sorted by reasons identifiers
     * @param noReasons          Should retrieve no reasons event
     * @param recoveryMethodUsed method used to recover events, can be null if method in settings is wanted.
     * @param limit              corresponding to the limit of data rows wanted (optional)   method used to recover events, can be null if method in settings is wanted.
     * @param offset             corresponding to the offset data rows wanted (optional).
     * @param handler            Function handler returning data
     */
    void getEventsByStudent(Integer eventType, List<String> students, String structure, List<Integer> reasonsId, Boolean massmailed,
                            String startDate, String endDate, boolean noReasons, String recoveryMethodUsed, String limit, String offset,
                            Boolean regularized, Handler<Either<String, JsonArray>> handler);

    Future<JsonArray> getEventsByStudent(Boolean canSeeAllStudent, Integer eventType, List<String> students, String structure,
                                         List<Integer> reasonsId, Boolean massmailed, Boolean compliance, String startDate, String endDate,
                                         boolean noReasons, boolean noReasonsLateness, String recoveryMethodUsed, String limit, String offset,
                                         Boolean regularized, Boolean followed);

    void getEventsByStudent(Boolean canSeeAllStudent, Integer eventType, List<String> students, String structure,
                            List<Integer> reasonsId, Boolean massmailed, Boolean compliance, String startDate, String endDate,
                            boolean noReasons, Boolean noReasonsLateness, String recoveryMethodUsed, String limit, String offset,
                            Boolean regularized, Boolean followed, Handler<Either<String, JsonArray>> handler);

    /**
     * Variante du personnel : {@code includeConfidential = true} conserve les absences à motif confidentiel, qui sont
     * sinon toujours écartées (famille, bulletin, publipostage). Ex. : l'export du personnel les garde.
     */
    void getEventsByStudent(Boolean canSeeAllStudent, Integer eventType, List<String> students, String structure,
                            List<Integer> reasonsId, Boolean massmailed, Boolean compliance, String startDate, String endDate,
                            boolean noReasons, Boolean noReasonsLateness, String recoveryMethodUsed, String limit, String offset,
                            Boolean regularized, Boolean followed, boolean includeConfidential,
                            Handler<Either<String, JsonArray>> handler);

    /** Variante du personnel sous forme de Future, voir la variante avec gestionnaire. */
    Future<JsonArray> getEventsByStudent(Boolean canSeeAllStudent, Integer eventType, List<String> students, String structure,
                                         List<Integer> reasonsId, Boolean massmailed, Boolean compliance, String startDate, String endDate,
                                         boolean noReasons, boolean noReasonsLateness, String recoveryMethodUsed, String limit, String offset,
                                         Boolean regularized, Boolean followed, boolean includeConfidential);

    void getEventsByStudent(Integer eventType, List<String> students, String structure, List<Integer> reasonsId,
                            Boolean massmailed, String startDate, String endDate, boolean noReasons, String recoveryMethodUsed,
                            Boolean regularized, Handler<Either<String, JsonArray>> handler);

    /**
     * Retrieve events by student
     *
     * @param eventType          Event Type list
     * @param students           Student list. Contains every students identifiers
     * @param structure          Structure identifier
     * @param massmailed         Massmailed ? Use by massmailing module. When null, column is excluded
     * @param compliance         compliance ? Using this filter will remove absence whose compliance is TRUE if included
     * @param startDate          Range start date
     * @param endDate            Range end date
     * @param reasonsId          Reasons identifiers. Can be sorted by reasons identifiers
     * @param noReasons          Should retrieve no reasons event
     * @param recoveryMethodUsed method used to recover events, can be null if method in settings is wanted.
     * @param handler            Function handler returning data
     */
    void getEventsByStudent(Integer eventType, List<String> students, String structure, List<Integer> reasonsId,
                            Boolean massmailed, Boolean compliance, String startDate, String endDate, boolean noReasons,
                            String recoveryMethodUsed, Boolean regularized, Handler<Either<String, JsonArray>> handler);

    /**
     * get event action
     *
     * @param eventId event identifier
     * @param handler Function handler returning data
     */
    void getActions(String eventId, java.util.List<String> structureIds, Handler<Either<String, JsonArray>> handler);

    /**
     * create event action
     *
     * @param actionBody actionBody fetched
     * @param handler    Function handler returning data
     */
    void createAction(JsonObject actionBody, Handler<Either<String, JsonObject>> handler);

    /**
     * Vrai si tous les évènements EXISTANTS parmi eventIds sont rattachés (event.register_id → register.structure_id) à l'un
     * des établissements indiqués ; un identifiant inexistant ne compte pas. structureIds null = aucune limite (super-administrateur).
     * Exemple : évènement 7 du registre de l'établissement F, structureIds = [A] → faux.
     *
     * @param eventIds     identifiants d'évènements visés par une écriture
     * @param structureIds établissements de l'usager
     */
    Future<Boolean> evenementsDansEtablissements(java.util.List<Long> eventIds, java.util.List<String> structureIds);

    /**
     * Vrai si tous les évènements EXISTANTS parmi eventIds sont ceux de cet élève, dans le registre de cet établissement
     * (le changement de motif crée ou modifie des absences pour l'élève et l'établissement du corps de la requête).
     * Exemple : évènement 7 de l'élève E1 dans l'établissement A, studentId = E2 ou structureId = F → faux.
     */
    Future<Boolean> evenementsDeLEleveDansEtablissement(java.util.List<Long> eventIds, String studentId, String structureId);

    /**
     * Élèves et établissements (registre) DISTINCTS des évènements EXISTANTS parmi eventIds, lus en base : {students:[..], structures:[..]}.
     * Sert quand le corps ne donne ni élève ni établissement. Exemple : évènements 7 et 8 de l'élève E1 dans le registre de A →
     * {students:["E1"], structures:["A"]} ; évènements de E1 et E2 → students à deux valeurs.
     */
    Future<JsonObject> elevesEtEtablissementsDesEvenements(java.util.List<Long> eventIds);

    /**
     * Vrai si le motif est utilisable pour TOUS les évènements EXISTANTS parmi eventIds : motif de l'établissement du registre de
     * l'évènement, ou motif global (structure_id = '-1'). Exemple : motif 3 de l'établissement F, évènement 7 du registre de A → faux.
     */
    Future<Boolean> motifDesEtablissementsDesEvenements(Long reasonId, java.util.List<Long> eventIds);

    /**
     * Vrai si le type d'action existe et si TOUS les évènements eventIds existent et sont dans l'établissement de ce type d'action.
     * Exemple : type d'action 3 de l'établissement F, évènement 7 du registre de A → faux ; évènement inexistant → faux.
     */
    Future<Boolean> actionDansEtablissementDesEvenements(Long actionId, java.util.List<Long> eventIds);

    /**
     * Retrieve student absence rate for given period
     *
     * @param student   student identifier
     * @param structure structure identifier
     * @param start     start date
     * @param end       end date
     * @param handler   function handler returning data
     */
    void getAbsenceRate(String student, String structure, String start, String end, Handler<Either<String, JsonObject>> handler);

    Future<Void> sendEventNotification (JsonObject event, UserInfos user, HttpServerRequest request);

    Future<JsonObject> getEvent (Integer eventId);

    Future<JsonObject> updateEventRegularization();
}
