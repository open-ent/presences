package fr.openent.incidents.model;

import fr.openent.incidents.model.punishmentCategory.DutyCategory;
import fr.openent.incidents.model.punishmentCategory.PunishmentCategory;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.Async;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.entcore.common.sql.Sql;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(VertxUnitRunner.class)
public class PunishmentCategoryTest {
    private Vertx vertx;

    @Before
    public void setUp() {
        vertx = Vertx.vertx();
        Sql.getInstance().init(vertx.eventBus(), "fr.openent.incidents");
    }

    /** Simule la base : la requête réussit et renvoie une ligne dont la catégorie porte ce libellé. */
    private void baseRepond(String libelle) {
        vertx.eventBus().consumer("fr.openent.incidents", message ->
                message.reply(new JsonObject().put("status", "ok")
                        .put("fields", new JsonArray().add("label"))
                        .put("results", new JsonArray().add(new JsonArray().add(libelle)))));
    }

    @Test
    public void categorieConnueEstRetrouvee(TestContext ctx) {
        Async async = ctx.async();
        baseRepond(PunishmentCategory.DUTY);
        PunishmentCategory.getSpecifiedCategoryFromType(1L, "structureId", null, result -> {
            ctx.assertTrue(result.succeeded());
            ctx.assertTrue(result.result() instanceof DutyCategory);
            async.complete();
        });
    }

    @Test
    public void categorieInconnueEchoueAvecLeLibelleSansNullPointerException(TestContext ctx) {
        // Régression : sur un libellé inconnu, result.cause() (null car la requête a réussi) était
        // déréférencé, d'où une NullPointerException et aucune réponse d'échec (13 fois en 15 h en production).
        Async async = ctx.async();
        baseRepond("Modèle 9");
        PunishmentCategory.getSpecifiedCategoryFromType(1L, "structureId", null, result -> {
            ctx.assertTrue(result.failed());
            ctx.assertNotNull(result.cause().getMessage());
            ctx.assertTrue(result.cause().getMessage().contains("Modèle 9"));
            async.complete();
        });
    }
}
