package fr.openent.incidents.model;

import fr.openent.incidents.enums.SummonsOrigin;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Corps validé d'une création ou d'une modification de convocation. Toute valeur absente ou mal formée lève
 * {@link InvalidSummonsException} avec un message explicite.
 */
public final class SummonsRequest {
    public static final int MAX_STUDENTS = 200;
    public static final int MAX_PLACE = 255;
    public static final int MAX_REASON = 2000;
    public static final int MAX_ID = 64;

    // « uuuu » et STRICT : 2027-02-30 est refusé au lieu d'être ramené au 28 février.
    private static final DateTimeFormatter MINUTES = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter SECONDS = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

    private final List<String> studentIds;
    private final LocalDateTime date;
    private final String place;
    private final String reason;
    private final SummonsOrigin originType;
    private final String originId;

    private SummonsRequest(List<String> studentIds, LocalDateTime date, String place, String reason, SummonsOrigin originType, String originId) {
        this.studentIds = studentIds;
        this.date = date;
        this.place = place;
        this.reason = reason;
        this.originType = originType;
        this.originId = originId;
    }

    /** Création : élèves, date, lieu, motif, origine facultative. La date ne peut pas précéder le jour courant. */
    public static SummonsRequest creation(JsonObject body, LocalDateTime now) {
        List<String> students = students(body);
        LocalDateTime date = date(body);
        checkNotPast(date, now);
        SummonsOrigin originType = originType(body);
        String originId = originId(body, originType);
        if (originId != null && originType.isPunishment() && students.size() > 1) {
            throw new InvalidSummonsException("Une punition ou une sanction ne concerne qu'un élève : choisissez un seul élève.");
        }
        return new SummonsRequest(students, date, text(body, "place", "le lieu", MAX_PLACE),
                text(body, "reason", "le motif", MAX_REASON), originType, originId);
    }

    /** Modification : date, lieu et motif seulement (l'élève et l'origine ne changent pas). */
    public static SummonsRequest update(JsonObject body) {
        return new SummonsRequest(Collections.emptyList(), date(body), text(body, "place", "le lieu", MAX_PLACE),
                text(body, "reason", "le motif", MAX_REASON), null, null);
    }

    /** Refuse une date antérieure au jour courant. Exemple : le 12 à 16 h, « le 12 à 8 h » passe, « le 11 » est refusé. */
    public static void checkNotPast(LocalDateTime date, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        if (date.toLocalDate().isBefore(today)) {
            throw new InvalidSummonsException("La date de la convocation est déjà passée.");
        }
    }

    /** Date et heure locales de l'établissement. « 2027-01-12T14:30 » est accepté ; « 12/01/2027 » ou « …T14:30Z » sont refusés. */
    public static LocalDateTime parseDate(String value) {
        for (DateTimeFormatter format : new DateTimeFormatter[]{MINUTES, SECONDS}) {
            try {
                return LocalDateTime.parse(value, format);
            } catch (DateTimeParseException e) {
                // Format suivant.
            }
        }
        throw new InvalidSummonsException("La date et l'heure sont invalides. Format attendu : 2027-01-12T14:30.");
    }

    private static LocalDateTime date(JsonObject body) {
        Object value = body.getValue("date");
        if (!(value instanceof String) || ((String) value).trim().isEmpty()) {
            throw new InvalidSummonsException("Indiquez la date et l'heure de la convocation.");
        }
        return parseDate(((String) value).trim());
    }

    private static List<String> students(JsonObject body) {
        Object value = body.getValue("student_ids");
        if (!(value instanceof JsonArray) || ((JsonArray) value).isEmpty()) {
            throw new InvalidSummonsException("Choisissez au moins un élève.");
        }
        Set<String> ids = new LinkedHashSet<>();
        for (Object id : (JsonArray) value) {
            if (!(id instanceof String) || ((String) id).trim().isEmpty() || ((String) id).length() > MAX_ID) {
                throw new InvalidSummonsException("La liste des élèves contient un identifiant invalide.");
            }
            ids.add(((String) id).trim());
        }
        if (ids.size() > MAX_STUDENTS) {
            throw new InvalidSummonsException("Une convocation accepte au plus " + MAX_STUDENTS + " élèves à la fois.");
        }
        return new ArrayList<>(ids);
    }

    private static String text(JsonObject body, String key, String label, int max) {
        Object value = body.getValue(key);
        if (!(value instanceof String) || ((String) value).trim().isEmpty()) {
            throw new InvalidSummonsException("Indiquez " + label + " de la convocation.");
        }
        String text = ((String) value).trim();
        if (text.length() > max) {
            throw new InvalidSummonsException("Le texte saisi pour " + label + " dépasse " + max + " caractères.");
        }
        return text;
    }

    private static SummonsOrigin originType(JsonObject body) {
        Object value = body.getValue("origin_type");
        if (value == null) return null;
        SummonsOrigin origin = value instanceof String ? SummonsOrigin.of((String) value) : null;
        if (origin == null) throw new InvalidSummonsException("L'origine de la convocation est inconnue.");
        return origin;
    }

    private static String originId(JsonObject body, SummonsOrigin type) {
        Object value = body.getValue("origin_id");
        if (value == null) return null;
        if (type == null || !(value instanceof String) || ((String) value).trim().isEmpty() || ((String) value).length() > MAX_ID) {
            throw new InvalidSummonsException("L'identifiant d'origine de la convocation est invalide.");
        }
        return ((String) value).trim();
    }

    public List<String> getStudentIds() {
        return studentIds;
    }

    public LocalDateTime getDate() {
        return date;
    }

    public String getPlace() {
        return place;
    }

    public String getReason() {
        return reason;
    }

    public SummonsOrigin getOriginType() {
        return originType;
    }

    public String getOriginId() {
        return originId;
    }
}
