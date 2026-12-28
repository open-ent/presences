package fr.openent.incidents.helper;

import fr.openent.presences.core.constants.Field;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Règles du travail joint à une punition « devoir supplémentaire » (champ fields.attachments).
 * Un fichier est décrit par { id, name, content_type, size } ; son contenu est dans le stockage du module.
 */
public final class PunishmentAttachmentHelper {
    public static final String ATTACHMENTS = "attachments";
    public static final String NAME = "name";
    public static final String CONTENT_TYPE = "content_type";
    public static final String SIZE = "size";
    /** Nombre maximum de fichiers par punition. */
    public static final int MAX_FILES = 3;
    /** Taille maximum d'un fichier : 10 Mo. */
    public static final long MAX_SIZE = 10L * 1024 * 1024;

    private PunishmentAttachmentHelper() {
    }

    /**
     * Ne garde que les quatre propriétés connues de chaque fichier (ce que le client envoie d'autre est ignoré) et
     * écarte tout ce qui n'est pas un objet. Exemple : [{id:"a", name:"devoir.pdf", pirate:1}] -> [{id:"a", name:"devoir.pdf"}].
     */
    public static JsonArray sanitize(JsonArray raw) {
        JsonArray clean = new JsonArray();
        if (raw == null) return clean;
        for (Object item : raw) {
            if (!(item instanceof JsonObject)) continue;
            JsonObject source = (JsonObject) item;
            JsonObject file = new JsonObject();
            for (String key : new String[]{Field.ID, NAME, CONTENT_TYPE, SIZE}) {
                if (source.getValue(key) != null) file.put(key, source.getValue(key));
            }
            clean.add(file);
        }
        return clean;
    }

    /**
     * Message (en français, affichable) si la liste est refusée, null si elle est acceptée.
     * Exemples : 3 fichiers de 2 Mo -> accepté ; 4 fichiers -> refusé ; un fichier de 12 Mo -> refusé ; un fichier sans nom -> refusé.
     */
    public static String error(JsonArray attachments) {
        if (attachments == null || attachments.isEmpty()) return null;
        if (attachments.size() > MAX_FILES) {
            return "Une punition accepte au plus " + MAX_FILES + " fichiers joints.";
        }
        for (Object item : attachments) {
            if (!(item instanceof JsonObject)) return "Un fichier joint est mal formé.";
            JsonObject file = (JsonObject) item;
            Object id = file.getValue(Field.ID);
            Object name = file.getValue(NAME);
            if (!(id instanceof String) || ((String) id).trim().isEmpty()
                    || !(name instanceof String) || ((String) name).trim().isEmpty()) {
                return "Un fichier joint est mal formé.";
            }
            Object size = file.getValue(SIZE);
            if (size != null && (!(size instanceof Number) || ((Number) size).longValue() > MAX_SIZE)) {
                return "Le fichier « " + name + " » dépasse la taille maximale de " + (MAX_SIZE / (1024 * 1024)) + " Mo.";
            }
        }
        return null;
    }

    /**
     * Vérifie, contre les dépôts réellement faits, les fichiers déclarés par le client. Message (français) si refus, null sinon.
     * Règles : chaque identifiant doit être un dépôt connu du module ; un fichier NOUVEAU (absent de {@code alreadyAttached},
     * les fichiers déjà joints à la punition modifiée) doit avoir été déposé par l'utilisateur lui-même ; la taille réelle
     * enregistrée au dépôt ne doit pas dépasser le maximum.
     * Exemple : id inconnu -> refusé ; fichier déposé par un autre enseignant et pas encore joint -> refusé ; fichier déjà
     * joint à la punition que la vie scolaire modifie -> accepté.
     */
    public static String depositsError(JsonArray declared, Map<String, JsonObject> deposits, Set<String> alreadyAttached, String userId) {
        if (declared == null) return null;
        for (Object item : declared) {
            JsonObject file = (JsonObject) item;
            String id = file.getString(Field.ID);
            JsonObject deposit = deposits.get(id);
            if (deposit == null) return "Le fichier « " + file.getString(NAME) + " » n'a pas été déposé : ajoutez-le à nouveau.";
            boolean isNew = alreadyAttached == null || !alreadyAttached.contains(id);
            if (isNew && (userId == null || !userId.equals(deposit.getString("user_id")))) {
                return "Le fichier « " + file.getString(NAME) + " » a été déposé par une autre personne.";
            }
            Object size = deposit.getValue(SIZE);
            if (size instanceof Number && ((Number) size).longValue() > MAX_SIZE) {
                return "Le fichier « " + deposit.getString(NAME) + " » dépasse la taille maximale de " + (MAX_SIZE / (1024 * 1024)) + " Mo.";
            }
        }
        return null;
    }

