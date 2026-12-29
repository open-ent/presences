package fr.openent.massmailing.service.impl;

import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.Async;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/** Envoi des bulletins aux responsables : réglage, destinataires, pièce jointe, échecs, journal. */
@RunWith(VertxUnitRunner.class)
public class DefaultBulletinMailServiceTest {

    /** Courrier et journal simulés : rien ne part, tout est consigné. */
    static class FakeGateway implements DefaultBulletinMailService.Gateway {
        boolean enabled = true;
        JsonArray relatives = new JsonArray();
        List<String> failingRecipients = new ArrayList<>();
        final List<JsonObject> sends = new ArrayList<>();
        final List<JsonObject> journal = new ArrayList<>();

        @Override
        public Future<Boolean> isEnabled(String structure) {
            return Future.succeededFuture(enabled);
        }

        @Override
        public Future<JsonArray> relatives(List<String> studentIds) {
            return Future.succeededFuture(relatives);
        }

        @Override
        public Future<Void> send(String structure, String baseUrl, String recipient, String subject, String bodyHtml,
                                 JsonArray attachments) {
            if (failingRecipients.contains(recipient)) return Future.failedFuture("refusé");
            sends.add(new JsonObject().put("recipient", recipient).put("subject", subject)
                    .put("body", bodyHtml).put("attachments", attachments));
            return Future.succeededFuture();
        }

        @Override
        public Future<Void> journal(String structure, String studentId, String recipientId, String recipient,
                                    String content, JsonObject metadata) {
            journal.add(new JsonObject().put("student_id", studentId).put("recipient_id", recipientId)
                    .put("recipient", recipient).put("metadata", metadata));
            return Future.succeededFuture();
        }
    }

    private FakeGateway gateway;
    private DefaultBulletinMailService service;

    @Before
    public void setUp() {
        gateway = new FakeGateway();
        service = new DefaultBulletinMailService(gateway);
    }

    private static JsonObject relative(String student, String id, String email) {
        return new JsonObject().put("student_id", student).put("student_name", "Élève " + student).put("id", id).put("contact", email);
    }

    private static JsonObject request(String... studentIds) {
        JsonArray bulletins = new JsonArray();
        for (String id : studentIds) {
            bulletins.add(new JsonObject().put("student_id", id)
                    .put("file_name", "6A_" + id + "_T1.pdf").put("content", "UERG"));
        }
        return new JsonObject().put("structure", "S1").put("period", "Trimestre 1").put("domain", "").put("locale", "fr")
                .put("author", new JsonObject().put("id", "U-ADMIN").put("name", "Directrice Test"))
                .put("bulletins", bulletins);
    }

    @Test
    public void unMessageParResponsableAvecLePdfEnPieceJointe(TestContext ctx) {
        gateway.relatives = new JsonArray()
                .add(relative("E1", "P1", "mere@test.invalid"))
                .add(relative("E1", "P2", "pere@test.invalid"));
        Async async = ctx.async();
        service.send(request("E1")).onComplete(ctx.asyncAssertSuccess(report -> {
            ctx.assertFalse(report.getBoolean("disabled"));
            ctx.assertEquals(2, gateway.sends.size());
            JsonObject attachment = gateway.sends.get(0).getJsonArray("attachments").getJsonObject(0);
            ctx.assertEquals("6A_E1_T1.pdf", attachment.getString("name"));
            ctx.assertEquals("UERG", attachment.getString("content"));
            ctx.assertEquals(new JsonArray().add("mere@test.invalid").add("pere@test.invalid"),
                    report.getJsonArray("sent").getJsonObject(0).getJsonArray("recipients"));
            ctx.assertTrue(report.getJsonArray("withoutContact").isEmpty());
            async.complete();
        }));
    }

