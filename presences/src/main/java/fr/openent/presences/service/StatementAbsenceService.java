package fr.openent.presences.service;

import io.vertx.core.AsyncResult;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.MultiMap;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;

import java.util.*;

public interface StatementAbsenceService {

    /**
     * get absence statements
     *
     * @param user              current user logged
     * @param body              data to filter
     * @param studentIds        list of student ids
     * @param handler           Function handler returning data
     */
    void get(UserInfos user, MultiMap body, List<String> studentIds, Handler<AsyncResult<JsonObject>> handler);

    /**
     * create absence statement
     *
     * @param body               data to store
     * @param handler            Function handler returning data
     */
    void create(JsonObject body, HttpServerRequest request, Handler<AsyncResult<JsonObject>> handler);

    /**
     * validate absence statement
     *
     * @param user               current user logged
     * @param body               data to update
     * @param handler            Function handler returning data
     */
    void validate(UserInfos user, JsonObject body, Handler<AsyncResult<JsonObject>> handler);


    /**
     * validate absence statement
     *
     * @param user               current user logged
     * @param body               data to update
     * @param handler            Function handler returning data
     */
    void getFile(UserInfos user, MultiMap body, Handler<AsyncResult<JsonObject>> handler);

    /**
     * Motifs qu'une famille peut choisir en déclarant une absence : motifs d'absence non masqués de
     * l'établissement (et motifs communs), triés par libellé.
     *
     * @param structureId établissement de l'élève
     * @return liste d'objets {id, label}
     */
    Future<JsonArray> getStatementReasons(String structureId);

    /**
     * Vérifie que l'élève est inscrit (dans une classe) dans l'établissement donné.
     *
     * @param studentId   identifiant de l'élève
     * @param structureId identifiant de l'établissement
     * @return true si l'élève appartient à l'établissement
     */
    Future<Boolean> isStudentInStructure(String studentId, String structureId);

    /**
     * Normalise le motif d'une déclaration en cours de création : vide → null ; sinon il doit être un motif
     * proposé aux familles de l'établissement de la déclaration ({@link #getStatementReasons(String)}).
     * En cas de succès, {@code body.reason_id} contient l'identifiant entier ou null.
     *
     * @param body corps de la déclaration (structure_id, reason_id éventuel)
     * @return échec si le motif est illisible ou n'appartient pas à l'établissement
     */
    Future<Void> checkStatementReason(JsonObject body);
}
