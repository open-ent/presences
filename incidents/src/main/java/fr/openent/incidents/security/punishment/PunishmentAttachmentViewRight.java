package fr.openent.incidents.security.punishment;

import fr.openent.incidents.enums.WorkflowActions;
import fr.openent.incidents.helper.PunishmentAttachmentHelper;
import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.core.constants.Field;
import fr.wseduc.mongodb.MongoDb;
import fr.wseduc.webutils.Either;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.Promise;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonObject;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.mongodb.MongoDbResult;
import org.entcore.common.user.UserInfos;

/**
 * Ouverture du travail joint d'une punition (GET /punishments/:id/attachments/:fileId) : l'élève puni, ses responsables
 * (comme pour les événements de l'élève) ou le personnel qui lit les punitions de l'établissement.
 * Le fichier doit figurer dans CETTE punition : un identifiant de fichier d'une autre punition est refusé.
 */
public class PunishmentAttachmentViewRight implements ResourcesProvider {
    private static final String TABLE = "presences.punishments";

    /** Punition (document Mongo) dont l'identifiant est donné ; échoue si elle n'existe pas. */
    public static Future<JsonObject> findPunishment(String punishmentId) {
        Promise<JsonObject> promise = Promise.promise();
        if (punishmentId == null || punishmentId.isEmpty()) {
            promise.fail("missing punishment id");
            return promise.future();
        }
        MongoDb.getInstance().findOne(TABLE, new JsonObject().put(Field._ID, punishmentId), message -> {
            Either<String, JsonObject> result = MongoDbResult.validResult(message);
            if (result.isLeft() || result.right().getValue().isEmpty()) {
                promise.fail("punishment not found");
            } else {
                promise.complete(result.right().getValue());
            }
        });
        return promise.future();
    }

    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        String fileId = request.params().get("fileId");
        findPunishment(request.params().get(Field.ID))
                .onFailure(error -> handler.handle(false))
                .onSuccess(punishment -> handler.handle(PunishmentAttachmentHelper.canRead(user, punishment, fileId,
                        WorkflowHelper.hasRight(user, WorkflowActions.STUDENT_EVENTS_VIEW.toString()),
                        WorkflowHelper.hasRight(user, WorkflowActions.PUNISHMENTS_VIEW.toString())
                                || WorkflowHelper.hasRight(user, WorkflowActions.SANCTIONS_VIEW.toString()),
                        WorkflowHelper.isSuperAdmin(user))));
    }
}
