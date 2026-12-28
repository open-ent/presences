package fr.openent.presences.security;

import fr.openent.presences.service.impl.DefaultEventService;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

/**
 * Requête GET /events/:id/actions : l'évènement doit appartenir à un établissement de l'usager (via son registre).
 * Exemple : usager de A, évènement du registre de F → la requête porte « r.structure_id IN (?) » avec « A ».
 */
public class EvenementsActionsRequeteTest {
    @Test public void limiteAuxEtablissementsDeLUsager() {
        JsonObject st = DefaultEventService.actionsStatement(7, Arrays.asList("A", "B"));
        String q = st.getString("statement");
        assertTrue(q, q.contains(".register as r"));
        assertTrue(q, q.replace(" ", "").contains("r.structure_idIN(?,?)"));
        assertEquals(Arrays.asList(7L, "A", "B"), st.getJsonArray("values").getList());
    }
    @Test public void sansEtablissementAucuneLigne() {
        assertTrue(DefaultEventService.actionsStatement(7, Collections.emptyList()).getString("statement").contains("AND FALSE"));
    }
    @Test public void superAdminSansLimite() {
        JsonObject st = DefaultEventService.actionsStatement(7, null);
        assertFalse(st.getString("statement").contains("structure_id"));
        assertEquals(1, st.getJsonArray("values").size());
    }
}
