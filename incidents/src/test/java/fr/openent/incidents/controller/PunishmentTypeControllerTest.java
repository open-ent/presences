package fr.openent.incidents.controller;

import fr.openent.presences.core.constants.Field;
import io.vertx.core.http.HttpServerRequest;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class PunishmentTypeControllerTest {

    private static String lire(String structureId, String structure_id) {
        HttpServerRequest request = mock(HttpServerRequest.class);
        when(request.getParam(Field.STRUCTUREID)).thenReturn(structureId);
        when(request.getParam(Field.STRUCTURE_ID)).thenReturn(structure_id);
        return PunishmentTypeController.structureDemandee(request);
    }

    // Front React : GET /incidents/punishments/type?structureId=A (400 avant correction)
    @Test public void structureIdSeulAccepte() { assertEquals("A", lire("A", null)); }
    // Front Angular : ?structure_id=A
    @Test public void structureUnderscoreIdSeulAccepte() { assertEquals("A", lire(null, "A")); }
    @Test public void lesDeuxIdentiquesAcceptes() { assertEquals("A", lire("A", "A")); }
    // ?structureId=A&structure_id=B : ambigu, refusé (même règle que le filtre de droit)
    @Test public void lesDeuxDivergentsRefuses() { assertNull(lire("A", "B")); }
    @Test public void aucunRefuse() { assertNull(lire(null, null)); }
    @Test public void videRefuse() { assertNull(lire("", "")); }
}
