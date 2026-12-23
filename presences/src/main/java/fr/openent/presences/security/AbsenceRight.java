package fr.openent.presences.security;

import fr.openent.presences.common.security.StructureParam;
import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.core.constants.*;
import fr.openent.presences.enums.WorkflowActions;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

public class AbsenceRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        // Les routes et le front envoient « structureId » (chemin ou requête), l'ancien code lisait « structure » seul.
        String structure = StructureParam.resolve(request.getParam(Field.STRUCTUREID), request.getParam(Field.STRUCTURE));
        // Le super-admin plateforme n'est pas forcément rattaché (user.getStructures()) à
        // l'établissement consulté ; sans ce contournement, le dashboard Pilotage lui est
        // inaccessible pour tout établissement hors de son propre rattachement.
        // IDOR corrigé : la précédence Java (&& avant ||) faisait passer CALENDAR_VIEW/MANAGE_PRESENCE
        // sans jamais vérifier l'appartenance à la structure demandée. Le contrôle de structure doit
        // s'appliquer aux trois droits, pas seulement à ABSENCES_WIDGET.
        handler.handle(user.isADMC()
                || (fr.openent.presences.common.helper.WorkflowHelper.hasStructureStrict(user, structure)
                    && (WorkflowHelper.hasRightStrict(user, WorkflowActions.ABSENCES_WIDGET.toString())
                        || WorkflowHelper.hasRightStrict(user, WorkflowActions.CALENDAR_VIEW.toString())
                        || WorkflowHelper.hasRightStrict(user, WorkflowActions.MANAGE_PRESENCE.toString()))));
    }
}

