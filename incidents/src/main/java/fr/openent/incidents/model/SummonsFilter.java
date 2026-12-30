package fr.openent.incidents.model;

import fr.openent.incidents.enums.SummonsState;
import io.vertx.core.MultiMap;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.stream.Collectors;

/** Critères de la liste, lus dans l'adresse. Exemple : ?start=2027-01-01&end=2027-01-31&state=PLANNED&student_id=abc&page=0. */
public final class SummonsFilter {
    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;
    private static final int MAX_PAGE = 1_000_000;

    private final LocalDate start;
    private final LocalDate end;
    private final List<String> states;
    private final List<String> studentIds;
    private final int page;
    private final int limit;

    private SummonsFilter(LocalDate start, LocalDate end, List<String> states, List<String> studentIds, int page, int limit) {
        this.start = start;
        this.end = end;
        this.states = states;
        this.studentIds = studentIds;
        this.page = page;
        this.limit = limit;
    }

    public static SummonsFilter from(MultiMap params) {
        LocalDate start = day(params.get("start"), "de début");
        LocalDate end = day(params.get("end"), "de fin");
        if (start != null && end != null && end.isBefore(start)) {
            throw new InvalidSummonsException("La date de fin précède la date de début.");
        }
        List<String> states = params.getAll("state");
        if (states.stream().anyMatch(state -> SummonsState.of(state) == null)) {
            throw new InvalidSummonsException("L'état demandé est inconnu.");
        }
        List<String> students = params.getAll("student_id").stream().filter(id -> !id.trim().isEmpty()).distinct().collect(Collectors.toList());
        return new SummonsFilter(start, end, states, students,
                number(params.get("page"), 0, 0, MAX_PAGE, "Le numéro de page"),
                number(params.get("limit"), DEFAULT_LIMIT, 1, MAX_LIMIT, "Le nombre de lignes par page"));
    }

    private static LocalDate day(String value, String label) {
        if (value == null || value.isEmpty()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new InvalidSummonsException("La date " + label + " est invalide. Format attendu : 2027-01-12.");
        }
    }

    private static int number(String value, int byDefault, int min, int max, String label) {
        if (value == null || value.isEmpty()) return byDefault;
        try {
            int number = Integer.parseInt(value);
            if (number >= min && number <= max) return number;
        } catch (NumberFormatException e) {
            // Refus commun aux deux cas (texte, hors bornes).
        }
        throw new InvalidSummonsException(label + " doit être un nombre entier entre " + min + " et " + max + ".");
    }

    public LocalDate getStart() {
        return start;
    }

    public LocalDate getEnd() {
        return end;
    }

    public List<String> getStates() {
        return states;
    }

    public List<String> getStudentIds() {
        return studentIds;
    }

    public int getPage() {
        return page;
    }

    public int getLimit() {
        return limit;
    }
}
