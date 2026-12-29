package fr.openent.massmailing.service.impl;

import fr.openent.massmailing.service.BulletinMailService;
import fr.wseduc.webutils.I18n;
import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DefaultBulletinMailService implements BulletinMailService {
    private static final Logger LOGGER = LoggerFactory.getLogger(DefaultBulletinMailService.class);

    /** Ce que le service demande au monde extérieur : tout ce qui est réseau, base ou courrier. */
    public interface Gateway {
        /** L'établissement a-t-il activé l'envoi des bulletins par e-mail ? (absence de réglage = non) */
        Future<Boolean> isEnabled(String structure);

        /** Responsables ayant une adresse : lignes {@code student_id}, {@code student_name}, {@code id}, {@code contact}. */
        Future<JsonArray> relatives(List<String> studentIds);

        /** Habille le message comme les autres courriers du publipostage, puis l'envoie à UN destinataire. */
        Future<Void> send(String structure, String baseUrl, String recipient, String subject, String bodyHtml,
                          JsonArray attachments);

        /** Trace d'un envoi réussi dans le journal du publipostage. */
        Future<Void> journal(String structure, String studentId, String recipientId, String recipient,
                             String content, JsonObject metadata);
    }

    private final Gateway gateway;

    public DefaultBulletinMailService(Gateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public Future<JsonObject> send(JsonObject request) {
        final String structure = request.getString("structure");
        final JsonArray bulletins = request.getJsonArray("bulletins", new JsonArray());
        if (structure == null) {
            return Future.failedFuture("structure obligatoire");
        }
        return gateway.isEnabled(structure).compose(enabled -> {
            if (!Boolean.TRUE.equals(enabled)) {
                return Future.succeededFuture(report(true, new JsonArray(), new JsonArray(), new JsonArray()));
            }
            // Liste vide (aucun bulletin généré) : rien à envoyer, mais le réglage de l'établissement a bien été lu,
            // donc « disabled: false » veut dire « envoi activé » et non « réglage non consulté ».
            if (bulletins.isEmpty()) {
                return Future.succeededFuture(report(false, new JsonArray(), new JsonArray(), new JsonArray()));
            }
            List<String> studentIds = new ArrayList<>();
            for (int i = 0; i < bulletins.size(); i++) studentIds.add(bulletins.getJsonObject(i).getString("student_id"));
            return gateway.relatives(studentIds).compose(rows -> sendAll(request, groupRecipients(rows)));
        });
    }

    private Future<JsonObject> sendAll(JsonObject request, Map<String, List<JsonObject>> recipientsByStudent) {
        final JsonArray bulletins = request.getJsonArray("bulletins");
        final JsonArray sent = new JsonArray();
        final JsonArray withoutContact = new JsonArray();
        final JsonArray failed = new JsonArray();
        // Un envoi à la fois : un bulletin pèse quelques centaines de ko, la file d'envoi de l'ENT n'est pas saturée.
        Future<Void> chain = Future.succeededFuture();
        for (int i = 0; i < bulletins.size(); i++) {
            final JsonObject bulletin = bulletins.getJsonObject(i);
            final String studentId = bulletin.getString("student_id");
            final List<JsonObject> recipients = recipientsByStudent.getOrDefault(studentId, new ArrayList<>());
            if (recipients.isEmpty()) {
                withoutContact.add(studentId);
                continue;
            }
            final JsonArray addresses = new JsonArray();
            for (JsonObject recipient : recipients) {
                chain = chain.compose(v -> sendOne(request, bulletin, recipient)
                        .map(ok -> {
                            if (ok) addresses.add(recipient.getString("contact"));
                            else failed.add(new JsonObject().put("student_id", studentId)
                                    .put("recipient", recipient.getString("contact")));
                            return (Void) null;
                        }));
            }
            chain = chain.map(v -> {
                if (!addresses.isEmpty()) sent.add(new JsonObject().put("student_id", studentId).put("recipients", addresses));
                return (Void) null;
            });
        }
        return chain.map(v -> report(false, sent, withoutContact, failed));
    }

    /** Envoie puis journalise ; {@code false} si l'envoi a échoué (rien n'est alors journalisé). */
    private Future<Boolean> sendOne(JsonObject request, JsonObject bulletin, JsonObject recipient) {
        final String structure = request.getString("structure");
        final String domain = request.getString("domain", "");
        final String locale = request.getString("locale", "fr");
        final String studentName = recipient.getString("student_name", "");
        final String period = request.getString("period", "");
        final String subject = I18n.getInstance().translate("massmailing.bulletin.mail.subject", domain, locale,
                studentName, period);
        final String body = I18n.getInstance().translate("massmailing.bulletin.mail.body", domain, locale,
                studentName, period);
        final JsonArray attachments = attachments(bulletin);
        final String address = recipient.getString("contact");
        return gateway.send(structure, request.getString("baseUrl", ""), address, subject, bodyHtml(body), attachments)
                .compose(v -> gateway.journal(structure, bulletin.getString("student_id"), recipient.getString("id"),
                                address, body, metadata(request, bulletin))
                        .recover(err -> {
                            // Le courrier est parti : une trace perdue ne doit pas le faire compter comme échoué.
                            LOGGER.error("[Massmailing@BulletinMail] Journal non enregistré pour " + address + " : " + err.getMessage());
                            return Future.succeededFuture();
                        }))
                .map(v -> true)
                .recover(err -> {
                    LOGGER.error("[Massmailing@BulletinMail] Échec d'envoi à " + address + " : " + err.getMessage());
                    return Future.succeededFuture(false);
                });
    }

    /** Pièce jointe au format attendu par l'envoi de courrier : nom et contenu en base64. */
    static JsonArray attachments(JsonObject bulletin) {
        return new JsonArray().add(new JsonObject()
                .put("name", bulletin.getString("file_name", "bulletin.pdf"))
                .put("content", bulletin.getString("content")));
    }

    /** Qui a envoyé quoi, pour quelle période : l'auteur est dans les métadonnées du journal. */
    static JsonObject metadata(JsonObject request, JsonObject bulletin) {
        JsonObject author = request.getJsonObject("author", new JsonObject());
        return new JsonObject()
                .put("source", "BULLETIN")
                .put("period", request.getString("period", ""))
                .put("file_name", bulletin.getString("file_name", "bulletin.pdf"))
                .put("author_id", author.getString("id"))
                .put("author_name", author.getString("name"));
    }

    /**
     * Responsables joignables par élève, sans doublon d'adresse (deux parents qui partagent la même
     * adresse ne reçoivent qu'un message), adresses vides écartées.
     */
    static Map<String, List<JsonObject>> groupRecipients(JsonArray rows) {
        Map<String, List<JsonObject>> byStudent = new LinkedHashMap<>();
        Map<String, List<String>> seen = new LinkedHashMap<>();
        for (int i = 0; i < rows.size(); i++) {
            JsonObject row = rows.getJsonObject(i);
            String contact = row.getString("contact");
            if (contact == null || contact.trim().isEmpty()) continue;
            String studentId = row.getString("student_id");
            String key = contact.trim().toLowerCase(Locale.ROOT);
            List<String> addresses = seen.computeIfAbsent(studentId, k -> new ArrayList<>());
            if (addresses.contains(key)) continue;
            addresses.add(key);
            byStudent.computeIfAbsent(studentId, k -> new ArrayList<>())
                    .add(new JsonObject().put("id", row.getString("id")).put("contact", contact.trim())
                            .put("student_name", row.getString("student_name", "")));
        }
        return byStudent;
    }

    private static String bodyHtml(String text) {
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<p style=\"margin:0;white-space:pre-line;\">" + escaped + "</p>";
    }

    private static JsonObject report(boolean disabled, JsonArray sent, JsonArray withoutContact, JsonArray failed) {
        return new JsonObject().put("disabled", disabled).put("sent", sent)
                .put("withoutContact", withoutContact).put("failed", failed);
    }
}