    @Test
    public void unEleveSansResponsableJoignableEstListe(TestContext ctx) {
        gateway.relatives = new JsonArray().add(relative("E1", "P1", "mere@test.invalid"))
                .add(relative("E2", "P3", "  "));
        service.send(request("E1", "E2", "E3")).onComplete(ctx.asyncAssertSuccess(report -> {
            ctx.assertEquals(new JsonArray().add("E2").add("E3"), report.getJsonArray("withoutContact"));
            ctx.assertEquals(1, report.getJsonArray("sent").size());
            ctx.assertEquals(1, gateway.sends.size());
        }));
    }

    @Test
    public void rienNePartSiLEtablissementNAPasActive(TestContext ctx) {
        gateway.enabled = false;
        gateway.relatives = new JsonArray().add(relative("E1", "P1", "mere@test.invalid"));
        service.send(request("E1")).onComplete(ctx.asyncAssertSuccess(report -> {
            ctx.assertTrue(report.getBoolean("disabled"));
            ctx.assertTrue(gateway.sends.isEmpty());
            ctx.assertTrue(gateway.journal.isEmpty());
        }));
    }

    @Test
    public void leJournalConserveDestinataireEtAuteur(TestContext ctx) {
        gateway.relatives = new JsonArray().add(relative("E1", "P1", "mere@test.invalid"));
        service.send(request("E1")).onComplete(ctx.asyncAssertSuccess(report -> {
            ctx.assertEquals(1, gateway.journal.size());
            JsonObject entry = gateway.journal.get(0);
            ctx.assertEquals("mere@test.invalid", entry.getString("recipient"));
            ctx.assertEquals("P1", entry.getString("recipient_id"));
            ctx.assertEquals("E1", entry.getString("student_id"));
            JsonObject metadata = entry.getJsonObject("metadata");
            ctx.assertEquals("BULLETIN", metadata.getString("source"));
            ctx.assertEquals("U-ADMIN", metadata.getString("author_id"));
            ctx.assertEquals("Directrice Test", metadata.getString("author_name"));
            ctx.assertEquals("Trimestre 1", metadata.getString("period"));
        }));
    }

    @Test
    public void unEchecEstCompteSansJournalNiBlocageDesAutres(TestContext ctx) {
        gateway.failingRecipients.add("pere@test.invalid");
        gateway.relatives = new JsonArray()
                .add(relative("E1", "P1", "mere@test.invalid"))
                .add(relative("E1", "P2", "pere@test.invalid"));
        service.send(request("E1")).onComplete(ctx.asyncAssertSuccess(report -> {
            ctx.assertEquals(1, gateway.sends.size());
            ctx.assertEquals(1, gateway.journal.size());
            ctx.assertEquals("pere@test.invalid", report.getJsonArray("failed").getJsonObject(0).getString("recipient"));
            ctx.assertEquals(new JsonArray().add("mere@test.invalid"),
                    report.getJsonArray("sent").getJsonObject(0).getJsonArray("recipients"));
        }));
    }

    @Test
    public void uneAdresseCommuneNeRecoitQuUnMessage(TestContext ctx) {
        gateway.relatives = new JsonArray()
                .add(relative("E1", "P1", "Famille@test.invalid"))
                .add(relative("E1", "P2", "famille@test.invalid"));
        service.send(request("E1")).onComplete(ctx.asyncAssertSuccess(report -> ctx.assertEquals(1, gateway.sends.size())));
    }

    /** Parents à deux adresses postales : un bulletin par responsable, celui de l'autre porte son adresse. */
    private static JsonObject addressed(String student, String externalId) {
        return new JsonObject().put("student_id", student).put("file_name", "pour-" + externalId + ".pdf").put("content", "UERG")
                .put("relative_external_id", externalId);
    }

