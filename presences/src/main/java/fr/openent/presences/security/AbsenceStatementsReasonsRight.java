package fr.openent.presences.security;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.core.constants.Field;
import fr.openent.presences.enums.WorkflowActions;
import fr.openent.presences.service.impl.DefaultStatementAbsenceService;
import fr.wseduc.webutils.http.Binding;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpServerRequest;
import org.entcore.common.http.filter.ResourcesProvider;
import org.entcore.common.user.UserInfos;

/**
 * Motifs proposés à une famille qui déclare une absence : réservé au titulaire du droit de déclaration
 * (responsable), pour l'un de SES enfants, et pour l'établissement où cet enfant est inscrit. Un responsable ne
 * lit donc que les motifs des établissements de ses enfants.
 */
public class AbsenceStatementsReasonsRight implements ResourcesProvider {
    @Override
    public void authorize(HttpServerRequest request, Binding binding, UserInfos user, Handler<Boolean> handler) {
        String structureId = request.getParam(Field.STRUCTURE_ID);
        String studentId = request.getParam(Field.STUDENT_ID);
        if (!WorkflowHelper.hasRightStrict(user, WorkflowActions.ABSENCE_STATEMENTS_CREATE.toString())
                || structureId == null || structureId.isEmpty() || studentId == null
                || user.getChildrenIds() == null || !user.getChildrenIds().contains(studentId)) {
            handler.handle(false);
            return;
        }
        new DefaultStatementAbsenceService(null).isStudentInStructure(studentId, structureId)
                .onSuccess(handler::handle)
                .onFailure(err -> handler.handle(false));
    }
}
