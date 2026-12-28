package fr.openent.presences.helper;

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

/** Retrait des documents non référencés : un document partagé par plusieurs dispenses n'est retiré qu'avec la dernière. */
public class ExemptionAttachmentStoreTest {
    private Storage storage;
    private final Map<String, Long> references = new HashMap<>();
    private final List<String> erased = new java.util.ArrayList<>();

    @Before
    @SuppressWarnings("unchecked")
    public void setUp() {
        storage = mock(Storage.class);
        doAnswer(invocation -> {
            ((Handler<JsonObject>) invocation.getArgument(1)).handle(new JsonObject().put("status", "ok"));
            return null;
        }).when(storage).removeFile(anyString(), any(Handler.class));
    }

    private Future<List<String>> run(Iterable<String> ids) {
        return new ExemptionAttachmentStore(storage).removeUnreferenced(new java.util.ArrayList<String>() {{ ids.forEach(this::add); }},
                id -> Future.succeededFuture(references.getOrDefault(id, 0L)), erased::add);
    }

    @Test
    public void documentEncoreRéférenceParUnAutreÉlèveEstGardé() {
        references.put("f", 2L);
        assertTrue(run(Collections.singleton("f")).result().isEmpty());
        verify(storage, never()).removeFile(anyString(), any());
    }

    @Test
    public void derniereDispenseSupprimeeRetireLeFichier() {
        assertEquals(Collections.singletonList("f"), run(Collections.singleton("f")).result());
        verify(storage, times(1)).removeFile(eq("f"), any());
    }

    @Test
    public void seulsLesNonRéférencésSontRetirés() {
        references.put("garde", 1L);
        assertEquals(Collections.singletonList("orphelin"), run(Arrays.asList("garde", "orphelin")).result());
        assertEquals("la trace de dépôt n'est effacée que pour le fichier retiré", Collections.singletonList("orphelin"), erased);
        verify(storage, never()).removeFile(eq("garde"), any());
    }

    @Test
    public void echecDuComptageNeRetireJamais() {
        Future<List<String>> result = new ExemptionAttachmentStore(storage)
                .removeUnreferenced(Collections.singleton("f"), id -> Future.failedFuture("base indisponible"), erased::add);
        assertTrue(result.result().isEmpty());
        verify(storage, never()).removeFile(anyString(), any());
    }

    @Test
    public void sansStockageRienNeSePasse() {
        assertTrue(new ExemptionAttachmentStore(null).removeUnreferenced(Collections.singleton("f"), id -> Future.succeededFuture(0L), erased::add).result().isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void erreurDuStockageNEstPasRapportéeCommeRetrait() {
        doAnswer(invocation -> {
            ((Handler<JsonObject>) invocation.getArgument(1)).handle(new JsonObject().put("status", "error"));
            return null;
        }).when(storage).removeFile(anyString(), any());
        assertTrue(run(Collections.singleton("f")).result().isEmpty());
    }
}
