package fr.openent.incidents.helper;

import fr.openent.presences.common.helper.DateHelper;
import fr.openent.presences.core.constants.Field;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Accusé de réception d'une punition (« J'ai pris connaissance ») : règles d'accès et forme de l'enregistrement.
 * L'accusé est écrit à la racine du document de la punition (jamais dans « fields », que la modification remplace) :
 * { acknowledged_at, acknowledged_by, acknowledged_by_name, acknowledged_on_behalf }.
 * Exemple : la mère de l'élève A accuse la punition de A le 12/03 à 08:05 -> acknowledged_on_behalf = false ;
 * la vie scolaire saisit l'accusé au nom de la famille -> acknowledged_on_behalf = true, avec le nom de l'agent.
 */
public final class PunishmentAcknowledgementHelper {
    public static final String ACKNOWLEDGED_AT = "acknowledged_at";
    public static final String ACKNOWLEDGED_BY = "acknowledged_by";
    public static final String ACKNOWLEDGED_BY_NAME = "acknowledged_by_name";
    public static final String ACKNOWLEDGED_ON_BEHALF = "acknowledged_on_behalf";
    public static final String ALREADY = "already";

    private PunishmentAcknowledgementHelper() {
    }

    /**
     * Qui peut accuser réception pour la famille : l'élève puni (sans condition de droit) ou l'un de ses responsables
     * (avec le droit « famille »). Un autre élève, ou le responsable d'un autre élève, est refusé.
     * Exemple : parent de A, punition de A -> oui ; même parent, punition de B -> non.
     */
    public static boolean canAcknowledgeAsFamily(UserInfos user, JsonObject punishment, boolean familyRight) {
        if (user == null || punishment == null) return false;
        String studentId = punishment.getString(Field.STUDENT_ID);
        if (studentId == null) return false;
        if (studentId.equals(user.getUserId())) return true;
        List<String> children = user.getChildrenIds() == null ? new ArrayList<>() : user.getChildrenIds();
        return familyRight && children.contains(studentId);
    }

    /**
     * Qui peut saisir l'accusé au nom de la famille : le personnel qui détient le droit de saisie d'accusé ET rattaché à
     * l'établissement de la punition (ou le super-administrateur).
     */
    public static boolean canAcknowledgeAsStaff(UserInfos user, JsonObject punishment, boolean staffRight, boolean superAdmin) {
        if (user == null || punishment == null) return false;
        if (superAdmin) return true;
        String structureId = punishment.getString(Field.STRUCTURE_ID);
        return staffRight && structureId != null && user.getStructures() != null && user.getStructures().contains(structureId);
    }

    /** Enregistrement d'accusé à poser sur la punition (date au format Mongo du module, heure du serveur). */
    public static JsonObject build(UserInfos user, boolean onBehalf, Date now) {
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return new JsonObject()
                .put(ACKNOWLEDGED_AT, DateHelper.getMongoSimpleDateFormat().format(now))
                .put(ACKNOWLEDGED_BY, user.getUserId())
                .put(ACKNOWLEDGED_BY_NAME, name)
                .put(ACKNOWLEDGED_ON_BEHALF, onBehalf);
    }

    /** Accusé déjà présent sur le document de la punition (vide si la punition n'a pas encore été accusée). */
    public static JsonObject existing(JsonObject punishment) {
        JsonObject ack = new JsonObject();
        if (punishment == null || punishment.getString(ACKNOWLEDGED_AT) == null) return ack;
        for (String key : new String[]{ACKNOWLEDGED_AT, ACKNOWLEDGED_BY, ACKNOWLEDGED_BY_NAME, ACKNOWLEDGED_ON_BEHALF}) {
            if (punishment.getValue(key) != null) ack.put(key, punishment.getValue(key));
        }
        return ack;
    }

    /** Réponse de la route : l'accusé retenu + « already » (true si un accusé plus ancien a été conservé). */
    public static JsonObject response(String punishmentId, JsonObject retained, boolean already) {
        return retained.copy().put(Field.ID, punishmentId).put(ALREADY, already);
    }
}
