package fr.openent.incidents.security.summons;

import fr.openent.incidents.helper.SummonsAccessHelper;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/** Modifier ou changer l'état d'une convocation : personnel habilité de l'établissement auquel ELLE appartient. */
public class SummonsManageRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        SummonsResource.authorize(request, summons -> SummonsAccessHelper.canManage(user, summons), handler);
    }
}
