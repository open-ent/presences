package fr.openent.presences.model;

import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

public class ReasonModelConfidentialTest {

    @Test
    public void leDrapeauEstRelu() {
        ReasonModel reason = new ReasonModel(new JsonObject().put("id", 3).put("label", "Rendez-vous infirmière").put("confidential", true));
        Assert.assertTrue(reason.isConfidential());
        Assert.assertEquals(Boolean.TRUE, reason.toJson().getBoolean("confidential"));
    }

    @Test
    public void parDefautUnMotifNEstPasConfidentiel() {
        ReasonModel fromRow = new ReasonModel(new JsonObject().put("id", 4).put("label", "Maladie"));
        Assert.assertFalse(fromRow.isConfidential());
        Assert.assertFalse(new ReasonModel().isConfidential());
        Assert.assertEquals(Boolean.FALSE, fromRow.toJson().getBoolean("confidential"));
    }
}
