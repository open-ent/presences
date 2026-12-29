package fr.openent.incidents.model;

/** Élève ou origine hors du périmètre de l'appelant : le message, en français, est renvoyé avec un statut 403. */
public class ForbiddenSummonsException extends RuntimeException {
    public ForbiddenSummonsException(String message) {
        super(message);
    }
}
