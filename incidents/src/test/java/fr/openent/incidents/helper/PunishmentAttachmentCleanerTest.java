package fr.openent.incidents.helper;

import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.json.JsonObject;
import org.entcore.common.storage.Storage;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

public class PunishmentAttachmentCleanerTest {
    private Storage storage;
    private final Map<String, Long> references = new HashMap<>();

    @Before
    @SuppressWarnings("unchecked")
    public void setUp() {
        storage = mock(Storage.class);
        doAnswer(invocation -> {
            ((Handler<JsonObject>) invocation.getArgument(1)).handle(new JsonObject().put("status", "ok"));
            return null;
        }).when(storage).removeFile(anyString(), any(Handler.class));
    }

    private PunishmentAttachmentCleaner cleaner() {
        return new PunishmentAttachmentCleaner(storage, id -> Future.succeededFuture(references.getOrDefault(id, 0L)));
    }

    @Test
    public void fileStillReferencedByAnotherStudentIsKept() {
        references.put("f", 2L);
        List<String> removed = cleaner().removeUnreferenced(Collections.singleton("f")).result();
        assertTrue(removed.isEmpty());
        verify(storage, never()).removeFile(anyString(), any());
    }

    @Test
    public void lastPunishmentRemovedRemovesTheFile() {
        references.put("f", 0L);
        List<String> removed = cleaner().removeUnreferenced(Collections.singleton("f")).result();
        assertEquals(Collections.singletonList("f"), removed);
        verify(storage, times(1)).removeFile(eq("f"), any());
    }

    @Test
    public void onlyUnreferencedFilesAreRemovedAmongSeveral() {
        references.put("garde", 1L);
        List<String> removed = cleaner().removeUnreferenced(Arrays.asList("garde", "orphelin")).result();
        assertEquals(Collections.singletonList("orphelin"), removed);
        verify(storage, never()).removeFile(eq("garde"), any());
    }

    @Test
    public void countFailureNeverRemovesFile() {
        PunishmentAttachmentCleaner failing = new PunishmentAttachmentCleaner(storage, id -> Future.failedFuture("mongo indisponible"));
        assertTrue(failing.removeUnreferenced(Collections.singleton("f")).result().isEmpty());
        verify(storage, never()).removeFile(anyString(), any());
    }

    @Test
    public void withoutStorageNothingHappens() {
        PunishmentAttachmentCleaner none = new PunishmentAttachmentCleaner(null, id -> Future.succeededFuture(0L));
        assertTrue(none.removeUnreferenced(Collections.singleton("f")).result().isEmpty());
    }

    @Test
    public void storageErrorIsNotReportedAsRemoved() {
        doAnswer(invocation -> {
            ((Handler<JsonObject>) invocation.getArgument(1)).handle(new JsonObject().put("status", "error"));
            return null;
        }).when(storage).removeFile(anyString(), any());
        assertTrue(cleaner().removeUnreferenced(Collections.singleton("f")).result().isEmpty());
    }

    @Test
    public void depositTraceIsErasedOnlyForRemovedFiles() {
        references.put("garde", 1L);
        java.util.List<String> erased = new java.util.ArrayList<>();
        new PunishmentAttachmentCleaner(storage, id -> Future.succeededFuture(references.getOrDefault(id, 0L)), erased::add)
                .removeUnreferenced(Arrays.asList("garde", "orphelin"));
        assertEquals(Collections.singletonList("orphelin"), erased);
    }
}
