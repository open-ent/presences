package fr.openent.presences.service.impl;

import fr.openent.presences.db.DB;
import io.vertx.core.Vertx;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.sql.Sql;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * Banc d'essai : branche l'accès SQL du module sur le bus d'événements d'un Vertx local et garde chaque requête
 * envoyée, pour vérifier le texte SQL et les paramètres sans base de données.
 * Ex. : après un appel au service, {@code requetes()} donne la liste des requêtes émises.
 */
final class SqlCapture {
    final Vertx vertx = Vertx.vertx();
    private final List<JsonObject> statements = new CopyOnWriteArrayList<>();
    // Valeur d'origine du schéma, prise une seule fois même si un test crée plusieurs SqlCapture ; restaurée par close()
    private static String schemaInitial;
    private static boolean schemaMemorise = false;

    /** @param reponse construit la réponse du serveur SQL à partir de la requête reçue (null : réponse vide) */
    SqlCapture(Function<JsonObject, JsonObject> reponse) {
        if (!schemaMemorise) {
            schemaInitial = fr.openent.presences.Presences.dbSchema;
            schemaMemorise = true;
        }
        fr.openent.presences.Presences.dbSchema = "presences"; // normalement lu dans la configuration au démarrage
        EventBus eb = vertx.eventBus();
        eb.consumer("test.sql", message -> {
            JsonObject body = (JsonObject) message.body();
            statements.add(body);
            JsonObject answer = reponse == null ? null : reponse.apply(body);
            message.reply(answer != null ? answer : vide());
        });
        Sql.getInstance().init(eb, "test.sql");
        DB.getInstance().init(null, Sql.getInstance(), null);
    }

    static JsonObject vide() {
        return new JsonObject().put("status", "ok").put("rows", 0).put("fields", new JsonArray()).put("results", new JsonArray());
    }

    /** Réponse « une ligne » : champs et valeurs dans le format du serveur SQL. */
    static JsonObject uneLigne(JsonArray champs, JsonArray valeurs) {
        return new JsonObject().put("status", "ok").put("rows", 1).put("fields", champs).put("results", new JsonArray().add(valeurs));
    }

    List<JsonObject> requetes() {
        return statements;
    }

    /** Dernière requête dont le texte contient le fragment donné, ou null. */
    JsonObject derniereContenant(String fragment) {
        JsonObject found = null;
        for (JsonObject s : statements) {
            if (s.getString("statement", "").contains(fragment)) found = s;
        }
        return found;
    }

    /** Ferme le Vertx et remet le schéma statique à sa valeur d'origine, pour ne pas fausser les autres tests de la JVM. */
    void close() {
        fr.openent.presences.Presences.dbSchema = schemaInitial;
        schemaMemorise = false;
        vertx.close();
    }
}
