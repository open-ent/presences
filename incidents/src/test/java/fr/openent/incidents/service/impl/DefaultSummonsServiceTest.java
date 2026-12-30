package fr.openent.incidents.service.impl;

import fr.openent.incidents.Incidents;
import fr.openent.incidents.enums.SummonsState;
import fr.openent.incidents.model.ForbiddenSummonsException;
import fr.openent.incidents.model.InvalidSummonsException;
import fr.openent.incidents.model.SummonsFilter;
import fr.openent.incidents.model.SummonsRequest;
import fr.openent.presences.common.service.UserService;
import io.vertx.core.Future;
import io.vertx.core.MultiMap;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.entcore.common.sql.Sql;
import org.entcore.common.user.UserInfos;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Requêtes envoyées à la base (bus simulé) et règles qui dépendent de l'annuaire ou de l'état enregistré. */
@RunWith(VertxUnitRunner.class)
public class DefaultSummonsServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 1, 8, 0);

    private Vertx vertx;
    private UserService users;
    private DefaultSummonsService service;
    private String previousSchema;
    private final List<JsonObject> sent = new ArrayList<>();
    /** Lignes renvoyées par la base simulée, une entrée par requête attendue. */
    private final List<JsonArray> answers = new ArrayList<>();

    @Before
    public void setUp() {
        previousSchema = Incidents.dbSchema;
        Incidents.dbSchema = "incidents";
        vertx = Vertx.vertx();
        Sql.getInstance().init(vertx.eventBus(), "test.summons");
        vertx.eventBus().<JsonObject>consumer("test.summons", message -> {
            sent.add(message.body());
            message.reply(reply(answers.remove(0)));
        });
        users = mock(UserService.class);
        when(users.getUsers(any())).thenReturn(Future.succeededFuture(new JsonArray().add(new JsonObject().put("id", "e1").put("displayName", "Robin Mattéo"))));
        when(users.getStudents(any())).thenReturn(Future.succeededFuture(new JsonArray().add(new JsonObject().put("id", "e1").put("className", "4A"))));
        service = new DefaultSummonsService(users, id -> "p1".equals(id)
                ? Future.succeededFuture(new JsonObject().put("structure_id", "A").put("student_id", "e1"))
                : Future.failedFuture("not found"));
    }

    @After
    public void tearDown(TestContext ctx) {
        Incidents.dbSchema = previousSchema;
        vertx.close(ctx.asyncAssertSuccess());
    }

    /** Format de réponse du service SQL : { status, fields, results }. */
    private static JsonObject reply(JsonArray rows) {
        JsonArray fields = new JsonArray();
        JsonArray results = new JsonArray();
        if (!rows.isEmpty()) rows.getJsonObject(0).fieldNames().forEach(fields::add);
        for (int i = 0; i < rows.size(); i++) {
            JsonArray line = new JsonArray();
            for (int j = 0; j < fields.size(); j++) line.add(rows.getJsonObject(i).getValue(fields.getString(j)));
            results.add(line);
        }
        return new JsonObject().put("status", "ok").put("fields", fields).put("results", results).put("rows", rows.size());
    }

    private static JsonArray row(String date, String state) {
        return new JsonArray().add(new JsonObject().put("id", 7).put("structure_id", "A").put("student_id", "e1").put("convener_id", "c")
                .put("date", date).put("place", "Bureau 3").put("state", state));
    }

    private static UserInfos user(String type, String... rights) {
        UserInfos user = new UserInfos();
        user.setUserId("c");
        user.setType(type);
        List<UserInfos.Action> actions = new ArrayList<>();
        for (String right : rights) {
            UserInfos.Action action = new UserInfos.Action();
            action.setDisplayName(right);
            actions.add(action);
        }
        user.setAuthorizedActions(actions);
        return user;
    }

    private static JsonObject body(String... students) {
        return new JsonObject().put("student_ids", new JsonArray(Arrays.asList(students))).put("date", "2027-01-12T14:30")
                .put("place", "Bureau 3").put("reason", "Retards");
    }

    private void enrolled(String... ids) {
        JsonArray found = new JsonArray();
        for (String id : ids) found.add(new JsonObject().put("id", id));
        when(users.getStudents(eq("A"), any(), any(), any())).thenReturn(Future.succeededFuture(found));
    }

    @Test
    public void creeUneLigneParEleveEnUneInstruction(TestContext ctx) {
        enrolled("e1", "e2");
        answers.add(row("2027-01-12T14:30:00", "PLANNED"));
        service.create(user("Personnel"), "A", SummonsRequest.creation(body("e1", "e2"), NOW)).onComplete(ctx.asyncAssertSuccess(created -> {
            ctx.assertEquals("Robin Mattéo", created.getJsonObject(0).getString("student_name"));
            ctx.assertEquals("4A", created.getJsonObject(0).getString("class_name"));
            ctx.assertEquals("", created.getJsonObject(0).getString("convener_name"));
            ctx.assertEquals(1, sent.size());
            String sql = sent.get(0).getString("statement");
            ctx.assertTrue(sql.startsWith("INSERT INTO incidents.summons "), sql);
            ctx.assertTrue(sql.contains("VALUES (?, ?, ?::timestamp, ?, ?, ?, ?, ?), (?, ?, ?::timestamp, ?, ?, ?, ?, ?) RETURNING"), sql);
            ctx.assertEquals("[\"A\",\"e1\",\"2027-01-12T14:30:00\",\"Bureau 3\",\"Retards\",\"c\",null,null," +
                    "\"A\",\"e2\",\"2027-01-12T14:30:00\",\"Bureau 3\",\"Retards\",\"c\",null,null]", sent.get(0).getJsonArray("values").encode());
        }));
    }

    @Test
    public void refuseUnEleveDUnAutreEtablissement(TestContext ctx) {
        enrolled("e1");
        service.create(user("Personnel"), "A", SummonsRequest.creation(body("e1", "etranger"), NOW)).onComplete(ctx.asyncAssertFailure(error -> {
            ctx.assertTrue(error instanceof ForbiddenSummonsException);
            ctx.assertTrue(sent.isEmpty());
        }));
    }

    @Test
    public void refuseUnEleveHorsDesClassesDUnEnseignantLimite(TestContext ctx) {
        enrolled("e1");
        when(users.getStudentsFromTeacher("c", "A")).thenReturn(Future.succeededFuture(Collections.singletonList("e9")));
        service.create(user("Teacher", "presences.search.restricted"), "A", SummonsRequest.creation(body("e1"), NOW)).onComplete(ctx.asyncAssertFailure(error -> {
            ctx.assertTrue(error instanceof ForbiddenSummonsException);
            ctx.assertTrue(sent.isEmpty());
        }));
    }

    @Test
    public void punitionDOrigineVerifiee(TestContext ctx) {
        enrolled("e1", "e2");
        answers.add(row("2027-01-12T14:30:00", "PLANNED"));
        JsonObject valid = body("e1").put("origin_type", "PUNISHMENT").put("origin_id", "p1");
        service.create(user("Personnel"), "A", SummonsRequest.creation(valid, NOW)).onComplete(ctx.asyncAssertSuccess(ok -> {
            JsonObject otherStudent = body("e2").put("origin_type", "PUNISHMENT").put("origin_id", "p1");
            service.create(user("Personnel"), "A", SummonsRequest.creation(otherStudent, NOW)).onComplete(ctx.asyncAssertFailure(e1 -> {
                ctx.assertTrue(e1 instanceof ForbiddenSummonsException);
                JsonObject unknown = body("e1").put("origin_type", "SANCTION").put("origin_id", "inconnue");
                service.create(user("Personnel"), "A", SummonsRequest.creation(unknown, NOW)).onComplete(ctx.asyncAssertFailure(e2 -> {
                    ctx.assertTrue(e2 instanceof ForbiddenSummonsException);
                    ctx.assertEquals(1, sent.size());
                }));
            }));
        }));
    }

    @Test
    public void listeFiltreeEtPaginee(TestContext ctx) {
        answers.add(new JsonArray().add(new JsonObject().put("count", 41)));
        answers.add(row("2027-01-12T14:30:00", "PLANNED"));
        SummonsFilter filter = SummonsFilter.from(MultiMap.caseInsensitiveMultiMap().add("start", "2027-01-01").add("end", "2027-01-31")
                .add("state", "PLANNED").add("student_id", "e1").add("page", "2"));
        // Sans les deux droits de lecture : seulement ses propres convocations.
        service.list(user("Teacher", Incidents.PUNISHMENTS_VIEW), "A", filter).onComplete(ctx.asyncAssertSuccess(page -> {
            ctx.assertEquals(41L, page.getLong("total"));
            ctx.assertEquals(3L, page.getLong("page_count"));
            String where = " WHERE structure_id = ? AND convener_id = ? AND student_id IN (?) AND summoned_at >= ?::date " +
                    "AND summoned_at < (?::date + interval '1 day') AND state IN (?)";
            ctx.assertEquals("SELECT COUNT(*) AS count FROM incidents.summons" + where, sent.get(0).getString("statement"));
            ctx.assertTrue(sent.get(1).getString("statement").endsWith(where + " ORDER BY summoned_at DESC, id DESC LIMIT ? OFFSET ?"));
            ctx.assertEquals("[\"A\",\"c\",\"e1\",\"2027-01-01\",\"2027-01-31\",\"PLANNED\",20,40]", sent.get(1).getJsonArray("values").encode());
        }));
    }

    @Test
    public void listeDeToutLEtablissementAvecLesDeuxDroits(TestContext ctx) {
        answers.add(new JsonArray().add(new JsonObject().put("count", 0)));
        answers.add(new JsonArray());
        service.list(user("Personnel", Incidents.PUNISHMENTS_VIEW, Incidents.SANCTIONS_VIEW), "A", SummonsFilter.from(MultiMap.caseInsensitiveMultiMap()))
                .onComplete(ctx.asyncAssertSuccess(page -> ctx.assertFalse(sent.get(0).getString("statement").contains("convener_id"))));
    }

    @Test
    public void parentSansEnfantNInterrogePasLaBase(TestContext ctx) {
        service.listForStudents(Collections.emptyList(), SummonsFilter.from(MultiMap.caseInsensitiveMultiMap()))
                .onComplete(ctx.asyncAssertSuccess(page -> {
                    ctx.assertEquals(0L, page.getLong("total"));
                    ctx.assertTrue(sent.isEmpty());
                }));
    }

    @Test
    public void deplacerEffaceLesAccuses(TestContext ctx) {
        answers.add(row("2099-01-12T14:30:00", "PLANNED"));
        answers.add(row("2099-01-13T14:30:00", "PLANNED"));
        service.update(7, SummonsRequest.update(body().put("date", "2099-01-13T14:30"))).onComplete(ctx.asyncAssertSuccess(updated -> {
            ctx.assertTrue(updated.getBoolean("moved"));
            ctx.assertTrue(sent.get(1).getString("statement").contains("student_read_at = NULL, family_read_at = NULL"));
        }));
    }

    @Test
    public void corrigerLeMotifGardeLesAccuses(TestContext ctx) {
        answers.add(row("2020-01-12T14:30:00", "PLANNED"));
        answers.add(row("2020-01-12T14:30:00", "PLANNED"));
        service.update(7, SummonsRequest.update(body().put("date", "2020-01-12T14:30"))).onComplete(ctx.asyncAssertSuccess(updated -> {
            ctx.assertFalse(updated.getBoolean("moved"));
            ctx.assertFalse(sent.get(1).getString("statement").contains("NULL"));
        }));
    }

    @Test
    public void modifierUneConvocationClosEstRefuse(TestContext ctx) {
        answers.add(row("2099-01-12T14:30:00", "CANCELLED"));
        answers.add(new JsonArray());
        service.update(7, SummonsRequest.update(body().put("date", "2099-01-12T14:30"))).onComplete(ctx.asyncAssertFailure(error -> {
            ctx.assertTrue(error instanceof InvalidSummonsException);
            ctx.assertTrue(sent.get(1).getString("statement").contains("AND state = 'PLANNED'"));
        }));
    }

    @Test
    public void nonHonoreeAvantLHeureRefusee(TestContext ctx) {
        answers.add(row("2099-01-12T14:30:00", "PLANNED"));
        service.changeState(7, SummonsState.NOT_HONORED).onComplete(ctx.asyncAssertFailure(error -> {
            ctx.assertTrue(error instanceof InvalidSummonsException);
            ctx.assertEquals(1, sent.size());
        }));
    }

    @Test
    public void annulerSeulementDepuisPrevue(TestContext ctx) {
        answers.add(row("2099-01-12T14:30:00", "HONORED"));
        answers.add(new JsonArray());
        service.changeState(7, SummonsState.CANCELLED).onComplete(ctx.asyncAssertFailure(error -> {
            ctx.assertTrue(error instanceof InvalidSummonsException);
            ctx.assertTrue(sent.get(1).getString("statement").contains("WHERE id = ? AND state IN (?)"));
            ctx.assertEquals("[\"CANCELLED\",7,\"PLANNED\"]", sent.get(1).getJsonArray("values").encode());
        }));
    }

    @Test
    public void premierAccuseConserve(TestContext ctx) {
        answers.add(row("2099-01-12T14:30:00", "PLANNED"));
        service.read(7, "mere", false).onComplete(ctx.asyncAssertSuccess(read -> {
            ctx.assertTrue(sent.get(0).getString("statement").contains("family_read_at = COALESCE(family_read_at, now())"));
            ctx.assertEquals("[\"mere\",7]", sent.get(0).getJsonArray("values").encode());
        }));
    }
}
