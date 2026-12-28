package fr.openent.incidents.helper;

import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AbandonedAttachmentPurgerTest {
    private static final long HOUR = 3_600_000L;
    private static final long NOW = 1_000 * HOUR;
    private static final long MAX_AGE = 24 * HOUR;

    private JsonObject deposit(String id, Long depositedAt) {
        JsonObject deposit = new JsonObject().put("_id", id);
        if (depositedAt != null) deposit.put(PunishmentAttachmentDeposits.DEPOSITED_AT, depositedAt);
        return deposit;
    }

    @Test
    public void depositOlderThanDelayIsSelected() {
        List<String> ids = AbandonedAttachmentPurger.selectStale(Collections.singletonList(deposit("vieux", NOW - 30 * HOUR)), NOW, MAX_AGE);
        assertEquals(Collections.singletonList("vieux"), ids);
    }

    @Test
    public void recentDepositIsKept() {
        List<String> ids = AbandonedAttachmentPurger.selectStale(Collections.singletonList(deposit("recent", NOW - 2 * HOUR)), NOW, MAX_AGE);
        assertTrue(ids.isEmpty());
    }

    @Test
    public void depositExactlyAtDelayIsKept() {
        assertTrue(AbandonedAttachmentPurger.selectStale(Collections.singletonList(deposit("pile", NOW - MAX_AGE)), NOW, MAX_AGE).isEmpty());
    }

    @Test
    public void depositWithoutDateIsIgnored() {
        assertTrue(AbandonedAttachmentPurger.selectStale(Collections.singletonList(deposit("ancien", null)), NOW, MAX_AGE).isEmpty());
    }

    @Test
    public void mixOnlyStaleDatedOnesSelected() {
        List<String> ids = AbandonedAttachmentPurger.selectStale(Arrays.asList(
                deposit("a", NOW - 48 * HOUR), deposit("b", NOW - HOUR), deposit("c", null), deposit("d", NOW - 25 * HOUR)), NOW, MAX_AGE);
        assertEquals(Arrays.asList("a", "d"), ids);
    }

    @Test
    public void nullListGivesEmpty() {
        assertTrue(AbandonedAttachmentPurger.selectStale(null, NOW, MAX_AGE).isEmpty());
    }
}
