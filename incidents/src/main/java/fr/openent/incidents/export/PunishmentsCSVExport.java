package fr.openent.incidents.export;

import fr.openent.presences.common.helper.CSVExport;
import fr.openent.presences.common.helper.DateHelper;
import fr.wseduc.webutils.I18n;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import java.text.ParseException;
import java.util.*;

public class PunishmentsCSVExport extends CSVExport {
    private final JsonArray punishments;
    private final String locale;
    private final String domain;

    public PunishmentsCSVExport(JsonArray punishments, String domain, String locale) {
        super();
        this.punishments = sort(punishments);
        this.domain = domain;
        this.locale = locale;
        String date = DateHelper.getDateString(new Date(), DateHelper.MONGO_FORMAT);
        this.filename = String.format("%s - %s.csv", "export_punitions", date);
    }

    @Override
    public void generate() {
        for (int i = 0; i < this.punishments.size(); i++) {
            try {
                JsonObject punishment = this.punishments.getJsonObject(i);
                this.value.append(getLine(punishment));
            } catch (ParseException e) {
                LOGGER.error("[Incidents@PunishmentsCSVExport] Failed to parse line. Skipped", e);
            }
        }
    }

    private String getLine(JsonObject punishment) throws ParseException {
        JsonObject fields = punishment.getJsonObject("fields", new JsonObject());

        JsonObject student = punishment.getJsonObject("student");
        Integer punishmentCategoryId = punishment.getJsonObject("type").getInteger("punishment_category_id");

        String line = student.getString("lastName") + SEPARATOR;
        line += student.getString("firstName") + SEPARATOR;
        line += SPACE + student.getString("className") + SEPARATOR;
        line += punishment.getJsonObject("type").getString("label") + SEPARATOR;

        String startAt = fields.getString("start_at");
        String endAt = fields.getString("end_at");

        // Dates fields + time slots
        switch (punishmentCategoryId) {

            case 4: //EXCLUSION
                if (startAt != null && endAt != null) {
                    line += DateHelper.getDateString(startAt, DateHelper.MONGO_FORMAT, DateHelper.DAY_MONTH_YEAR) + SEPARATOR;
                    line += DateHelper.getDateString(endAt, DateHelper.MONGO_FORMAT, DateHelper.DAY_MONTH_YEAR) + SEPARATOR;
                } else {
                    line += " " + SEPARATOR;
                    line += " " + SEPARATOR;
                }
                line += " " + SEPARATOR;
                break;
            case 2: // DETENTION
                if (startAt != null && endAt != null) {
                    line += DateHelper.getDateString(fields.getString("start_at"), DateHelper.MONGO_FORMAT, DateHelper.DAY_MONTH_YEAR) + SEPARATOR;
                    line += " " + SEPARATOR;
                    line += DateHelper.getTimeString(fields.getString("start_at"), DateHelper.MONGO_FORMAT) + " - " +
                            DateHelper.getTimeString(fields.getString("end_at"), DateHelper.MONGO_FORMAT) + SEPARATOR;
                } else {
                    line += " " + SEPARATOR;
                    line += " " + SEPARATOR;
                    line += " " + SEPARATOR;
                }
                break;
            default:
                line += DateHelper.getDateString(punishment.getString("created_at"), DateHelper.MONGO_FORMAT, DateHelper.DAY_MONTH_YEAR) + SEPARATOR;
                line += " " + SEPARATOR;
                line += " " + SEPARATOR;
                break;
        }

        // Colonne « Sursis » : présente pour TOUTES les catégories (colonnes fixes), vide hors exclusion.
        // Exemples : exclusion avec 3 jours de sursis -> « Oui (3 jours) » ; sans sursis -> « Non » ; retenue -> vide.
        line += getSuspension(punishmentCategoryId, fields) + SEPARATOR;

        if (punishment.getString("description") == null) {
            line += " " + SEPARATOR;
        } else {
            line += punishment.getString("description").replaceAll("\\s+",  " ").trim() + SEPARATOR;
        }
        line += punishment.getJsonObject("owner").getString("displayName") + SEPARATOR;
        line += getProcessed(punishment.getBoolean("processed")) + SEPARATOR;
        line += getAcknowledgement(punishment) + SEPARATOR;
        return line + EOL;
    }

    /**
     * Colonne « Accusé de réception » : date, nom de la personne, et mention « au nom de la famille » si le personnel
     * l'a saisi. Vide si la punition n'a pas été accusée.
     * Exemples : « 12/03/2026 08:05 - Jeanne Martin » (accusé par la famille) ;
     * « 12/03/2026 08:05 - Paul Durand (au nom de la famille) » (saisi par la vie scolaire).
     */
    private String getAcknowledgement(JsonObject punishment) {
        String at = punishment.getString("acknowledged_at");
        if (at == null) return " ";
        String result = DateHelper.getDateString(at, DateHelper.MONGO_FORMAT, "dd/MM/yyyy HH:mm");
        String name = punishment.getString("acknowledged_by_name");
        if (name != null && !name.trim().isEmpty()) result += " - " + name.trim();
        if (Boolean.TRUE.equals(punishment.getBoolean("acknowledged_on_behalf"))) {
            result += " (" + I18n.getInstance().translate("incidents.punishments.csv.acknowledged.on.behalf", domain, locale) + ")";
        }
        return result;
    }

    private String getSuspension(Integer punishmentCategoryId, JsonObject fields) {
        if (punishmentCategoryId == null || punishmentCategoryId != 4) return " ";
        if (!Boolean.TRUE.equals(fields.getBoolean("suspended"))) {
            return I18n.getInstance().translate("incidents.punishments.csv.suspended.no", domain, locale);
        }
        Integer days = fields.getInteger("suspended_days");
        String yes = I18n.getInstance().translate("incidents.punishments.csv.suspended.yes", domain, locale);
        return days == null ? yes : yes + " (" + days + " " +
                I18n.getInstance().translate("incidents.punishments.csv.suspended.days", domain, locale) + ")";
    }

    private String getProcessed(boolean processed) {
        if (processed) {
            return I18n.getInstance().translate("incidents.punishments.csv.header.processed.done",
                    domain, locale);
        } else {
            return I18n.getInstance().translate("incidents.punishments.csv.header.processed.undone",
                    domain, locale);
        }
    }

    private JsonArray sort(JsonArray punishments) {
        List<JsonObject> list = punishments.getList();
        Collections.sort(list, (o1, o2) -> o1.getJsonObject("student").getString("name").compareToIgnoreCase(o2.getJsonObject("student").getString("name")));
        return new JsonArray(list);
    }
}
