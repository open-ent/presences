package fr.openent.presences.service;

import fr.wseduc.webutils.Either;
import io.vertx.core.Handler;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.List;

public interface ActionService {
    /**
     * get actions
     *
     * @param structureId Structure Identifier
     * @param handler     Function handler returning data
     */
    void get(String structureId, Handler<Either<String, JsonArray>> handler);

    /**
     * create action setting
     *
     * @param actionBody actionBody fetched
     * @param handler    Function handler returning data
     */
    void create(JsonObject actionBody, Handler<Either<String, JsonObject>> handler);

    /**
     * put reason setting
     *
     * @param actionBody actionBody fetched
     * @param handler    Function handler returning data
     */
    void put(JsonObject actionBody, Handler<Either<String, JsonObject>> handler);

    /**
     * delete reason setting
     *
     * @param actionId action identifier
     * @param handler  Function handler returning data
     */
    void delete(Integer actionId, Handler<Either<String, JsonObject>> handler);

    /**
     * Vrai si tous les types d'action EXISTANTS parmi actionIds sont d'un des établissements indiqués (actions.structure_id) ; un
     * identifiant inexistant ne compte pas. structureIds null = aucune limite (super-administrateur).
     * Exemple : type d'action 3 de l'établissement F, structureIds = [A] → faux.
     */
    io.vertx.core.Future<Boolean> actionsDansEtablissements(List<Long> actionIds, List<String> structureIds);


    /**
     * get last action
     *
     * @param events  event list
     * @param handler Function handler returning data
     */
    void getLastAbbreviations(List<Integer> events, Handler<Either<String, JsonArray>> handler);
}
