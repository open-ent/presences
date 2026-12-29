package fr.openent.massmailing.model;

import fr.openent.massmailing.model.Mailing.Mailing;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

/** Lecture d'une ligne du journal : publipostage classique ou bulletin envoyé par courriel. */
public class MailingTest {

    private static JsonObject ligne(String evenement, String metadata) {
        return new JsonObject().put("id", 7).put("student_id", "e1").put("recipient_id", "p1")
                .put("recipient", "parent@exemple.fr").put("structure_id", "s1").put("type", "MAIL")
                .put("mailing_event", evenement).put("metadata", metadata);
    }

    @Test
    public void envoiDeBulletinSansLigneDEvenementEstLu() {
        String metadata = "{\"source\":\"BULLETIN\",\"period\":\"Trimestre 1\",\"file_name\":\"bulletin.pdf\"," +
                "\"author_id\":\"a1\",\"author_name\":\"Dubois Marc\"}";
        JsonObject json = new Mailing(ligne(null, metadata)).toJSON();
        JsonObject bulletin = json.getJsonObject("bulletin");
        Assert.assertEquals("Trimestre 1", bulletin.getString("period"));
        Assert.assertEquals("Dubois Marc", bulletin.getString("author_name"));
        Assert.assertEquals("bulletin.pdf", bulletin.getString("file_name"));
        Assert.assertNull(json.getJsonObject("mailing_event").getString("event_type"));
    }

    @Test
    public void publipostageClassiqueNePorteAucunBulletin() {
        String evenement = "{\"id\":1,\"mailing_id\":7,\"event_id\":\"3\",\"event_type\":\"LATENESS\"}";
        JsonObject json = new Mailing(ligne(evenement, "{\"filename\":\"x.pdf\"}")).toJSON();
        Assert.assertNull(json.getJsonObject("bulletin"));
        Assert.assertEquals("LATENESS", json.getJsonObject("mailing_event").getString("event_type"));
    }

    @Test
    public void ligneSansMetadonneeEstLue() {
        Assert.assertNull(new Mailing(ligne(null, null)).toJSON().getJsonObject("bulletin"));
    }
}
