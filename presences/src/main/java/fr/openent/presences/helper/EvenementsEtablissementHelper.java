package fr.openent.presences.helper;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.service.EventService;
import fr.wseduc.webutils.http.Renders;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.user.UserInfos;
import org.entcore.common.user.UserUtils;

import java.util.List;

/**
 * Cloisonnement des écritures sur des évènements désignés par identifiant : l'évènement n'a pas d'établissement propre, il se
 * déduit de son registre (event.register_id → register.structure_id). Exemple : usager de A, évènement 7 du registre de F →
 * refus (401) ; super-administrateur → accepté sans requête.
 */
public final class EvenementsEtablissementHelper {
    private EvenementsEtablissementHelper() { }

    /** Vrai si l'usager peut écrire sur tous ces évènements (usager null refusé ; super-administrateur : sans limite). */
    public static Future<Boolean> autorise(UserInfos user, List<Long> eventIds, EventService eventService) {
        if (user == null) {
            return Future.succeededFuture(false);
        }
        List<String> structures = WorkflowHelper.isSuperAdmin(user) ? null
                : (user.getStructures() == null ? java.util.Collections.<String>emptyList() : user.getStructures());
        return eventService.evenementsDansEtablissements(eventIds, structures);
    }

    /** Charge l'usager, contrôle le périmètre puis appelle suite ; sinon répond 401 (échec du contrôle : 500). */
    public static void controler(EventBus eb, EventService eventService, HttpServerRequest request, List<Long> eventIds,
                                 Handler<UserInfos> suite) {
        UserUtils.getUserInfos(eb, request, user -> autorise(user, eventIds, eventService)
                .onSuccess(ok -> {
                    if (Boolean.TRUE.equals(ok)) {
                        suite.handle(user);
                    } else {
                        Renders.unauthorized(request, "presences.event.not.in.structure");
                    }
                })
                .onFailure(err -> Renders.renderError(request)));
    }
}
