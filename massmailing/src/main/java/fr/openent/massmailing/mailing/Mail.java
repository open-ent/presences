package fr.openent.massmailing.mailing;

import fr.openent.massmailing.Massmailing;
import fr.openent.massmailing.enums.MailingType;
import fr.openent.massmailing.enums.MassmailingType;
import fr.openent.presences.common.helper.FutureHelper;
import fr.openent.presences.common.helper.NotificationEmailHelper;
import fr.wseduc.webutils.Either;
import fr.wseduc.webutils.I18n;
import fr.wseduc.webutils.email.EmailSender;
import fr.wseduc.webutils.http.Renders;
import io.vertx.core.CompositeFuture;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.Promise;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonObject;

import java.util.ArrayList;
import java.util.List;

public class Mail extends MassMailingProcessor {
    private EmailSender emailSender = Massmailing.emailSender;
    /** Adresse publique de l'ENT, celle de la requête d'envoi : le logo du bandeau s'y charge. */
    private String baseUrl = "";

    public Mail(String structure, Template template, Boolean massmailed,
                List<MassmailingType> massmailingTypeList, List<Integer> reasons, List<Integer> punishmentsTypes,
                List<Integer> sanctionsTypes, String start, String end,
                Boolean noReason, boolean isMultiple, JsonObject students) {
        super(MailingType.MAIL, structure, template, massmailed, massmailingTypeList, reasons, punishmentsTypes, sanctionsTypes,
                start, end, noReason,  isMultiple, students);
    }

    @Override
    public void massmail(HttpServerRequest request, Handler<Either<String, Boolean>> handler) {
        if (request != null) {
            baseUrl = Renders.getScheme(request) + "://" + Renders.getHost(request);
        }
        super.process(event -> {
            if (event.isLeft()) {
                String errorMessage = "[Massmailing@Mail] Failed to process mailing";
                LOGGER.error(String.format("%s %s", errorMessage, event.left().getValue()));
                handler.handle(new Either.Left<>(errorMessage));
                return;
            }

            List<JsonObject> mails = event.right().getValue();

            // Bascule par établissement (dashboard) : si MASSMAILING est explicitement désactivé,
            // on n'envoie aucun e-mail aux responsables. Absence de configuration = comportement historique.
            fr.openent.presences.common.helper.NotificationSettingsReader
                    .read(getStructure(), "MASSMAILING")
                    .onComplete(settingEvent -> {
                        JsonObject setting = settingEvent.succeeded() ? settingEvent.result() : null;
                        if (setting != null && Boolean.FALSE.equals(setting.getBoolean("enabled"))) {
                            LOGGER.info("[Massmailing@Mail] Envoi désactivé pour la structure " + getStructure());
                            handler.handle(new Either.Right<>(true));
                            return;
                        }

                        List<Future<JsonObject>> futures = new ArrayList<>();
                        for (JsonObject mail : mails) {
                            Promise<JsonObject> promise = Promise.promise();
                            futures.add(promise.future());
                            send(mail, FutureHelper.handlerEitherPromise(promise));
                        }

                        Future.join(futures).onComplete(asyncEvent -> {
                            if (asyncEvent.failed()) {
                                String message = "[Massmailing@Mail::send] Failed to send mails";
                                LOGGER.error(String.format("%s %s", message, asyncEvent.cause().getMessage()));
                                handler.handle(new Either.Left<>(message));
                            } else handler.handle(new Either.Right<>(asyncEvent.succeeded()));
                        });
                    });
        });
    }

    void send(JsonObject mail, Handler<Either<String, JsonObject>> handler) {
        String contact = mail.getString("contact");
        String message = mail.getString("message");
        String subject = I18n.getInstance().translate("massmailing.mail.subject", getTemplate().getDomain(), getTemplate().getLocale(), mail.getString("studentDisplayName").toUpperCase());
        // Objet et corps : modèle de courrier de l'établissement. Habillage (logo, couleur, signature,
        // pied de page) : gabarit presences-massmailing, réglé dans le dashboard comme les autres e-mails.
        NotificationEmailHelper.render(baseUrl, NotificationEmailHelper.MASSMAILING, getStructure(), null,
                        message, subject, subject)
                .onComplete(rendered -> {
                    String themedMessage = rendered.succeeded() ? rendered.result().html : message;
                    // Expéditeur « Établissement – ENT » : le message est celui de l'établissement.
                    String from = rendered.succeeded() ? rendered.result().from(emailSender) : null;
                    emailSender.sendEmail(null, contact, from, null, null, subject, themedMessage, null, false, event -> {
                        if (event.failed()) {
                            String errorMessage = "[Massmailing@Mail] Failed to send mail";
                            //TODO Réaliser une sauvegarde
                            LOGGER.error(String.format("%s %s %s", errorMessage, event.cause().getMessage(), mail));
                            handler.handle(new Either.Left<>(errorMessage));
                            return;
                        }

                        saveMassmailing(mail, handler);
                    });
                });
    }
}