    @Test
    public void chaqueResponsableRecoitSonBulletin(TestContext ctx) {
        gateway.relatives = new JsonArray()
                .add(relative("E1", "P1", "mere@test.invalid").put("external_id", "X1"))
                .add(relative("E1", "P2", "pere@test.invalid").put("external_id", "X2"));
        JsonObject request = request().put("bulletins", new JsonArray().add(addressed("E1", "X2")).add(addressed("E1", "X1")));
        service.send(request).onComplete(ctx.asyncAssertSuccess(report -> {
            ctx.assertEquals(2, gateway.sends.size());
            for (JsonObject send : gateway.sends) {
                String expected = "mere@test.invalid".equals(send.getString("recipient")) ? "pour-X1.pdf" : "pour-X2.pdf";
                ctx.assertEquals(expected, send.getJsonArray("attachments").getJsonObject(0).getString("name"));
            }
            ctx.assertEquals(1, report.getJsonArray("sent").size());
        }));
    }

    @Test
    public void leBulletinDeLAutreResponsableNePartJamais(TestContext ctx) {
        gateway.relatives = new JsonArray()
                .add(relative("E1", "P1", "mere@test.invalid").put("external_id", "X1"))
                .add(relative("E1", "P2", "pere@test.invalid").put("external_id", "X2"));
        JsonObject request = request().put("bulletins", new JsonArray().add(addressed("E1", "X2")));
        service.send(request).onComplete(ctx.asyncAssertSuccess(report -> {
            ctx.assertEquals(1, gateway.sends.size());
            ctx.assertEquals("pere@test.invalid", gateway.sends.get(0).getString("recipient"));
            ctx.assertEquals(new JsonArray().add(new JsonObject().put("student_id", "E1").put("recipient", "mere@test.invalid")),
                    report.getJsonArray("notAddressed"));
            ctx.assertTrue(report.getJsonArray("withoutContact").isEmpty());
        }));
    }

    @Test
    public void adresseElectroniqueCommuneMaisDeuxBulletinsDeuxMessages(TestContext ctx) {
        gateway.relatives = new JsonArray()
                .add(relative("E1", "P1", "famille@test.invalid").put("external_id", "X1"))
                .add(relative("E1", "P2", "famille@test.invalid").put("external_id", "X2"));
        JsonObject request = request().put("bulletins", new JsonArray().add(addressed("E1", "X1")).add(addressed("E1", "X2")));
        service.send(request).onComplete(ctx.asyncAssertSuccess(report -> ctx.assertEquals(2, gateway.sends.size())));
    }

    @Test
    public void requeteIncompleteRefusee(TestContext ctx) {
        service.send(new JsonObject().put("bulletins", new JsonArray())).onComplete(ctx.asyncAssertFailure());
    }

    @Test
    public void aucunBulletinMaisEtablissementActifRepondActifSansRienEnvoyer(TestContext ctx) {
        service.send(request()).onComplete(ctx.asyncAssertSuccess(report -> {
            ctx.assertFalse(report.getBoolean("disabled"));
            ctx.assertTrue(report.getJsonArray("sent").isEmpty());
            ctx.assertTrue(gateway.sends.isEmpty());
        }));
    }

    @Test
    public void aucunBulletinEtEtablissementDesactiveRepondDesactive(TestContext ctx) {
        gateway.enabled = false;
        service.send(request()).onComplete(ctx.asyncAssertSuccess(report -> ctx.assertTrue(report.getBoolean("disabled"))));
    }

    @Test
    public void requeteDuJournalEcritDansLaTableDuPublipostage() {
        String query = DefaultBulletinMailGateway.journalQuery();
        org.junit.Assert.assertTrue(query.contains("massmailing.mailing"));
        org.junit.Assert.assertTrue(query.contains("CAST(? AS json)"));
        JsonArray values = DefaultBulletinMailGateway.journalValues("S1", "E1", "P1", "mere@test.invalid", "texte",
                new JsonObject().put("source", "BULLETIN"));
        org.junit.Assert.assertEquals(6, values.size());
        org.junit.Assert.assertEquals("{\"source\":\"BULLETIN\"}", values.getString(5));
    }
}
