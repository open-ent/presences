package fr.openent.presences.service.impl;

import fr.openent.presences.Presences;
import fr.openent.presences.common.helper.FutureHelper;
import fr.openent.presences.service.ActionService;
import fr.wseduc.webutils.Either;
import io.vertx.core.CompositeFuture;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.common.sql.Sql;
import org.entcore.common.sql.SqlResult;

import java.util.List;

public class DefaultActionService implements ActionService {

    private static final Logger LOGGER = LoggerFactory.getLogger(DefaultActionService.class);

    @Override
    public void get(String structureId, Handler<Either<String, JsonArray>> handler) {
        Promise<JsonArray> actionsPromise = Promise.promise();
        Promise<JsonArray> actionsUsedPromise = Promise.promise();

        fetchActions(structureId, FutureHelper.handlerEitherPromise(actionsPromise));
        fetchUsedAction(structureId, FutureHelper.handlerEitherPromise(actionsUsedPromise));

        Future.all(actionsPromise.future(), actionsUsedPromise.future()).onComplete(event -> {
            if (event.failed()) {
                String message = "[Presences@DefaultActionService] Failed to fetch action";
                LOGGER.error(message);
                handler.handle(new Either.Left<>(message));
            } else {
                JsonArray actions = actionsPromise.future().result();
                JsonArray actionUsed = actionsUsedPromise.future().result();
                for (int i = 0; i < actions.size(); i++) {
                    // set used false by default
                    actions.getJsonObject(i).put("used", false);
                    for (int j = 0; j < actionUsed.size(); j++) {
                        if (actions.getJsonObject(i).getLong("id")
                                .equals(actionUsed.getJsonObject(j).getLong("id"))) {
                            actions.getJsonObject(i).put("used", true);
                        }
                    }
                }
                handler.handle(new Either.Right<>(actions));
            }
        });
    }

    private void fetchUsedAction(String structureId, Handler<Either<String, JsonArray>> handler) {
        JsonArray params = new JsonArray().add(structureId);

        String query = "WITH ids AS (" +
                "SELECT a.id, a.label, a.abbreviation FROM " + Presences.dbSchema + ".actions a " +
                "WHERE structure_id = ?) " +
                "SELECT DISTINCT i.id, i.label, i.abbreviation FROM ids i " +
                "WHERE (i.id IN (SELECT action_id FROM " + Presences.dbSchema + ".event_actions))";
        Sql.getInstance().prepared(query, params, SqlResult.validResultHandler(handler));
    }

    public void fetchActions(String structureId, Handler<Either<String, JsonArray>> handler) {
        JsonArray params = new JsonArray().add(structureId);
        String query = "SELECT * FROM " + Presences.dbSchema + ".actions WHERE structure_id = ?";
        Sql.getInstance().prepared(query, params, SqlResult.validResultHandler(handler));
    }

    @Override
    public void create(JsonObject actionBody, Handler<Either<String, JsonObject>> handler) {
        String query = "INSERT INTO " + Presences.dbSchema + ".actions " +
                "(structure_id, label, abbreviation)" + "VALUES (?, ?, ?) RETURNING id";
        JsonArray params = new JsonArray()
                .add(actionBody.getString("structureId"))
                .add(actionBody.getString("label"))
                .add(actionBody.getString("abbreviation"));
        Sql.getInstance().prepared(query, params, SqlResult.validUniqueResultHandler(handler));
    }

    @Override
    public void put(JsonObject actionBody, Handler<Either<String, JsonObject>> handler) {
        String query = "UPDATE presences.actions " +
                "SET label = ?, abbreviation = ?, hidden = ? WHERE id = ? RETURNING id";
        JsonArray params = new JsonArray()
                .add(actionBody.getString("label"))
                .add(actionBody.getString("abbreviation"))
                .add(actionBody.getBoolean("hidden"))
                .add(actionBody.getInteger("id"));
        Sql.getInstance().prepared(query, params, SqlResult.validUniqueResultHandler(handler));
    }

    @Override
    public void delete(Integer actionId, Handler<Either<String, JsonObject>> handler) {
        String query = "DELETE FROM  " + Presences.dbSchema + ".actions WHERE id = " + actionId +
                " RETURNING id as id_deleted";
        Sql.getInstance().raw(query, SqlResult.validUniqueResultHandler(handler));
    }

    /**
     * Requête de périmètre : nombre de types d'action existants parmi actionIds (total) et nombre de ceux d'un des établissements
     * (permis). structureIds vide : permis = 0. Exemple : types 3 (de F) et 4 (de A), structureIds = [A] → total 2, permis 1.
     */
    public static JsonObject perimetreStatement(List<Long> actionIds, List<String> structureIds) {
        JsonArray params = new JsonArray();
        String filtre = structureIds.isEmpty() ? "FALSE" : "structure_id IN " + Sql.listPrepared(structureIds);
        structureIds.forEach(params::add);
        String query = "SELECT COUNT(*) AS total, COUNT(*) FILTER (WHERE " + filtre + ") AS permis FROM " + Presences.dbSchema +
                ".actions WHERE id IN " + Sql.listPrepared(actionIds);
        actionIds.forEach(params::add);
        return new JsonObject().put("statement", query).put("values", params);
    }

    @Override
    public Future<Boolean> actionsDansEtablissements(List<Long> actionIds, List<String> structureIds) {
        if (structureIds == null || actionIds.isEmpty()) {
            return Future.succeededFuture(true);
        }
        Promise<Boolean> promise = Promise.promise();
        JsonObject statement = perimetreStatement(actionIds, structureIds);
        Sql.getInstance().prepared(statement.getString("statement"), statement.getJsonArray("values"),
                SqlResult.validUniqueResultHandler(res -> {
                    if (res.isLeft()) {
                        LOGGER.error("[Presences@DefaultActionService] Failed to check actions structures");
                        promise.fail(res.left().getValue());
                    } else {
                        JsonObject row = res.right().getValue();
                        promise.complete(row.getLong("total", 0L).equals(row.getLong("permis", 0L)));
                    }
                }));
        return promise.future();
    }

    @Override
    public void getLastAbbreviations(List<Integer> events, Handler<Either<String, JsonArray>> handler) {
        if (events.isEmpty()) {
            handler.handle(new Either.Right<>(new JsonArray()));
            return;
        }

        String query = "WITH last_actions AS ( " +
                " SELECT MAX(event_actions.id) as id, event_id" +
                " FROM " + Presences.dbSchema + ".event_actions" +
                " INNER JOIN " + Presences.dbSchema + ".actions" +
                " ON (event_actions.action_id = actions.id)" +
                " WHERE event_id IN " + Sql.listPrepared(events)
                + " GROUP BY event_id)" +
                " SELECT actions.abbreviation as abbreviation, last_actions.event_id as event_id" +
                " FROM " + Presences.dbSchema + ".event_actions" +
                " INNER JOIN " + Presences.dbSchema + ".actions ON (actions.id = event_actions.action_id)" +
                " INNER JOIN last_actions ON (last_actions.id = event_actions.id)" +
                " WHERE last_actions.id = event_actions.id";

        JsonArray params = new JsonArray(events);
        Sql.getInstance().prepared(query, params, SqlResult.validResultHandler(handler));
    }
}
