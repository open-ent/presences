package fr.openent.incidents.enums;

import org.junit.Test;

import static fr.openent.incidents.enums.SummonsState.*;
import static org.junit.Assert.*;

public class SummonsStateTest {
    @Test
    public void transitions() {
        assertTrue(HONORED.canFollow(PLANNED));
        assertTrue(NOT_HONORED.canFollow(PLANNED));
        assertTrue(CANCELLED.canFollow(PLANNED));
        // Correction d'une erreur de saisie
        assertTrue(HONORED.canFollow(NOT_HONORED));
        assertTrue(PLANNED.canFollow(HONORED));
        // Une convocation honorée ne s'annule pas, une annulation est définitive
        assertFalse(CANCELLED.canFollow(HONORED));
        for (SummonsState target : values()) {
            assertFalse(target.canFollow(CANCELLED));
            assertFalse(target.canFollow(target));
            assertFalse(target.canFollow(null));
        }
    }

    @Test
    public void lecture() {
        assertEquals(HONORED, SummonsState.of("HONORED"));
        assertNull(SummonsState.of("honored"));
        assertNull(SummonsState.of(null));
    }
}
