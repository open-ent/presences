package fr.openent.incidents.security.summons;

import fr.openent.incidents.helper.SummonsAccessHelper;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/** Vue famille (/summons/view et /summons/mine) : élève, ou responsable qui a le droit de suivi de ses enfants. */
public class SummonsFamilyViewRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        handler.handle(SummonsAccessHelper.canOpenFamilyView(user));
    }
}
