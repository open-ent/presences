package fr.openent.presences.security;

import fr.openent.presences.controller.CourseController;
import fr.openent.presences.enums.WorkflowActions;
import fr.wseduc.webutils.http.Binding;
import fr.wseduc.webutils.http.HttpMethod;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.http.filter.AbstractActionFilter;
import org.entcore.common.http.filter.ResourcesProvider;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static org.junit.Assert.*;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Teste le BRANCHEMENT de GET /courses/export tel que le framework le lit : les annotations (@Get, @SecuredAction,
 * @ResourceFilter) n'existent qu'à la compilation (rétention SOURCE) ; le processeur d'annotations en tire routes/*.json,
 * securedaction/*.json et Filters.json, d'où le framework construit les Binding et choisit le filtre. Ce test lit ces fichiers
 * générés puis fait passer une requête dans AbstractActionFilter du framework, avec le filtre désigné par Filters.json.
 * Exemple : un titulaire du droit d'export de l'établissement A demande /courses/export?structure=F → doit être refusé.
 */
public class CourseExportRouteWiringTest {
    private static final String ROUTE = "/courses/export";
    private static final String CTRL = "fr.openent.presences.controller.CourseController";

    /** Filtre du framework, exposé au test (userIsAuthorized est protégé). */
    private static class Filtre extends AbstractActionFilter {
        Filtre(Set<Binding> bindings, ResourcesProvider provider) { super(bindings, provider); }
        @Override public void deny(HttpServerRequest request) { }
        @Override public void canAccess(HttpServerRequest request, io.vertx.core.Handler<Boolean> handler) { }
        boolean autorise(HttpServerRequest request, JsonObject session) {
            AtomicReference<Boolean> res = new AtomicReference<>();
            userIsAuthorized(request, session, res::set);
            return res.get();
        }
    }

    private static java.util.List<JsonObject> lignes(String ressource) throws Exception {
        java.util.List<JsonObject> out = new java.util.ArrayList<>();
        Enumeration<URL> urls = CourseExportRouteWiringTest.class.getClassLoader().getResources(ressource);
        while (urls.hasMoreElements()) {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(urls.nextElement().openStream(), "UTF-8"))) {
                String l;
                while ((l = r.readLine()) != null) {
                    l = l.trim();
                    if (l.startsWith("{") && l.endsWith("}")) out.add(new JsonObject(l));
                }
            }
        }
        assertFalse("fichier généré absent du classpath (compilation avec le processeur d'annotations ?) : " + ressource, out.isEmpty());
        return out;
    }

    /** Méthode du contrôleur servant GET /courses/export, d'après routes/…CourseController.json. */
    private static String methodeDeLaRoute() throws Exception {
        for (JsonObject o : lignes("routes/" + CTRL + ".json")) {
            if ("GET".equals(o.getString("httpMethod")) && ROUTE.equals(o.getString("path"))) return o.getString("method");
        }
        throw new AssertionError("route introuvable : " + ROUTE);
    }

    private static JsonObject action(String serviceMethod) throws Exception {
        for (JsonObject o : lignes("securedaction/SecuredAction-" + CTRL + ".json")) {
            if (serviceMethod.equals(o.getString("name"))) return o;
        }
        return null;
    }

    private static String filtreDe(String serviceMethod) throws Exception {
        for (JsonObject o : lignes("Filters.json")) {
            if (serviceMethod.equals(o.getString("method"))) return o.getString("filter");
        }
        return null;
    }

    @Test public void laRouteEstDeTypeRessourceAvecLeFiltre() throws Exception {
        String sm = CTRL + "|" + methodeDeLaRoute();
        assertEquals("RESOURCE", action(sm).getString("type"));
        assertEquals(CourseExportRight.class.getName(), filtreDe(sm));
    }

    /** Le droit presences.export reste déclaré en workflow, sous son nom technique historique (rôles et front). */
    @Test public void leDroitExportResteDeclareEnWorkflowSousSonNomTechnique() throws Exception {
        JsonObject decl = action(CTRL + "|exportCourses");
        assertNotNull("le droit presences.export a disparu de l'inventaire des droits de workflow", decl);
        assertEquals("WORKFLOW", decl.getString("type"));
        assertEquals(WorkflowActions.EXPORT.toString(), decl.getString("displayName"));
        // la route réelle n'est pas la déclaration (sinon le filtre redeviendrait inopérant)
        assertNotEquals("exportCourses", methodeDeLaRoute());
    }

    private static boolean requete(String structureDemandee, String structureUsager, boolean avecDroit) throws Exception {
        String serviceMethod = CTRL + "|" + methodeDeLaRoute();
        JsonObject sa = action(serviceMethod);
        Binding binding = new Binding(HttpMethod.GET, Pattern.compile(ROUTE), serviceMethod,
                fr.wseduc.webutils.security.ActionType.valueOf(sa.getString("type")), sa.getString("right"));
        // Filtre choisi comme le fait le framework : d'après Filters.json (absent = aucun contrôle de ressource).
        String nomFiltre = filtreDe(serviceMethod);
        ResourcesProvider provider = nomFiltre == null ? null
                : (ResourcesProvider) Class.forName(nomFiltre).getDeclaredConstructor().newInstance();
        Filtre filtre = new Filtre(new HashSet<>(Collections.singleton(binding)), provider);

        HttpServerRequest request = mock(HttpServerRequest.class, RETURNS_DEEP_STUBS);
        when(request.method()).thenReturn(io.vertx.core.http.HttpMethod.GET);
        when(request.path()).thenReturn(ROUTE);
        when(request.getParam("structure")).thenReturn(structureDemandee);

        JsonArray actions = new JsonArray();
        if (avecDroit) {
            // droit tel que stocké dans les rôles : nom technique de la déclaration en workflow
            actions.add(new JsonObject()
                    .put("name", CTRL + "|exportCourses")
                    .put("displayName", WorkflowActions.EXPORT.toString())
                    .put("type", "SECURED_ACTION_WORKFLOW"));
        }
        JsonObject session = new JsonObject()
                .put("userId", "u1")
                .put("structures", new JsonArray().add(structureUsager))
                .put("authorizedActions", actions)
                .put("functions", new JsonObject());
        return filtre.autorise(request, session);
    }

    @Test public void titulaireDuDroitRefuseSurUnAutreEtablissement() throws Exception {
        assertFalse(requete("F", "A", true));
    }
    @Test public void titulaireDuDroitAccepteSurSonEtablissement() throws Exception {
        assertTrue(requete("A", "A", true));
    }
    @Test public void sansLeDroitRefuseMemeSurSonEtablissement() throws Exception {
        assertFalse(requete("A", "A", false));
    }
}
