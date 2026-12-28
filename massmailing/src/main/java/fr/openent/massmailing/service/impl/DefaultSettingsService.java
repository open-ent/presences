package fr.openent.massmailing.service.impl;

import fr.openent.massmailing.Massmailing;
import fr.openent.massmailing.enums.MailingType;
import fr.openent.massmailing.model.Mailing.*;
import fr.openent.massmailing.service.SettingsService;
import fr.openent.presences.common.helper.*;
import fr.wseduc.webutils.Either;
import io.vertx.core.*;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.sql.Sql;
import org.entcore.common.sql.SqlResult;

import java.util.List;

public class DefaultSettingsService implements SettingsService {

    private String returningValues = "id, name, content, type, structure_id, category";

    /**
     * Requête de lecture des modèles : un « ? » par paramètre de {@link #buildTemplatesParams}, dans le même ordre.
     * Exemple : [ABSENCES] -> "... WHERE structure_id = ? AND type = ? AND ( 0 = 1 OR category = ? OR category = ?);"
     * (l'espace avant AND est indispensable : "type = ?AND" est rejeté par PostgreSQL, « trailing junk after parameter »).
     * Exemple : [ALL] -> "... WHERE structure_id = ? AND type = ?;" (aucun filtre de catégorie).
     */
    static String buildTemplatesQuery(List<String> listCategory) {
        final StringBuilder queryBuilder = new StringBuilder("SELECT id, name, content, type, structure_id, category FROM " + Massmailing.dbSchema + ".template WHERE structure_id = ? AND type = ?");
        if (!listCategory.contains("ALL")) {
            queryBuilder.append(" AND ( 0 = 1");
            listCategory.forEach(category -> queryBuilder.append(" OR category = ?"));
            queryBuilder.append(" OR category = ?)");
        }
        return queryBuilder.append(";").toString();
    }

    /** Paramètres de {@link #buildTemplatesQuery}. Exemple : (MAIL, S, [ABSENCES]) -> [S, MAIL, ABSENCES, ALL]. */
    static JsonArray buildTemplatesParams(MailingType type, String structure, List<String> listCategory) {
        final JsonArray params = new JsonArray().add(structure).add(type.toString());
        if (!listCategory.contains("ALL")) {
            listCategory.forEach(params::add);
            params.add("ALL");
        }
        return params;
    }

    @Override
    public Future<List<Template>> getTemplates(MailingType type, String structure, List<String> listCategory) {
        Promise<List<Template>> promise = Promise.promise();
        final String query = buildTemplatesQuery(listCategory);
        final JsonArray params = buildTemplatesParams(type, structure, listCategory);

        Sql.getInstance().prepared(query, params,
                SqlResult.validResultHandler(IModelHelper.sqlResultToIModel(promise, Template.class,
                        String.format("[Massmailing@%s::getTemplates] Failed to get templates", this.getClass().getSimpleName())
                )));

        return promise.future();
    }

    @Override
    public void createTemplate(JsonObject template, String userId, Handler<Either<String, JsonObject>> handler) {
        String type = template.getString("type");
        String content = template.getString("content");
        String category = template.getString("category");

        if (!isRespectedSmsLengthContent(type, content, handler)) {
            return;
        }

        String query = "INSERT INTO " + Massmailing.dbSchema + ".template (structure_id, name, content, type, owner, category) " +
                "VALUES (?, ?, ?, ?, ?, ?) RETURNING " + returningValues;
        JsonArray params = new JsonArray()
                .add(template.getString("structure_id"))
                .add(template.getString("name"))
                .add(content)
                .add(type)
                .add(userId)
                .add(category);

        Sql.getInstance().prepared(query, params, SqlResult.validUniqueResultHandler(handler));
    }

    @Override
    public void updateTemplate(Integer id, JsonObject template, Handler<Either<String, JsonObject>> handler) {
        String type = template.getString("type");
        String content = template.getString("content");
        String category = template.getString("category");

        if (!isRespectedSmsLengthContent(type, content, handler)) {
            return;
        }

        // Le modèle doit appartenir à l'établissement du gestionnaire (celui du corps, contrôlé par Manage) et ne change
        // jamais d'établissement. Exemple : le gestionnaire de A modifiant l'identifiant d'un modèle de B ne touche aucune ligne.
        String query = "UPDATE " + Massmailing.dbSchema + ".template " +
                "SET name = ?, content = ?, type = ?, category = ? " +
                "WHERE id = ? AND structure_id = ? " +
                "RETURNING " + returningValues;

        JsonArray params = new JsonArray()
                .add(template.getString("name"))
                .add(content)
                .add(type)
                .add(category)
                .add(id)
                .add(template.getString("structure_id"));

        // Aucune ligne mise à jour (modèle inexistant ou d'un autre établissement) : refus explicite plutôt qu'un « succès » vide.
        Sql.getInstance().prepared(query, params, SqlResult.validUniqueResultHandler(result -> {
            if (result.isRight() && result.right().getValue().isEmpty()) {
                handler.handle(new Either.Left<>("Template not found for this structure"));
            } else {
                handler.handle(result);
            }
        }));
    }

    @Override
    public void deleteTemplate(Integer id, Handler<Either<String, JsonObject>> handler) {
        String query = "DELETE FROM " + Massmailing.dbSchema + ".template WHERE id = ?;";
        JsonArray params = new JsonArray().add(id);

        Sql.getInstance().prepared(query, params, SqlResult.validUniqueResultHandler(handler));
    }

    @Override
    public void get(MailingType type, Integer id, String structure, Handler<Either<String, JsonObject>> handler) {
        String query = "SELECT name, content FROM " + Massmailing.dbSchema + ".template WHERE id = ? AND structure_id = ? AND type = ?;";
        JsonArray params = new JsonArray().add(id).add(structure).add(type.name());

        Sql.getInstance().prepared(query, params, SqlResult.validUniqueResultHandler(handler));
    }

    private boolean isRespectedSmsLengthContent(String type, String content, Handler<Either<String, JsonObject>> handler) {
        if (MailingType.SMS.toString().equals(type)) {
            if (content.length() > 160) {
                handler.handle(new Either.Left<>("Constraint max length content not respected"));
                return false;
            }
        }
        return true;
    }
}
