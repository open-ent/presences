package fr.openent.incidents.enums;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** État d'une convocation : prévue, honorée, non honorée, annulée. */
public enum SummonsState {
    PLANNED, HONORED, NOT_HONORED, CANCELLED;

    /** « HONORED » → HONORED ; toute autre valeur (« honored », null) → null. */
    public static SummonsState of(String name) {
        return Arrays.stream(values()).filter(state -> state.name().equals(name)).findFirst().orElse(null);
    }

    /**
     * États depuis lesquels on peut passer à celui-ci. Une annulation est définitive ; une erreur de saisie se corrige.
     * Exemples : HONORED ← PLANNED ou NOT_HONORED ; CANCELLED ← PLANNED seulement ; PLANNED ← HONORED ou NOT_HONORED.
     */
    public List<SummonsState> allowedFrom() {
        switch (this) {
            case PLANNED:
                return Arrays.asList(HONORED, NOT_HONORED);
            case HONORED:
                return Arrays.asList(PLANNED, NOT_HONORED);
            case NOT_HONORED:
                return Arrays.asList(PLANNED, HONORED);
            default:
                return Collections.singletonList(PLANNED);
        }
    }

    public boolean canFollow(SummonsState current) {
        return current != null && allowedFrom().contains(current);
    }

    public static List<String> names(List<SummonsState> states) {
        return states.stream().map(Enum::name).collect(Collectors.toList());
    }
}
