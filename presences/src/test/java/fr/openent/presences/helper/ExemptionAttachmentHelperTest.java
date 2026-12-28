package fr.openent.presences.helper;

import fr.openent.presences.model.Exemption.ExemptionBody;
import fr.openent.presences.model.Exemption.ExemptionView;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class ExemptionAttachmentHelperTest {

    private static JsonObject file(String id, String name, long size) {
        return new JsonObject().put("id", id).put("name", name).put("content_type", "application/pdf").put("size", size);
    }

    private static UserInfos user(String structure) {
        UserInfos user = new UserInfos();
        user.setUserId("u1");
        user.setStructures(Collections.singletonList(structure));
        return user;
    }

    @Test
    public void sanitizeGardeLesQuatrePropriétésConnues() {
        JsonObject clean = ExemptionAttachmentHelper.sanitize(file("a", "certificat.pdf", 10).put("pirate", 1));
        assertFalse(clean.containsKey("pirate"));
        assertEquals("certificat.pdf", clean.getString("name"));
        assertNull(ExemptionAttachmentHelper.sanitize("pas un objet"));
        assertNull(ExemptionAttachmentHelper.sanitize(null));
    }

    @Test
    public void errorRefuseDocumentMalFormeOuTropGros() {
        assertNull(ExemptionAttachmentHelper.error(null));
        assertNull(ExemptionAttachmentHelper.error(file("a", "x.pdf", 2L * 1024 * 1024)));
        assertNotNull(ExemptionAttachmentHelper.error(new JsonObject().put("name", "x.pdf")));
        assertNotNull(ExemptionAttachmentHelper.error(new JsonObject().put("id", "a")));
        assertNotNull(ExemptionAttachmentHelper.error(new JsonObject().put("id", " ").put("name", "x.pdf")));
        assertNotNull(ExemptionAttachmentHelper.error(file("a", "x.pdf", 12L * 1024 * 1024)));
    }

    @Test
    public void depositErrorExigeUnDepotConnuEtLeBonDeposant() {
        JsonObject declared = file("a", "x.pdf", 1);
        JsonObject deposit = file("a", "x.pdf", 100).put("user_id", "u1");
        assertNull(ExemptionAttachmentHelper.depositError(null, null, null, "u1"));
        assertNotNull("dépôt inconnu", ExemptionAttachmentHelper.depositError(declared, null, null, "u1"));
        assertNull(ExemptionAttachmentHelper.depositError(declared, deposit, null, "u1"));
        assertNotNull("déposé par un autre", ExemptionAttachmentHelper.depositError(declared, deposit, null, "u2"));
        // Document déjà joint à la dispense modifiée par un autre membre du personnel : conservé.
        assertNull(ExemptionAttachmentHelper.depositError(declared, deposit, "a", "u2"));
        // Autre document déjà joint : le nouveau doit être déposé par l'utilisateur.
        assertNotNull(ExemptionAttachmentHelper.depositError(declared, deposit, "b", "u2"));
        assertNotNull("taille réelle au dépôt", ExemptionAttachmentHelper.depositError(declared,
                deposit.copy().put("size", 20L * 1024 * 1024), null, "u1"));
    }

    @Test
    public void fromDepositPrendLaTailleRéelleEtPasCelleDuClient() {
        JsonObject fromDeposit = ExemptionAttachmentHelper.fromDeposit(file("a", "x.pdf", 9_000_000).put("user_id", "u1"));
        assertEquals(9_000_000L, fromDeposit.getLong("size").longValue());
        assertFalse(fromDeposit.containsKey("user_id"));
    }

    @Test
    public void shapeRowRegroupeLesColonnesAPlat() {
        JsonObject row = new JsonObject().put("id", 4).put("attachment_id", "a").put("attachment_name", "x.pdf")
                .put("attachment_content_type", "application/pdf").put("attachment_size", 10);
        ExemptionAttachmentHelper.shapeRow(row);
        assertEquals("a", row.getJsonObject("attachment").getString("id"));
        assertEquals("x.pdf", row.getJsonObject("attachment").getString("name"));
        assertFalse(row.containsKey("attachment_id"));
        JsonObject without = ExemptionAttachmentHelper.shapeRow(new JsonObject().put("id", 5));
        assertTrue(without.containsKey("attachment"));
        assertNull(without.getJsonObject("attachment"));
    }

    @Test
    public void canReadPersonnelDeLEtablissementAvecDroit() {
        assertTrue(ExemptionAttachmentHelper.canRead(user("A"), "A", true, false, false));
        assertTrue(ExemptionAttachmentHelper.canRead(user("A"), "A", false, true, false));
    }

    @Test
    public void canReadRefuseSansDroitAutreEtablissementOuAnonyme() {
        assertFalse("sans droit sur le registre ni les dispenses", ExemptionAttachmentHelper.canRead(user("A"), "A", false, false, false));
        assertFalse("autre établissement", ExemptionAttachmentHelper.canRead(user("A"), "B", true, true, false));
        assertFalse(ExemptionAttachmentHelper.canRead(user("A"), null, true, true, false));
        assertFalse(ExemptionAttachmentHelper.canRead(null, "A", true, true, false));
        assertTrue("administrateur de la plateforme", ExemptionAttachmentHelper.canRead(user("A"), "B", false, false, true));
    }

    @Test
    public void corpsEtVueRestituentÀDistanceEtDocument() {
        ExemptionBody body = new ExemptionBody(new JsonObject().put("remote_learning", true)
                .put("attachment", file("a", "x.pdf", 10).put("pirate", 1)));
        assertTrue(body.isRemoteLearning());
        assertEquals("a", body.getAttachment().getString("id"));
        assertFalse(body.getAttachment().containsKey("pirate"));
        ExemptionBody plain = new ExemptionBody(new JsonObject());
        assertFalse(plain.isRemoteLearning());
        assertNull(plain.getAttachment());

        ExemptionView view = new ExemptionView(new JsonObject().put("remote_learning", true).put("attachment_id", "a")
                .put("attachment_name", "x.pdf").put("attachment_content_type", "application/pdf").put("attachment_size", 10));
        JsonObject json = view.toJsonObject();
        assertTrue(json.getBoolean("remote_learning"));
        assertEquals("x.pdf", json.getJsonObject("attachment").getString("name"));
        assertNull(new ExemptionView(new JsonObject()).toJsonObject().getJsonObject("attachment"));
    }

    @Test
    public void valeursSqlDuDocumentNullesSansDocument() {
        JsonArray values = new JsonArray();
        ExemptionHelper.addAttachmentValues(values, new ExemptionBody(new JsonObject()));
        assertEquals(4, values.size());
        assertNull(values.getValue(0));
        values = new JsonArray();
        ExemptionHelper.addAttachmentValues(values, new ExemptionBody(new JsonObject().put("attachment", file("a", "x.pdf", 10))));
        assertEquals(Arrays.asList("a", "x.pdf", "application/pdf", 10L), values.getList());
    }

    @Test
    public void identifiantsDesLignesSupprimées() {
        JsonArray rows = new JsonArray().add(new JsonObject().put("attachment_id", "a")).add(new JsonObject().put("attachment_id", "a"))
                .add(new JsonObject().put("id", 3)).add(new JsonObject().put("attachment_id", "b"));
        assertEquals(Arrays.asList("a", "b"), ExemptionAttachmentStore.attachmentIds(rows));
        assertTrue(ExemptionAttachmentStore.attachmentIds(null).isEmpty());
    }
}
