package fr.openent.incidents.helper;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

public class SummonsNotifierTest {
    @Test
    public void destinatairesEleveEtSesResponsablesSeulement() {
        JsonArray relatives = new JsonArray()
                .add(new JsonObject().put("student_id", "e1").put("relative_id", "mere"))
                .add(new JsonObject().put("student_id", "e2").put("relative_id", "autre"))
                .add(new JsonObject().put("student_id", "e1").put("relative_id", "pere"))
                .add(new JsonObject().put("student_id", "e1").put("relative_id", "mere"));
        assertEquals(Arrays.asList("e1", "mere", "pere"), SummonsNotifier.recipients("e1", relatives));
    }

    @Test
    public void contenuSansMotifNiCourriel() {
        JsonObject params = SummonsNotifier.params(new JsonObject().put("date", "2027-01-12T14:30:00").put("place", "Bureau 3")
                .put("student_name", "Robin Mattéo").put("reason", "Confidentiel"));
        assertEquals("12/01/2027", params.getString("day"));
        assertEquals("14:30", params.getString("time"));
        assertTrue(params.getBoolean("disableMailNotification"));
        assertFalse(params.encode().contains("Confidentiel"));
    }
}
