package fr.openent.incidents.security.summons;

import fr.openent.incidents.helper.SummonsQueryHelper;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonObject;
import org.entcore.common.sql.Sql;
import org.entcore.common.sql.SqlResult;

import java.util.HashSet;
import java.util.function.Predicate;

/** Lecture de la convocation visée par /summons/:id/…, commune aux filtres de droit et au contrôleur. */
public final class SummonsResource {
    private SummonsResource() {
    }

    /** Identifiant de l'adresse. « 12 » → 12 ; « abc », « -1 » ou deux valeurs différentes (/summons/12?id=13) → null. */
    public static Long id(HttpServerRequest request) {
        if (new HashSet<>(request.params().getAll("id")).size() != 1) return null;
        String value = request.params().get("id");
        try {
            long id = Long.parseLong(value);
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Autorise si la convocation existe et satisfait la règle. Un identifiant mal formé ne désigne aucune convocation :
     * il passe, et le contrôleur répond 400.
     */
    static void authorize(HttpServerRequest request, Predicate<JsonObject> rule, Handler<Boolean> handler) {
        Long id = id(request);
        if (id == null) {
            handler.handle(true);
            return;
        }
        SummonsQueryHelper.Query query = SummonsQueryHelper.find(id);
        // La lecture en base est asynchrone : sans pause, le corps de la requête serait perdu avant d'être lu.
        request.pause();
        Sql.getInstance().prepared(query.sql, query.params, SqlResult.validResultHandler(result -> {
            request.resume();
            handler.handle(result.isRight() && !result.right().getValue().isEmpty() && rule.test(result.right().getValue().getJsonObject(0)));
        }));
    }
}
