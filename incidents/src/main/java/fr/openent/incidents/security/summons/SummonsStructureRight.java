package fr.openent.incidents.security.summons;

import fr.openent.incidents.helper.SummonsAccessHelper;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

import java.util.List;

/** Lister et créer (/structures/:structureId/summons) : personnel habilité de l'établissement de l'adresse. */
public class SummonsStructureRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        // Exemple : /structures/A/summons?structureId=B donne deux valeurs ; elles doivent toutes être autorisées.
        List<String> structures = request.params().getAll("structureId");
        handler.handle(!structures.isEmpty() && structures.stream().allMatch(id -> SummonsAccessHelper.canManage(user, id)));
    }
}
