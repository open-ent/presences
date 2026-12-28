package fr.openent.statistics_presences.jsonschema;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.fge.jsonschema.main.JsonSchema;
import com.github.fge.jsonschema.main.JsonSchemaFactory;
import io.vertx.core.json.JsonObject;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;

/**
 * Valide le schéma indicator.json (corps des routes /indicators/:indicator et /graph),
 * tel que le contrôleur le fait via RequestUtils.bodyToJson.
 */
public class IndicatorSchemaTest {
    private JsonSchema schema;

    @Before
    public void setUp() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/jsonschema/indicator.json")) {
            JsonNode node = new ObjectMapper().readTree(in);
            schema = JsonSchemaFactory.byDefault().getJsonSchema(node);
        }
    }

    /** Corps minimal valide, sans pagination (la page est un paramètre d'URL, jamais dans le corps). */
    private JsonObject body() {
        return new JsonObject("{\"start\":\"2025-09-01\",\"end\":\"2026-06-30\",\"types\":[\"ABSENCE\"],"
                + "\"filters\":{},\"audiences\":[],\"users\":[],\"reasons\":[],\"punishmentTypes\":[]}");
    }

    private boolean valid(JsonObject body) throws Exception {
        return schema.validate(new ObjectMapper().readTree(body.encode())).isSuccess();
    }

    @Test
    public void accepteCorpsSansGroupBy() throws Exception {
        Assert.assertTrue(valid(body()));
    }

    @Test
    public void accepteGroupByParFiliere() throws Exception {
        Assert.assertTrue(valid(body().put("groupBy", "sector")));
    }

    @Test
    public void rejetteGroupByAutreValeur() throws Exception {
        Assert.assertFalse(valid(body().put("groupBy", "audience")));
    }

    @Test
    public void rejetteGroupByNonTexte() throws Exception {
        Assert.assertFalse(valid(body().put("groupBy", 1)));
    }

    @Test
    public void rejetteToujoursUneProprieteInconnue() throws Exception {
        Assert.assertFalse(valid(body().put("inconnu", "x")));
    }
}
