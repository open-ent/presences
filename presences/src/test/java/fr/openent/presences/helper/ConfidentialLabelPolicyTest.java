package fr.openent.presences.helper;

import fr.openent.presences.common.helper.ConfidentialLabelPolicy;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Test;

/** Règle de libellé des motifs confidentiels. Ex. : sans droit de gestion, « Rendez-vous infirmière » → « Motif confidentiel ». */
public class ConfidentialLabelPolicyTest {

    @Test
    public void parDefautMasque() {
        Assert.assertFalse(ConfidentialLabelPolicy.hidden().canSeeConfidentialLabel());
        Assert.assertEquals(ConfidentialLabelPolicy.MASKED_LABEL_KEY, ConfidentialLabelPolicy.hidden().label("Secret", true));
    }

    @Test
    public void motifOrdinaireJamaisModifie() {
        Assert.assertEquals("Maladie", ConfidentialLabelPolicy.hidden().label("Maladie", false));
        Assert.assertEquals("Maladie", ConfidentialLabelPolicy.hidden().label("Maladie", null));
    }

    @Test
    public void avecDroitLibelleReel() {
        Assert.assertEquals("Secret", ConfidentialLabelPolicy.visible().label("Secret", true));
    }

    @Test
    public void texteDeSubstitutionPersonnalise() {
        Assert.assertEquals("Motif confidentiel", ConfidentialLabelPolicy.hidden("Motif confidentiel").label("Secret", true));
    }

    @Test
    public void listeEtObjetImbrique() {
        JsonArray list = new JsonArray().add(new JsonObject().put("label", "Secret").put("confidential", true))
                .add(new JsonObject().put("label", "Maladie").put("confidential", false));
        ConfidentialLabelPolicy.hidden().applyAll(list);
        Assert.assertEquals(ConfidentialLabelPolicy.MASKED_LABEL_KEY, list.getJsonObject(0).getString("label"));
        Assert.assertEquals("Maladie", list.getJsonObject(1).getString("label"));
    }
}
