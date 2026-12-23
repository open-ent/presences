package fr.openent.statistics_presences.indicator;

import fr.openent.presences.common.presences.Presences;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Les statistiques du personnel demandent le libellé réel des motifs confidentiels (message du bus avec canSeeConfidentialLabel = vrai). */
public class ConfidentialLabelStatisticsTest {

    @Test
    public void lesStatistiquesDemandentLeVraiLibelle() throws Exception {
        Vertx vertx = Vertx.vertx();
        try {
            CompletableFuture<JsonObject> recu = new CompletableFuture<>();
            vertx.eventBus().consumer("fr.openent.presences", m -> recu.complete((JsonObject) m.body()));
            Presences.getInstance().init(vertx.eventBus());
            IndicatorGeneric.retrieveReasons("s1");
            JsonObject msg = recu.get(5, TimeUnit.SECONDS);
            Assert.assertEquals("get-reasons", msg.getString("action"));
            Assert.assertEquals(Boolean.TRUE, msg.getBoolean("canSeeConfidentialLabel"));
        } finally {
            vertx.close();
        }
    }
}
