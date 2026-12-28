package fr.openent.presences.security;

import fr.openent.presences.controller.AbsenceController;
import org.entcore.common.user.UserInfos;
import org.junit.Test;

import java.lang.reflect.Method;
import java.util.Collections;

import static org.junit.Assert.*;

/**
 * Contrôle d'établissement de POST /absence (corps lisible une seule fois, donc fait par le contrôleur).
 * Exemple : usager de A avec le droit, corps structure_id = F → refusé.
 */
public class EvenementsAbsenceEtablissementTest {
    private static boolean peut(String structureUsager, boolean droit, String structureCorps) throws Exception {
        UserInfos u = new UserInfos();
        u.setStructures(Collections.singletonList(structureUsager));
        UserInfos.Action a = new UserInfos.Action();
        a.setDisplayName(droit ? "presences.event.create" : "autre");
        u.setAuthorizedActions(Collections.singletonList(a));
        Method m = AbsenceController.class.getDeclaredMethod("peutCreerDans", UserInfos.class, String.class);
        m.setAccessible(true);
        return (Boolean) m.invoke(null, u, structureCorps);
    }
    @Test public void droitEtMemeEtablissement() throws Exception { assertTrue(peut("A", true, "A")); }
    @Test public void droitMaisAutreEtablissement() throws Exception { assertFalse(peut("A", true, "F")); }
    @Test public void sansDroitMemeEtablissement() throws Exception { assertFalse(peut("A", false, "A")); }
    /** Sans session le service de session renvoie un usager null : refus propre au lieu d'une exception sans réponse. */
    @Test public void usagerNullRefuse() throws Exception {
        Method m = AbsenceController.class.getDeclaredMethod("peutCreerDans", UserInfos.class, String.class);
        m.setAccessible(true);
        assertFalse((Boolean) m.invoke(null, null, "A"));
    }
    @Test public void sansEtablissementDansLeCorps() throws Exception { assertFalse(peut("A", true, null)); }
}
