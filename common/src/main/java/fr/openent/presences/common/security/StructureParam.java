package fr.openent.presences.common.security;

/**
 * Établissement demandé par une requête : les routes et le front envoient « structureId » (ex. /structures/:structureId/...
 * ou ?structureId=abc), d'anciens appels envoient « structure » (ex. ?structure=abc).
 */
public final class StructureParam {
    private StructureParam() {
    }

    /**
     * Un seul nom fourni : sa valeur. Les deux fournis : la valeur commune, sinon null. Exemple : structureId=A et
     * structure=B donne null (refus), car le contrôle de droit porterait sur A pendant que le traitement lirait B.
     * Aucun fourni (ou vide) : null.
     */
    public static String resolve(String structureId, String structure) {
        boolean hasId = structureId != null && !structureId.isEmpty();
        boolean hasStructure = structure != null && !structure.isEmpty();
        if (hasId && hasStructure) {
            return structureId.equals(structure) ? structureId : null;
        }
        if (hasId) return structureId;
        return hasStructure ? structure : null;
    }
}
