package fr.openent.presences.helper;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Données de la feuille d'appel imprimable d'un cours (gabarit pdf/register-sheet.xhtml).
 * Fonctions pures, sans accès base : le registre est celui renvoyé par RegisterService.get.
 */
public final class RegisterSheetHelper {

    /** Types d'événement du registre (EventTypeEnum). */
    private static final int ABSENCE = 1;
    private static final int LATENESS = 2;
    private static final int REMARK = 4;

    private static final Pattern DATE_TIME = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})[ T](\\d{2}):(\\d{2})");

    private RegisterSheetHelper() {
    }

    /**
     * Construit les données du gabarit.
     * Exemple : un cours « 2026-10-22 08:00:00 » → « 09:00:00 » donne date « 22/10/2026 », horaire « 08:00 - 09:00 ».
     * La feuille reflète l'état courant : vierge avant l'appel, cases cochées après.
     *
     * @param register    registre complet (élèves, groupes, enseignants, dates)
     * @param subjectName libellé de la matière (peut être vide)
     */
    public static JsonObject buildData(JsonObject register, String subjectName) {
        String start = register.getString("start_date", "");
        String end = register.getString("end_date", "");

        List<JsonObject> students = new ArrayList<>();
        for (Object o : register.getJsonArray("students", new JsonArray())) {
            students.add((JsonObject) o);
        }
        // Ordre alphabétique sans tenir compte des accents ni de la casse : « Émile » avant « Zoé ».
        students.sort(Comparator.comparing(s -> sortKey(s.getString("name", ""))));

        // Appel saisi = registre « en cours » (2) ou « terminé » (3) ; « à faire » (1) = feuille vierge.
        Integer state = register.getInteger("state_id");
        boolean called = state != null && state >= 2;
        JsonArray rows = new JsonArray();
        int index = 1;
        for (JsonObject student : students) {
            rows.add(studentRow(index++, student, called));
        }

        return new JsonObject()
                .put("groups", join(groupNames(register, students)))
                .put("subject", escape(subjectName == null ? "" : subjectName))
                .put("teachers", join(names(register.getJsonArray("teachers", new JsonArray()), "displayName")))
                .put("date", dateOf(start))
                .put("schedule", timeOf(start) + " - " + timeOf(end))
                .put("studentCount", rows.size())
                .put("students", rows);
    }

    private static JsonObject studentRow(int index, JsonObject student, boolean called) {
        boolean absent = false;
        boolean late = false;
        String remark = "";
        for (Object o : student.getJsonArray("events", new JsonArray())) {
            JsonObject event = (JsonObject) o;
            Integer type = event.getInteger("type_id");
            if (type == null) continue;
            if (type == ABSENCE) absent = true;
            if (type == LATENESS) late = true;
            if (type == REMARK && event.getString("comment") != null) remark = event.getString("comment");
        }
        boolean exempted = isExempted(student);
        // « Présent » n'est coché qu'une fois l'appel saisi ; un dispensé n'est ni présent ni absent : cases vides.
        boolean present = called && !absent && !exempted;
        return new JsonObject()
                .put("index", index)
                .put("name", escape(student.getString("name", "")))
                .put("group", escape(student.getString("group_name", "")))
                .put("present", present ? "X" : "")
                .put("absent", absent ? "X" : "")
                .put("late", late ? "X" : "")
                .put("exempted", exempted)
                .put("remark", escape(remark));
    }

    /** Dispensé = dispense déclarée pour le cours et sans présence obligatoire (attendance différent de true). */
    static boolean isExempted(JsonObject student) {
        if (!Boolean.TRUE.equals(student.getBoolean("exempted"))) return false;
        for (Object o : student.getJsonArray("exemptions", new JsonArray())) {
            if (!Boolean.TRUE.equals(((JsonObject) o).getBoolean("attendance"))) return true;
        }
        return false;
    }

    /**
     * Noms des classes/groupes. Le registre ne porte que les identifiants des groupes (table sans nom) :
     * à défaut de nom dans « groups », on prend les noms de groupe portés par les élèves (ex. « 6A »).
     */
    private static List<String> groupNames(JsonObject register, List<JsonObject> students) {
        List<String> result = names(register.getJsonArray("groups", new JsonArray()), "name");
        if (!result.isEmpty()) return result;
        java.util.TreeSet<String> fromStudents = new java.util.TreeSet<>();
        for (JsonObject student : students) {
            String name = student.getString("group_name");
            if (name != null && !name.isEmpty()) fromStudents.add(name);
        }
        return new ArrayList<>(fromStudents);
    }

    private static List<String> names(JsonArray array, String key) {
        List<String> result = new ArrayList<>();
        for (Object o : array) {
            if (o instanceof JsonObject && ((JsonObject) o).getString(key) != null) {
                result.add(((JsonObject) o).getString(key));
            }
        }
        return result;
    }

    private static String join(List<String> values) {
        return values.stream().map(RegisterSheetHelper::escape).collect(Collectors.joining(", "));
    }

    /** « 2026-10-22 08:00:00 » → « 22/10/2026 » ; la valeur d'origine si illisible. */
    static String dateOf(String value) {
        Matcher m = DATE_TIME.matcher(value == null ? "" : value);
        return m.find() ? m.group(3) + "/" + m.group(2) + "/" + m.group(1) : escape(value);
    }

    /** « 2026-10-22T08:00:00.000 » → « 08:00 » ; vide si illisible. */
    static String timeOf(String value) {
        Matcher m = DATE_TIME.matcher(value == null ? "" : value);
        return m.find() ? m.group(4) + ":" + m.group(5) : "";
    }

    static String sortKey(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }

    /** Le gabarit n'échappe pas le HTML : « A&B <x> » → « A&amp;B &lt;x&gt; ». */
    static String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
