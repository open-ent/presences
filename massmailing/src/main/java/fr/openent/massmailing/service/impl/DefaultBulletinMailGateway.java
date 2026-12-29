package fr.openent.massmailing.service.impl;

import fr.openent.massmailing.Massmailing;
import fr.openent.presences.common.helper.NotificationEmailHelper;
import fr.openent.presences.common.helper.NotificationSettingsReader;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.neo4j.Neo4j;
import org.entcore.common.neo4j.Neo4jResult;
import org.entcore.common.sql.Sql;
import org.entcore.common.sql.SqlResult;

import java.util.List;

/** Branchement réel (réglage Présences, annuaire, courrier habillé, journal du publipostage). */
public class DefaultBulletinMailGateway implements DefaultBulletinMailService.Gateway {
    /** Type du réglage d'établissement, cf. {@code NotificationEmailType.BULLETIN_MAIL} du module Présences. */
    static final String SETTING_TYPE = "BULLETIN_MAIL";

    private final NotificationEmailHelper emailHelper;

    public DefaultBulletinMailGateway(NotificationEmailHelper emailHelper) {
        this.emailHelper = emailHelper;
    }

    @Override
    public Future<Boolean> isEnabled(String structure) {
        return NotificationSettingsReader.read(structure, SETTING_TYPE)
                .map(setting -> setting != null && Boolean.TRUE.equals(setting.getBoolean("enabled")));
    }

    @Override
    public Future<JsonArray> relatives(List<String> studentIds) {
        Promise<JsonArray> promise = Promise.promise();
        String query = "MATCH (u:User)-[:RELATED]->(r:User) WHERE u.id IN $students " +
                "AND r.email IS NOT NULL AND r.email <> '' " +
                "RETURN DISTINCT u.id AS student_id, r.id AS id, r.externalId AS external_id, r.email AS contact, (u.firstName + ' ' + u.lastName) AS student_name";
        Neo4j.getInstance().execute(query, new JsonObject().put("students", new JsonArray(studentIds)),
                Neo4jResult.validResultHandler(event -> {
                    if (event.isLeft()) promise.fail(event.left().getValue());
                    else promise.complete(event.right().getValue());
                }));
        return promise.future();
    }

    @Override
    public Future<Void> send(String structure, String baseUrl, String recipient, String subject, String bodyHtml,
                             JsonArray attachments) {
        // Objet et corps imposés ; habillage (logo, signature, pied de page) du gabarit presences-massmailing.
        return NotificationEmailHelper.render(baseUrl, NotificationEmailHelper.MASSMAILING, structure, null,
                        bodyHtml, subject, subject)
                .compose(email -> emailHelper.send(email, recipient, attachments));
    }

    @Override
    public Future<Void> journal(String structure, String studentId, String recipientId, String recipient,
                                String content, JsonObject metadata) {
        Promise<Void> promise = Promise.promise();
        Sql.getInstance().prepared(journalQuery(), journalValues(structure, studentId, recipientId, recipient, content, metadata),
                SqlResult.validUniqueResultHandler(event -> {
                    if (event.isLeft()) promise.fail(event.left().getValue());
                    else promise.complete();
                }));
        return promise.future();
    }

    /** Même table que le publipostage ; sans ligne d'événement, la ligne apparaît quand même dans son historique (jointure externe). */
    static String journalQuery() {
        return "INSERT INTO " + Massmailing.dbSchema + ".mailing(student_id, structure_id, type, content, " +
                "recipient_id, recipient, metadata) VALUES (?, ?, 'MAIL', ?, ?, ?, CAST(? AS json));";
    }

    static JsonArray journalValues(String structure, String studentId, String recipientId, String recipient,
                                   String content, JsonObject metadata) {
        return new JsonArray().add(studentId).add(structure).add(content).add(recipientId).add(recipient)
                .add(metadata.encode());
    }
}
