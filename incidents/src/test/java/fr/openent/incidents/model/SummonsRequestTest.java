package fr.openent.incidents.model;

import fr.openent.incidents.enums.SummonsOrigin;
import io.vertx.core.MultiMap;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class SummonsRequestTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 12, 16, 0);

    private static JsonObject body() {
        return new JsonObject().put("student_ids", new JsonArray().add("e1").add("e2").add("e1"))
                .put("date", "2027-01-13T14:30").put("place", " Bureau de la vie scolaire ").put("reason", "Retards répétés");
    }

    private static void refused(JsonObject body, String expected) {
        try {
            SummonsRequest.creation(body, NOW);
            fail("attendu : " + expected);
        } catch (InvalidSummonsException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(expected));
        }
    }

    @Test
    public void creationValide() {
        SummonsRequest request = SummonsRequest.creation(body(), NOW);
        assertEquals(Arrays.asList("e1", "e2"), request.getStudentIds()); // doublon retiré
        assertEquals(LocalDateTime.of(2027, 1, 13, 14, 30), request.getDate());
        assertEquals("Bureau de la vie scolaire", request.getPlace());
        assertNull(request.getOriginType());
    }

    @Test
    public void elevesObligatoires() {
        refused(body().putNull("student_ids"), "au moins un élève");
        refused(body().put("student_ids", new JsonArray()), "au moins un élève");
        refused(body().put("student_ids", "e1"), "au moins un élève");
        refused(body().put("student_ids", new JsonArray().add(12)), "identifiant invalide");
        JsonArray many = new JsonArray();
        for (int i = 0; i <= SummonsRequest.MAX_STUDENTS; i++) many.add("e" + i);
        refused(body().put("student_ids", many), "au plus 200");
    }

    @Test
    public void dateInvalide() {
        refused(body().putNull("date"), "Indiquez la date");
        refused(body().put("date", 20270113), "Indiquez la date");
        for (String date : Arrays.asList("13/01/2027 14:30", "2027-02-30T10:00", "2027-01-13T25:00", "2027-01-13T14:30Z", "2027-01-13")) {
            refused(body().put("date", date), "Format attendu");
        }
    }

    @Test
    public void datePassee() {
        refused(body().put("date", "2027-01-11T18:00"), "déjà passée");
        // Même jour, heure déjà passée : accepté (convocation orale saisie après coup).
        assertNotNull(SummonsRequest.creation(body().put("date", "2027-01-12T08:00"), NOW));
    }

    @Test
    public void lieuEtMotifObligatoiresEtBornes() {
        refused(body().put("place", "  "), "le lieu");
        refused(body().putNull("reason"), "le motif");
        refused(body().put("place", String.join("", Collections.nCopies(256, "x"))), "dépasse 255");
    }

    @Test
    public void origine() {
        assertEquals(SummonsOrigin.LIST, SummonsRequest.creation(body().put("origin_type", "LIST"), NOW).getOriginType());
        refused(body().put("origin_type", "AUTRE"), "origine de la convocation est inconnue");
        refused(body().put("origin_id", "p1"), "identifiant d'origine");
        refused(body().put("origin_type", "PUNISHMENT").put("origin_id", "p1"), "un seul élève");
        JsonObject single = body().put("student_ids", new JsonArray().add("e1")).put("origin_type", "SANCTION").put("origin_id", "p1");
        assertEquals("p1", SummonsRequest.creation(single, NOW).getOriginId());
    }

    @Test
    public void filtresDeListe() {
        MultiMap params = MultiMap.caseInsensitiveMultiMap();
        assertEquals(20, SummonsFilter.from(params).getLimit());
        params.add("start", "2027-01-01").add("end", "2027-01-31").add("state", "PLANNED").add("state", "HONORED").add("page", "2");
        SummonsFilter filter = SummonsFilter.from(params);
        assertEquals(Arrays.asList("PLANNED", "HONORED"), filter.getStates());
        assertEquals(2, filter.getPage());
        for (String[] bad : new String[][]{{"start", "01/01/2027"}, {"end", "2026-12-31"}, {"state", "x"}, {"page", "-1"}, {"page", "a"}, {"limit", "0"}, {"limit", "101"}}) {
            MultiMap wrong = MultiMap.caseInsensitiveMultiMap().add("start", "2027-01-01").set(bad[0], bad[1]);
            try {
                SummonsFilter.from(wrong);
                fail(bad[0] + "=" + bad[1]);
            } catch (InvalidSummonsException e) {
                assertFalse(e.getMessage().isEmpty());
            }
        }
    }
}
