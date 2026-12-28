package fr.openent.presences.service.impl;

import fr.openent.presences.common.presences.Presences;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Le message du bus transporte l'indicateur « includeConfidential » (faux par défaut, vrai pour les statistiques). */
public class ConfidentialBusMessageTest {

    private JsonObject envoyer(boolean variantePersonnel) throws Exception {
        Vertx vertx = Vertx.vertx();
        try {
            CompletableFuture<JsonObject> recu = new CompletableFuture<>();
            vertx.eventBus().consumer("fr.openent.presences", m -> recu.complete((JsonObject) m.body()));
            Presences.getInstance().init(vertx.eventBus());
            if (variantePersonnel) {
                Presences.getInstance().getEventsByStudent(1, Collections.singletonList("e1"), "s1", null, null, null,
                        "2026-09-01", "2026-12-31", false, "HOUR", null, true, r -> { });
            } else {
                Presences.getInstance().getEventsByStudent(1, Collections.singletonList("e1"), "s1", null, null, null,
                        "2026-09-01", "2026-12-31", false, "HOUR", null, r -> { });
            }
            return recu.get(5, TimeUnit.SECONDS);
        } finally {
            vertx.close();
        }
    }

    @Test
    public void parDefautLesAbsencesConfidentiellesSontEcartees() throws Exception {
        Assert.assertEquals(Boolean.FALSE, envoyer(false).getBoolean("includeConfidential"));
    }

    @Test
    public void lePersonnelPeutLesDemander() throws Exception {
        JsonObject msg = envoyer(true);
        Assert.assertEquals(Boolean.TRUE, msg.getBoolean("includeConfidential"));
        Assert.assertEquals("get-events-by-student", msg.getString("action"));
    }
}
