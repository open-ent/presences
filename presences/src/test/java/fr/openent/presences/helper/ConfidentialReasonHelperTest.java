package fr.openent.presences.helper;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

public class ConfidentialReasonHelperTest {

    private static JsonObject reason(int id, Boolean confidential) {
        JsonObject r = new JsonObject().put("id", id).put("label", "Motif " + id);
        if (confidential != null) r.put("confidential", confidential);
        return r;
    }

    @Test
    public void isConfidential_seulementQuandLeDrapeauEstVrai() {
        Assert.assertTrue(ConfidentialReasonHelper.isConfidential(reason(1, true)));
        Assert.assertFalse(ConfidentialReasonHelper.isConfidential(reason(2, false)));
        // Motif d'avant la migration ou ligne partielle : pas de colonne, donc non confidentiel
        Assert.assertFalse(ConfidentialReasonHelper.isConfidential(reason(3, null)));
        Assert.assertFalse(ConfidentialReasonHelper.isConfidential(null));
    }

    @Test
    public void withoutConfidential_retireLesMotifsConfidentielsEtGardeLOrdre() {
        JsonArray reasons = new JsonArray()
                .add(reason(1, false)).add(reason(2, true)).add(reason(3, null)).add(reason(4, true));
        JsonArray kept = ConfidentialReasonHelper.withoutConfidential(reasons);
        Assert.assertEquals(2, kept.size());
        Assert.assertEquals(1, kept.getJsonObject(0).getInteger("id").intValue());
        Assert.assertEquals(3, kept.getJsonObject(1).getInteger("id").intValue());
        // La liste d'origine n'est pas modifiée
        Assert.assertEquals(4, reasons.size());
    }

    @Test
    public void withoutConfidential_listeNulleOuVide() {
        Assert.assertEquals(0, ConfidentialReasonHelper.withoutConfidential(null).size());
        Assert.assertEquals(0, ConfidentialReasonHelper.withoutConfidential(new JsonArray()).size());
    }

    @Test
    public void conditionSql_garde_les_absences_sans_motif() {
        // La jointure sur les motifs est externe : sans motif, la colonne vaut null et « IS NOT TRUE » conserve la ligne
        Assert.assertTrue(ConfidentialReasonHelper.EXCLUDE_CONFIDENTIAL_SQL.contains("reason.confidential IS NOT TRUE"));
    }
}
