package fr.openent.incidents.enums;

import java.util.Arrays;

/** D'où vient la convocation : absence, punition, sanction, dossier de l'élève, liste d'élèves. */
public enum SummonsOrigin {
    ABSENCE, PUNISHMENT, SANCTION, RECORD, LIST;

    public static SummonsOrigin of(String name) {
        return Arrays.stream(values()).filter(origin -> origin.name().equals(name)).findFirst().orElse(null);
    }

    /** Punition ou sanction : l'identifiant d'origine désigne un document vérifiable par ce module. */
    public boolean isPunishment() {
        return this == PUNISHMENT || this == SANCTION;
    }
}
