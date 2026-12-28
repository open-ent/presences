package fr.openent.incidents.model;

/** Saisie refusée par une règle métier : le message, en français, est renvoyé tel quel à l'écran (HTTP 400). */
public class InvalidPunishmentException extends RuntimeException {
    public InvalidPunishmentException(String message) {
        super(message);
    }
}
