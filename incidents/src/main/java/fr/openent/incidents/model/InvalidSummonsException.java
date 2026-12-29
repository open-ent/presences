package fr.openent.incidents.model;

/** Demande de convocation refusée : le message, en français, est renvoyé tel quel avec un statut 400. */
public class InvalidSummonsException extends RuntimeException {
    public InvalidSummonsException(String message) {
        super(message);
    }
}
