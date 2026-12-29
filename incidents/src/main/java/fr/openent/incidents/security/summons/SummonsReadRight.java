package fr.openent.incidents.security.summons;

import fr.openent.incidents.helper.SummonsAccessHelper;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/** Accusé de lecture : l'élève convoqué ou l'un de ses responsables, pour CETTE convocation. */
public class SummonsReadRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        SummonsResource.authorize(request, summons -> SummonsAccessHelper.canReadAsFamily(user, summons), handler);
    }
}
