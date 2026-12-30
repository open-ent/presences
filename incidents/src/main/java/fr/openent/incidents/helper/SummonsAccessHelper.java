package fr.openent.incidents.helper;

import fr.openent.incidents.enums.WorkflowActions;
import fr.openent.presences.common.helper.WorkflowHelper;
import fr.openent.presences.core.constants.UserType;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;

import java.util.Collections;
import java.util.List;

/**
 * Qui fait quoi sur les convocations, à partir de la seule session (jamais d'un identifiant envoyé par le navigateur).
 * Aucun droit nouveau : gérer = « créer une punition » ou « créer une sanction » ; voir celles des collègues = les deux
 * droits de lecture des punitions et des sanctions, comme la liste des punitions.
 */
public final class SummonsAccessHelper {
    private static final String SEARCH = "presences.search";
    private static final String SEARCH_RESTRICTED = "presences.search.restricted";

    private SummonsAccessHelper() {
    }

    private static boolean isFamily(UserInfos user) {
        return UserType.STUDENT.equals(user.getType()) || UserType.RELATIVE.equals(user.getType());
    }

    /** Personnel habilité de CET établissement. Exemple : droit de punir et rattaché à A → oui pour A, non pour B. */
    public static boolean canManage(UserInfos user, String structureId) {
        return user != null && structureId != null && !isFamily(user)
                && WorkflowHelper.hasStructureStrict(user, structureId)
                && (WorkflowHelper.hasRightStrict(user, WorkflowActions.PUNISHMENT_CREATE.toString())
                || WorkflowHelper.hasRightStrict(user, WorkflowActions.SANCTION_CREATE.toString()));
    }

    /** Voit les convocations de tous les collègues ; sinon, seulement les siennes. */
    public static boolean seesAll(UserInfos user) {
        return WorkflowHelper.hasRightStrict(user, WorkflowActions.PUNISHMENTS_VIEW.toString())
                && WorkflowHelper.hasRightStrict(user, WorkflowActions.SANCTIONS_VIEW.toString());
    }

    /** Modifier ou changer l'état : personnel habilité de l'établissement de la convocation, sur les siennes ou sur toutes. */
    public static boolean canManage(UserInfos user, JsonObject summons) {
        return summons != null && canManage(user, summons.getString("structure_id"))
                && (seesAll(user) || user.getUserId().equals(summons.getString("convener_id")));
    }

    /** Enseignant dont la recherche d'élèves est limitée à ses classes : même limite pour convoquer. */
    public static boolean limitedToOwnClasses(UserInfos user) {
        return UserType.TEACHER.equals(user.getType())
                && !WorkflowHelper.hasRightStrict(user, SEARCH)
                && WorkflowHelper.hasRightStrict(user, SEARCH_RESTRICTED);
    }

    /** Accès à la vue famille : tout élève, ou un responsable qui a le droit de suivi de ses enfants. */
    public static boolean canOpenFamilyView(UserInfos user) {
        if (user == null) return false;
        return UserType.STUDENT.equals(user.getType())
                || (UserType.RELATIVE.equals(user.getType()) && WorkflowHelper.hasRightStrict(user, WorkflowActions.STUDENT_EVENTS_VIEW.toString()));
    }

    /** Élèves dont l'appelant lit les convocations. Exemple : élève A → [A] ; parent de A et B → [A, B] ; enseignant → []. */
    public static List<String> familyStudentIds(UserInfos user) {
        if (!canOpenFamilyView(user)) return Collections.emptyList();
        if (UserType.STUDENT.equals(user.getType())) return Collections.singletonList(user.getUserId());
        return user.getChildrenIds() == null ? Collections.emptyList() : user.getChildrenIds();
    }

    public static boolean canReadAsFamily(UserInfos user, JsonObject summons) {
        return summons != null && familyStudentIds(user).contains(summons.getString("student_id"));
    }
}
