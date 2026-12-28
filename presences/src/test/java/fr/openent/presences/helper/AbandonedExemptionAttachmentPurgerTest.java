package fr.openent.presences.helper;

import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Sélection des dépôts périmés et SQL de recherche des dépôts abandonnés. */
public class AbandonedExemptionAttachmentPurgerTest {
    private static final long HOUR = 3_600_000L;
    private static final long MAX_AGE = 24 * HOUR;

    private JsonObject deposit(String id, Long ageMs) {
        JsonObject deposit = new JsonObject().put("id", id);
        if (ageMs != null) deposit.put(AbandonedExemptionAttachmentPurger.AGE_MS, ageMs);
        return deposit;
    }

    @Test
    public void depotPlusVieuxQueLeDelaiEstSelectionne() {
        assertEquals(Collections.singletonList("vieux"),
                AbandonedExemptionAttachmentPurger.selectStale(Collections.singletonList(deposit("vieux", 30 * HOUR)), MAX_AGE));
    }

    @Test
    public void depotRecentEstGarde() {
        assertTrue(AbandonedExemptionAttachmentPurger.selectStale(Collections.singletonList(deposit("recent", 2 * HOUR)), MAX_AGE).isEmpty());
    }

    @Test
    public void depotExactementAuDelaiEstGarde() {
        assertTrue(AbandonedExemptionAttachmentPurger.selectStale(Collections.singletonList(deposit("pile", MAX_AGE)), MAX_AGE).isEmpty());
    }

    @Test
    public void depotSansDateEstIgnore() {
        assertTrue(AbandonedExemptionAttachmentPurger.selectStale(Collections.singletonList(deposit("ancien", null)), MAX_AGE).isEmpty());
    }

    @Test
    public void melangeSeulsLesPerimesDatesSontSelectionnes() {
        List<String> ids = AbandonedExemptionAttachmentPurger.selectStale(Arrays.asList(
                deposit("a", 48 * HOUR), deposit("b", HOUR), deposit("c", null), deposit("d", 25 * HOUR)), MAX_AGE);
        assertEquals(Arrays.asList("a", "d"), ids);
    }

    @Test
    public void listeNulleDonneVide() {
        assertTrue(AbandonedExemptionAttachmentPurger.selectStale(null, MAX_AGE).isEmpty());
    }

    @Test
    public void sqlLitLaTableDesDepotsAvecUneDateEtUnSeulParametre() {
        String query = ExemptionAttachmentStore.STALE_DEPOSITS_QUERY;
        assertTrue(query.contains(".exemption_attachment_deposit"));
        assertTrue(query.contains("created_at IS NOT NULL"));
        assertTrue(query.contains("created_at < now()::timestamp - (? * interval '1 millisecond')"));
        assertEquals(1, query.chars().filter(c -> c == '?').count());
        assertTrue("la sélection ne supprime rien", !query.toUpperCase().contains("DELETE"));
    }
}
