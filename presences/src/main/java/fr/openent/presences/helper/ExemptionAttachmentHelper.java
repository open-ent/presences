package fr.openent.presences.helper;

import fr.openent.presences.core.constants.Field;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;

import java.util.List;

/**
 * Règles du document joint à une dispense (un seul fichier par dispense). Le document est décrit par
 * { id, name, content_type, size } ; son contenu est dans le stockage du module.
 * Exemple : { id: "5f3a", name: "certificat-medical.pdf", content_type: "application/pdf", size: 204800 }.
 */
public final class ExemptionAttachmentHelper {
    public static final String ATTACHMENT = "attachment";
    public static final String NAME = "name";
    public static final String CONTENT_TYPE = "content_type";
    public static final String SIZE = "size";
    /** Taille maximum du document : 10 Mo. */
    public static final long MAX_SIZE = 10L * 1024 * 1024;

    private ExemptionAttachmentHelper() {
    }

    /**
     * Ne garde que les quatre propriétés connues (ce que le client envoie d'autre est ignoré) ; null si ce n'est pas un objet.
     * Exemple : {id:"a", name:"x.pdf", pirate:1} -> {id:"a", name:"x.pdf"}.
     */
    public static JsonObject sanitize(Object raw) {
        if (!(raw instanceof JsonObject)) return null;
        JsonObject source = (JsonObject) raw;
        JsonObject file = new JsonObject();
        for (String key : new String[]{Field.ID, NAME, CONTENT_TYPE, SIZE}) {
            if (source.getValue(key) != null) file.put(key, source.getValue(key));
        }
        return file;
    }

    /**
     * Message (français, affichable) si le document déclaré est refusé, null s'il est accepté.
     * Exemples : sans identifiant ou sans nom -> refusé ; 12 Mo -> refusé ; pas de document (null) -> accepté.
     */
    public static String error(JsonObject declared) {
        if (declared == null) return null;
        Object id = declared.getValue(Field.ID);
        Object name = declared.getValue(NAME);
        if (!(id instanceof String) || ((String) id).trim().isEmpty()
                || !(name instanceof String) || ((String) name).trim().isEmpty()) {
            return "Le document joint est mal formé.";
        }
        Object size = declared.getValue(SIZE);
        if (size != null && (!(size instanceof Number) || ((Number) size).longValue() > MAX_SIZE)) {
            return "Le document « " + name + " » dépasse la taille maximale de " + (MAX_SIZE / (1024 * 1024)) + " Mo.";
        }
        return null;
    }

    /**
     * Vérifie le document déclaré contre le dépôt réellement fait (null si aucun dépôt connu). Message (français) si refus, null sinon.
     * Règles : l'identifiant doit être un dépôt connu du module ; un document NOUVEAU (différent de {@code alreadyAttachedId}, le
     * document déjà joint à la dispense modifiée) doit avoir été déposé par l'utilisateur lui-même ; la taille réelle enregistrée
     * au dépôt ne doit pas dépasser le maximum.
     */
    public static String depositError(JsonObject declared, JsonObject deposit, String alreadyAttachedId, String userId) {
        if (declared == null) return null;
        if (deposit == null) return "Le document « " + declared.getString(NAME) + " » n'a pas été déposé : ajoutez-le à nouveau.";
        boolean isNew = alreadyAttachedId == null || !alreadyAttachedId.equals(declared.getString(Field.ID));
        if (isNew && (userId == null || !userId.equals(deposit.getString("user_id")))) {
            return "Le document « " + declared.getString(NAME) + " » a été déposé par une autre personne.";
        }
        Object size = deposit.getValue(SIZE);
        if (size instanceof Number && ((Number) size).longValue() > MAX_SIZE) {
            return "Le document « " + deposit.getString(NAME) + " » dépasse la taille maximale de " + (MAX_SIZE / (1024 * 1024)) + " Mo.";
        }
        return null;
    }

    /** Description du document telle qu'enregistrée au dépôt (nom, type, taille réelle), à la place de ce que le client déclare. */
    public static JsonObject fromDeposit(JsonObject deposit) {
        return new JsonObject()
                .put(Field.ID, deposit.getString(Field.ID))
                .put(NAME, deposit.getString(NAME))
                .put(CONTENT_TYPE, deposit.getString(CONTENT_TYPE))
                .put(SIZE, deposit.getValue(SIZE));
    }

    /**
     * Regroupe les colonnes à plat d'une ligne SQL (attachment_id, attachment_name…) en un objet « attachment » (null si pas de
     * document) et retire les colonnes à plat. Exemple : {attachment_id:"a", attachment_name:"x.pdf"} -> {attachment:{id:"a", name:"x.pdf"}}.
     */
    public static JsonObject shapeRow(JsonObject row) {
        String id = row.getString("attachment_id");
        if (id == null) {
            row.putNull(ATTACHMENT);
        } else {
            row.put(ATTACHMENT, new JsonObject()
                    .put(Field.ID, id)
                    .put(NAME, row.getString("attachment_name"))
                    .put(CONTENT_TYPE, row.getString("attachment_content_type"))
                    .put(SIZE, row.getValue("attachment_size")));
        }
        row.remove("attachment_id");
        row.remove("attachment_name");
        row.remove("attachment_content_type");
        row.remove("attachment_size");
        return row;
    }

    /**
     * Qui peut ouvrir le document d'une dispense : le personnel qui lit les dispenses ou le registre, rattaché à l'établissement
     * de la dispense (ou administrateur de la plateforme). Un utilisateur sans droit, ou d'un autre établissement, est refusé.
     * Exemple : enseignant de l'établissement A avec le droit registre, dispense de A -> oui ; dispense de B -> non.
     */
    public static boolean canRead(UserInfos user, String structureId, boolean registerRight, boolean exemptionRight, boolean admc) {
        if (user == null) return false;
        if (admc) return true;
        List<String> structures = user.getStructures();
        return structureId != null && structures != null && structures.contains(structureId) && (registerRight || exemptionRight);
    }
}
