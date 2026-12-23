package fr.openent.presences.security;

import fr.wseduc.webutils.http.Binding;
import fr.wseduc.webutils.http.HttpMethod;
import io.vertx.core.Handler;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.http.filter.AbstractActionFilter;
import org.entcore.common.http.filter.ResourcesProvider;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static org.junit.Assert.assertFalse;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Outil de test : branchement d'UNE route tel que le framework le lit. Les annotations (@Get, @SecuredAction, @ResourceFilter)
 * n'existent qu'à la compilation ; le processeur d'annotations en tire routes/*.json, securedaction/*.json et Filters.json, d'où
 * le framework construit les Binding et choisit le filtre. Cet outil lit ces fichiers générés puis fait passer une requête dans
 * AbstractActionFilter avec le filtre désigné par Filters.json.
 * Exemple : new RouteWiring("fr.openent...AbsenceController", "POST", "/absence").
 */
class RouteWiring {
    private final String ctrl;
    private final String httpMethod;
    private final String path;

    RouteWiring(String ctrl, String httpMethod, String path) {
        this.ctrl = ctrl;
        this.httpMethod = httpMethod;
        this.path = path;
    }

    /** Filtre du framework, exposé au test (userIsAuthorized est protégé). */
    private static class Filtre extends AbstractActionFilter {
        Filtre(Set<Binding> bindings, ResourcesProvider provider) { super(bindings, provider); }
        @Override public void deny(HttpServerRequest request) { }
        @Override public void canAccess(HttpServerRequest request, Handler<Boolean> handler) { }
        boolean autorise(HttpServerRequest request, JsonObject session) {
            AtomicReference<Boolean> res = new AtomicReference<>();
            userIsAuthorized(request, session, res::set);
            return Boolean.TRUE.equals(res.get());
        }
    }

    static List<JsonObject> lignes(String ressource) throws Exception {
        List<JsonObject> out = new ArrayList<>();
        Enumeration<URL> urls = RouteWiring.class.getClassLoader().getResources(ressource);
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

    String methodeDeLaRoute() throws Exception {
        for (JsonObject o : lignes("routes/" + ctrl + ".json")) {
            if (httpMethod.equals(o.getString("httpMethod")) && path.equals(o.getString("path"))) return o.getString("method");
        }
        throw new AssertionError("route introuvable : " + httpMethod + " " + path);
    }

    static JsonObject action(String controleur, String serviceMethod) throws Exception {
        for (JsonObject o : lignes("securedaction/SecuredAction-" + controleur + ".json")) {
            if (serviceMethod.equals(o.getString("name"))) return o;
        }
        return null;
    }

    static String filtreDe(String serviceMethod) throws Exception {
        for (JsonObject o : lignes("Filters.json")) {
            if (serviceMethod.equals(o.getString("method"))) return o.getString("filter");
        }
        return null;
    }

    String serviceMethod() throws Exception { return ctrl + "|" + methodeDeLaRoute(); }
    JsonObject action() throws Exception { return action(ctrl, serviceMethod()); }
    String filtre() throws Exception { return filtreDe(serviceMethod()); }

    /**
     * Fait passer une requête dans le framework. params : paramètres de chemin/requête (ex. structureId) ; corps : corps JSON
     * (null si aucun) ; droits : noms affichés des droits de workflow de l'usager (ex. « presences.event.create »).
     */
    boolean requete(java.util.Map<String, String> params, String corps, String structureUsager, String... droits) throws Exception {
        String sm = serviceMethod();
        JsonObject sa = action();
        // Route sans @SecuredAction : le framework n'en tire aucun Binding, donc aucun contrôle (requête laissée passer).
        if (sa == null) return true;
        Binding binding = new Binding(HttpMethod.valueOf(httpMethod), Pattern.compile(path), sm,
                fr.wseduc.webutils.security.ActionType.valueOf(sa.getString("type")), sa.getString("right"));
        String nomFiltre = filtreDe(sm);
        ResourcesProvider provider = nomFiltre == null ? null
                : (ResourcesProvider) Class.forName(nomFiltre).getDeclaredConstructor().newInstance();
        Filtre filtre = new Filtre(new HashSet<>(Collections.singleton(binding)), provider);

        HttpServerRequest request = mock(HttpServerRequest.class, RETURNS_DEEP_STUBS);
        when(request.method()).thenReturn(io.vertx.core.http.HttpMethod.valueOf(httpMethod));
        when(request.path()).thenReturn(path);
        for (java.util.Map.Entry<String, String> e : params.entrySet()) when(request.getParam(e.getKey())).thenReturn(e.getValue());
        if (corps != null) {
            doAnswer(inv -> {
                ((Handler<Buffer>) inv.getArgument(0)).handle(Buffer.buffer(corps));
                return request;
            }).when(request).bodyHandler(org.mockito.ArgumentMatchers.any());
        }

        JsonArray actions = new JsonArray();
        for (String d : droits) {
            actions.add(new JsonObject().put("name", "x|" + d).put("displayName", d).put("type", "SECURED_ACTION_WORKFLOW"));
        }
        JsonObject session = new JsonObject()
                .put("userId", "u1")
                .put("structures", new JsonArray().add(structureUsager))
                .put("authorizedActions", actions)
                .put("functions", new JsonObject());
        return filtre.autorise(request, session);
    }
}
