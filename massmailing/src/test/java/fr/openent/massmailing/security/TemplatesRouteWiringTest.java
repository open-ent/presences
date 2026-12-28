package fr.openent.massmailing.security;

import fr.openent.massmailing.controller.SettingsController;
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
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static org.junit.Assert.*;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Teste le BRANCHEMENT de GET /settings/templates/:type tel que le framework le lit (routes/*.json, securedaction/*.json et
 * Filters.json générés par le processeur d'annotations), puis fait passer une requête dans AbstractActionFilter.
 * Le framework n'appelle un ResourcesProvider que pour une route de type RESOURCE : sans @SecuredAction, CanAccessMassMailing
 * est ignoré. Exemple : un gestionnaire de l'établissement A lit les modèles de l'établissement B (?structure=B → doit être refusé).
 */
public class TemplatesRouteWiringTest {
    private static final String ROUTE = "/settings/templates/:type";
    private static final String CTRL = SettingsController.class.getName();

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

    private static List<JsonObject> lignes(String ressource) throws Exception {
        List<JsonObject> out = new ArrayList<>();
        Enumeration<URL> urls = TemplatesRouteWiringTest.class.getClassLoader().getResources(ressource);
        while (urls.hasMoreElements()) {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(urls.nextElement().openStream(), "UTF-8"))) {
                String l;
                while ((l = r.readLine()) != null) {
                    l = l.trim();
                    if (l.startsWith("{") && l.endsWith("}")) out.add(new JsonObject(l));
                }
            }
        }
        assertFalse("fichier généré absent du classpath (processeur d'annotations ?) : " + ressource, out.isEmpty());
        return out;
    }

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
        assertNotNull("route sans @SecuredAction : son filtre n'est jamais exécuté", action(sm));
        assertEquals("RESOURCE", action(sm).getString("type"));
        assertEquals(CanAccessMassMailing.class.getName(), filtreDe(sm));
    }

    private static boolean requete(String structureDemandee, String structureUsager, boolean avecDroit) throws Exception {
        String sm = CTRL + "|" + methodeDeLaRoute();
        JsonObject sa = action(sm);
        // Bindings construits comme le framework : seules les routes @SecuredAction y figurent.
        // Route absente des bindings : aucune autorisation n'est évaluée pour elle (requête laissée passer).
        if (sa == null) return true;
        Set<Binding> bindings = new HashSet<>();
        bindings.add(new Binding(HttpMethod.GET, Pattern.compile("/settings/templates/[^/]+"), sm,
                fr.wseduc.webutils.security.ActionType.valueOf(sa.getString("type")), sa.getString("right")));
        String nomFiltre = filtreDe(sm);
        ResourcesProvider provider = nomFiltre == null ? null
                : (ResourcesProvider) Class.forName(nomFiltre).getDeclaredConstructor().newInstance();
        Filtre filtre = new Filtre(bindings, provider);

        HttpServerRequest request = mock(HttpServerRequest.class, RETURNS_DEEP_STUBS);
        when(request.method()).thenReturn(io.vertx.core.http.HttpMethod.GET);
        when(request.path()).thenReturn("/settings/templates/MAIL");
        when(request.getParam("structure")).thenReturn(structureDemandee);

        JsonArray actions = new JsonArray();
        if (avecDroit) {
            actions.add(new JsonObject().put("name", CTRL + "|getTemplates").put("displayName", "massmailing.manage")
                    .put("type", "SECURED_ACTION_WORKFLOW"));
        }
        JsonObject session = new JsonObject()
                .put("userId", "u1")
                .put("structures", new JsonArray().add(structureUsager))
                .put("authorizedActions", actions)
                .put("functions", new JsonObject());
        return filtre.autorise(request, session);
    }

    @Test public void gestionnaireRefuseSurUnAutreEtablissement() throws Exception {
        assertFalse(requete("B", "A", true));
    }
    @Test public void gestionnaireAccepteSurSonEtablissement() throws Exception {
        assertTrue(requete("A", "A", true));
    }
    @Test public void sansLeDroitRefuseMemeSurSonEtablissement() throws Exception {
        assertFalse(requete("A", "A", false));
    }
}
