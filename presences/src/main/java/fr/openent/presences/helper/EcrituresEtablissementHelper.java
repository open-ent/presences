package fr.openent.presences.helper;

import fr.openent.presences.common.helper.WorkflowHelper;
import fr.wseduc.webutils.http.Renders;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import org.entcore.common.user.UserInfos;
import org.entcore.common.user.UserUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * Cloisonnement des écritures sur des absences ou des types d'action désignés par identifiant : seuls ceux des établissements de
 * l'usager sont modifiables. Exemple : usager de A, absence 7 de F → refus (401) ; super-administrateur → accepté sans requête.
 */
public final class EcrituresEtablissementHelper {
    private EcrituresEtablissementHelper() { }

    /** Établissements permis : null pour le super-administrateur (aucune limite), sinon ceux de l'usager (liste vide si aucun). */
    public static List<String> perimetre(UserInfos user) {
        if (WorkflowHelper.isSuperAdmin(user)) {
            return null;
        }
        return user.getStructures() == null ? Collections.<String>emptyList() : user.getStructures();
    }

    /**
     * Charge l'usager, interroge verif avec son périmètre puis appelle suite ; sinon répond 401 avec le message refus
     * (usager null refusé ; échec du contrôle : 500).
     */
    public static void controler(EventBus eb, HttpServerRequest request, String refus,
                                 Function<List<String>, Future<Boolean>> verif, Handler<UserInfos> suite) {
        UserUtils.getUserInfos(eb, request, user -> {
            Future<Boolean> verdict = user == null ? Future.succeededFuture(false) : verif.apply(perimetre(user));
            verdict.onSuccess(ok -> {
                        if (Boolean.TRUE.equals(ok)) {
                            suite.handle(user);
                        } else {
                            Renders.unauthorized(request, refus);
                        }
                    })
                    .onFailure(err -> Renders.renderError(request));
        });
    }

    /**
     * Identifiants numériques d'un tableau JSON ; null si le tableau est absent, vide ou contient autre chose qu'un nombre.
     * Exemple : [7, 8] → [7, 8] ; ["7"] ou [] → null.
     */
    public static List<Long> idsNumeriques(Object brut) {
        if (!(brut instanceof JsonArray) || ((JsonArray) brut).isEmpty()) {
            return null;
        }
        List<Long> ids = new ArrayList<>();
        for (Object o : (JsonArray) brut) {
            if (!(o instanceof Number)) {
                return null;
            }
            ids.add(((Number) o).longValue());
        }
        return ids;
    }

    /** Identifiant numérique d'un paramètre de chemin ou de requête ; null si absent ou non numérique. Exemple : "7" → 7 ; "abc" → null. */
    public static Long idNumerique(String brut) {
        return brut != null && brut.matches("\\d{1,18}") ? Long.valueOf(brut) : null;
    }

    /**
     * Un motif demandé est absent/null (« sans motif ») ou un entier. Exemple : null → vrai ; 3 → vrai ; "3" ou 3.5 → faux.
     */
    public static boolean motifBienForme(Object brut) {
        return brut == null || brut instanceof Integer;
    }

    /** « Sans motif » : absent, null ou -1 (valeur « sélection multiple » du front), jamais contrôlé. Exemple : null → vrai ; -1 → vrai ; 3 → faux. */
    public static boolean sansMotif(Object brut) {
        return brut == null || Integer.valueOf(-1).equals(brut);
    }

    /**
     * Contrôle l'établissement d'un motif nommé : si motif est « sans motif », appelle suite directement ; sinon verif doit
     * répondre vrai (motif de l'établissement des cibles ou global), sinon 401 « presences.reason.not.in.structure ».
     * Exemple : motif 3 de F sur une absence de A → 401.
     */
    public static void controlerMotif(HttpServerRequest request, Object motif, Function<Long, Future<Boolean>> verif, Runnable suite) {
        if (sansMotif(motif)) {
            suite.run();
            return;
        }
        verif.apply(((Number) motif).longValue())
                .onSuccess(ok -> {
                    if (Boolean.TRUE.equals(ok)) {
                        suite.run();
                    } else {
                        Renders.unauthorized(request, "presences.reason.not.in.structure");
                    }
                })
                .onFailure(err -> Renders.renderError(request));
    }

    /**
     * Motif d'une CRÉATION (absence, absence collective) : bien formé (sinon 400), puis de l'établissement ou global (sinon 401
     * « presences.reason.not.in.structure ») ; absent, null ou -1 : permis. Exemple : motif 3 de F, structureId = A → 401 ;
     * motif absent → suite appelée.
     */
    public static void controlerMotifDeCreation(HttpServerRequest request, Object motif, String structureId,
                                                fr.openent.presences.service.AbsenceService absenceService, Runnable suite) {
        if (!motifBienForme(motif)) {
            Renders.badRequest(request);
            return;
        }
        controlerMotif(request, motif, id -> absenceService.motifDeLEtablissement(id, structureId), suite);
    }
}
