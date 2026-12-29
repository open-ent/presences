package fr.openent.massmailing.service;

import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

/**
 * Envoi par e-mail du bulletin périodique (module Compétences) aux responsables légaux, par le
 * circuit d'envoi du publipostage : même habillage, même expéditeur, même journal.
 */
public interface BulletinMailService {

    /**
     * Envoie chaque bulletin, en pièce jointe, à chaque responsable joignable de l'élève.
     *
     * @param request {@code structure}, {@code author} ({@code id}, {@code name}), {@code period}
     *                (libellé de la période), {@code domain}, {@code locale}, {@code baseUrl},
     *                {@code bulletins} (liste de {@code student_id}, {@code file_name}, {@code content} en base64, et
     *                {@code relative_external_id} si le bulletin est adressé à un seul responsable)
     * @return compte rendu : {@code disabled}, {@code sent} (élève, adresses), {@code withoutContact}
     * (élèves sans responsable joignable), {@code failed} (élève, adresse),
     * {@code notAddressed} (responsables joignables dont aucun bulletin n'est commun ni à leur nom)
     */
    Future<JsonObject> send(JsonObject request);
}
