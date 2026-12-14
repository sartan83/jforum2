package net.jforum.geo;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoPinStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void seedsSamplePinsOnFirstRunAndPersistsToDisk() {
        Path file = tempDir.resolve("pins.json");
        GeoPinStore store = new GeoPinStore(file);

        assertTrue(Files.exists(file));
        List<GeoPin> initial = store.list();
        assertEquals(3, initial.size());
        assertTrue(initial.stream().anyMatch(p -> p.title().contains("NASA Ames")));
        assertTrue(initial.stream().anyMatch(p -> p.title().contains("Rome")));
    }

    @Test
    void addsPinAndReloadsFromJsonFile() throws Exception {
        Path file = tempDir.resolve("nested/pins.json");
        GeoPinStore store = new GeoPinStore(file);

        GeoPin added = store.add("Milan Duomo", "Gothic cathedral in Lombardy", 45.4642, 9.1900, "/posts/list/1.page");
        assertNotNull(added.id());
        assertEquals("Milan Duomo", added.title());
        assertEquals(4, store.list().size());

        GeoPinStore reloaded = new GeoPinStore(file);
        assertEquals(4, reloaded.list().size());
        assertTrue(reloaded.list().stream().anyMatch(p -> p.title().equals("Milan Duomo") && p.topicUrl().equals("/posts/list/1.page")));

        ObjectMapper mapper = new ObjectMapper();
        List<GeoPin> fromJson = mapper.readValue(reloaded.toJson(), new TypeReference<List<GeoPin>>() {});
        assertEquals(4, fromJson.size());
    }

    @Test
    void rejectsInvalidPinInputs() {
        GeoPinStore store = new GeoPinStore(tempDir.resolve("invalid-test.json"));

        assertThrows(IllegalArgumentException.class, () -> store.add(" ", "desc", 10.0, 10.0, ""));
        assertThrows(IllegalArgumentException.class, () -> store.add("Bad Lat", "desc", 91.0, 10.0, ""));
        assertThrows(IllegalArgumentException.class, () -> store.add("Bad Lon", "desc", 10.0, -181.0, ""));
        assertThrows(IllegalArgumentException.class, () -> store.add("NaN Lat", "desc", Double.NaN, 10.0, ""));
    }

    @Test
    void supportsConcurrentAdditionsSafely() throws Exception {
        GeoPinStore store = new GeoPinStore(tempDir.resolve("concurrent-pins.json"));
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<GeoPin>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                tasks.add(() -> store.add("Pin-" + idx, "Concurrent pin " + idx, 10.0 + idx, 20.0 + idx, ""));
            }
            List<Future<GeoPin>> futures = pool.invokeAll(tasks);
            for (Future<GeoPin> f : futures) {
                assertFalse(f.get().id().isBlank());
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(3 + threads, store.list().size());
    }
}
