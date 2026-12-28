package fr.openent.incidents.model.punishmentCategory;

import fr.openent.incidents.helper.PunishmentAttachmentHelper;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.io.IOException;
import java.util.Arrays;

public class DutyCategory extends PunishmentCategory {
    private String delay_at;
    private String instruction;
    /** Travail joint au devoir supplémentaire (jusqu'à 3 fichiers). Exemple : [{id, name: "exercices.pdf", content_type, size}]. */
    private JsonArray attachments;

    public DutyCategory() {
        fillables.put("delay_at", Arrays.asList("CREATE", "UPDATE"));
        fillables.put("instruction", Arrays.asList("CREATE", "UPDATE"));
        fillables.put(PunishmentAttachmentHelper.ATTACHMENTS, Arrays.asList("CREATE", "UPDATE"));
    }

    /** Le modèle sait lire un objet JSON mais pas un tableau JSON : on le reconstruit, en ne gardant que les propriétés connues. */
    @Override
    public Object mapper(Object value, Class<?> type) throws IOException {
        if (JsonArray.class.equals(type)) {
            if (value instanceof JsonArray) return PunishmentAttachmentHelper.sanitize((JsonArray) value);
            if (value instanceof java.util.List) return PunishmentAttachmentHelper.sanitize(new JsonArray((java.util.List<?>) value));
            return null;
        }
        return super.mapper(value, type);
    }

    /** Sans pièce jointe, le champ n'est pas écrit : un devoir sans fichier garde exactement ses champs d'avant. */
    @Override
    public JsonObject toJsonObject() {
        JsonObject result = super.toJsonObject();
        if (attachments == null || attachments.isEmpty()) result.remove(PunishmentAttachmentHelper.ATTACHMENTS);
        return result;
    }

    /** Fichiers joints déclarés (null si aucun). */
    public JsonArray attachments() {
        return attachments;
    }

    /** Message (en français) si les fichiers joints sont refusés, null sinon. Exemple : 4 fichiers -> refusé. */
    public String attachmentsError() {
        return PunishmentAttachmentHelper.error(attachments);
    }

    @Override
    public void formatDates() {
        if (delay_at != null) {
            delay_at = delay_at.replace("/", "-");
        }
    }

    @Override
    public String getLabel() {
        return PunishmentCategory.DUTY;
    }
}