    /**
     * Description des fichiers telle qu'enregistrée au dépôt (nom, type, taille réelle), à la place de ce que le client déclare.
     * Exemple : le client déclare size=1 pour un fichier de 9 Mo -> la liste renvoyée porte la taille réelle de 9 Mo.
     */
    public static JsonArray fromDeposits(JsonArray declared, Map<String, JsonObject> deposits) {
        JsonArray result = new JsonArray();
        for (Object item : declared) {
            JsonObject deposit = deposits.get(((JsonObject) item).getString(Field.ID));
            result.add(new JsonObject()
                    .put(Field.ID, deposit.getString(Field._ID))
                    .put(NAME, deposit.getString(NAME))
                    .put(CONTENT_TYPE, deposit.getString(CONTENT_TYPE))
                    .put(SIZE, deposit.getValue(SIZE)));
        }
        return result;
    }

    /** Identifiants des fichiers joints d'un champ « fields » de punition (vide si aucun). */
    public static Set<String> ids(JsonObject fields) {
        Set<String> ids = new LinkedHashSet<>();
        if (fields == null || !(fields.getValue(ATTACHMENTS) instanceof JsonArray)) return ids;
        for (Object item : fields.getJsonArray(ATTACHMENTS)) {
            if (item instanceof JsonObject && ((JsonObject) item).getString(Field.ID) != null) {
                ids.add(((JsonObject) item).getString(Field.ID));
            }
        }
        return ids;
    }

    /** Description du fichier {@code fileId} dans la punition, null si cette punition ne le référence pas. */
    public static JsonObject find(JsonObject punishment, String fileId) {
        if (punishment == null || fileId == null || !(punishment.getValue(Field.FIELDS) instanceof JsonObject)) return null;
        JsonObject fields = punishment.getJsonObject(Field.FIELDS);
        if (!(fields.getValue(ATTACHMENTS) instanceof JsonArray)) return null;
        for (Object item : fields.getJsonArray(ATTACHMENTS)) {
            if (item instanceof JsonObject && fileId.equals(((JsonObject) item).getString(Field.ID))) {
                return (JsonObject) item;
            }
        }
        return null;
    }

    /**
     * Qui peut ouvrir le fichier d'une punition : l'élève puni (sans condition de droit), l'un de ses responsables (avec le droit « famille »), ou le personnel qui a le droit de
     * lire les punitions (et qui est rattaché à l'établissement de la punition). Un autre élève, ou le responsable d'un autre
     * élève, est refusé.
     * Exemple : parent de l'élève A, punition de l'élève A -> oui ; même parent, punition de l'élève B -> non.
     */
    public static boolean canRead(UserInfos user, JsonObject punishment, String fileId,
                                  boolean familyRight, boolean staffRight, boolean superAdmin) {
        if (user == null || find(punishment, fileId) == null) return false;
        String studentId = punishment.getString(Field.STUDENT_ID);
        List<String> children = user.getChildrenIds() == null ? new ArrayList<>() : user.getChildrenIds();
        // L'élève puni lit les fichiers de SA punition sans droit workflow : ce sont ses propres données.
        if (studentId != null && studentId.equals(user.getUserId())) return true;
        if (familyRight && studentId != null && children.contains(studentId)) {
            return true;
        }
        if (superAdmin) return true;
        String structureId = punishment.getString(Field.STRUCTURE_ID);
        return staffRight && structureId != null && user.getStructures() != null && user.getStructures().contains(structureId);
    }
}
