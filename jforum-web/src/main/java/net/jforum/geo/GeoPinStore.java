package net.jforum.geo;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import net.jforum.util.preferences.ConfigKeys;
import net.jforum.util.preferences.SystemGlobals;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Thread-safe JSON-backed store for geotagged forum pins.
 */
public class GeoPinStore {

    public static final String DATA_DIR_PROPERTY = "jforum.geo.data.dir";
    public static final String DATA_DIR_ENV = "JFORUM_GEO_DATA_DIR";
    public static final String DEFAULT_FILENAME = "geo-pins.json";

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    private static volatile GeoPinStore defaultInstance;

    private final Path storageFile;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private List<GeoPin> pins;

    public GeoPinStore(Path storageFile) {
        this.storageFile = storageFile.toAbsolutePath().normalize();
        this.pins = new ArrayList<>();
        loadOrSeed();
    }

    public static GeoPinStore getDefault() {
        GeoPinStore current = defaultInstance;
        Path expectedPath = resolveDefaultStorageFile();
        if (current == null || !current.storageFile.equals(expectedPath)) {
            synchronized (GeoPinStore.class) {
                current = defaultInstance;
                if (current == null || !current.storageFile.equals(expectedPath)) {
                    current = new GeoPinStore(expectedPath);
                    defaultInstance = current;
                }
            }
        }
        return current;
    }

    public static void resetDefault() {
        synchronized (GeoPinStore.class) {
            defaultInstance = null;
        }
    }

    public static Path resolveDefaultStorageFile() {
        String propDir = System.getProperty(DATA_DIR_PROPERTY);
        if (propDir != null && !propDir.isBlank()) {
            return Paths.get(propDir.trim(), DEFAULT_FILENAME).toAbsolutePath().normalize();
        }

        String envDir = System.getenv(DATA_DIR_ENV);
        if (envDir != null && !envDir.isBlank()) {
            return Paths.get(envDir.trim(), DEFAULT_FILENAME).toAbsolutePath().normalize();
        }

        try {
            String appPath = SystemGlobals.getApplicationPath();
            if (appPath != null && !appPath.isBlank()) {
                String tmpDir = SystemGlobals.getValue(ConfigKeys.TMP_DIR);
                if (tmpDir == null || tmpDir.isBlank()) {
                    tmpDir = "tmp";
                }
                return Paths.get(appPath, tmpDir, DEFAULT_FILENAME).toAbsolutePath().normalize();
            }
        } catch (Exception ignored) {
            // SystemGlobals may not be initialized in unit tests
        }

        return Paths.get(System.getProperty("java.io.tmpdir"), DEFAULT_FILENAME).toAbsolutePath().normalize();
    }

    public Path getStorageFile() {
        return storageFile;
    }

    public List<GeoPin> list() {
        lock.readLock().lock();
        try {
            return Collections.unmodifiableList(new ArrayList<>(pins));
        } finally {
            lock.readLock().unlock();
        }
    }

    public GeoPin add(String title, String description, double latitude, double longitude, String topicUrl) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Pin title is required");
        }
        if (Double.isNaN(latitude) || latitude < -90.0 || latitude > 90.0) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90");
        }
        if (Double.isNaN(longitude) || longitude < -180.0 || longitude > 180.0) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180");
        }

        GeoPin pin = new GeoPin(
                UUID.randomUUID().toString(),
                title.trim(),
                description == null ? "" : description.trim(),
                latitude,
                longitude,
                topicUrl == null ? "" : topicUrl.trim(),
                Instant.now().toString());

        lock.writeLock().lock();
        try {
            pins.add(pin);
            persistLocked();
            return pin;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public String toJson() throws IOException {
        return MAPPER.writeValueAsString(list());
    }

    private void loadOrSeed() {
        lock.writeLock().lock();
        try {
            if (Files.exists(storageFile) && Files.size(storageFile) > 0) {
                List<GeoPin> loaded = MAPPER.readValue(storageFile.toFile(), new TypeReference<List<GeoPin>>() {});
                if (loaded != null && !loaded.isEmpty()) {
                    this.pins = new ArrayList<>(loaded);
                    return;
                }
            }
            this.pins = new ArrayList<>(defaultSeedPins());
            persistLocked();
        } catch (IOException e) {
            this.pins = new ArrayList<>(defaultSeedPins());
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void persistLocked() {
        try {
            Path parent = storageFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempFile = Files.createTempFile(parent, "geo-pins-", ".tmp");
            MAPPER.writeValue(tempFile.toFile(), pins);
            try {
                Files.move(tempFile, storageFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, storageFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to persist geo pins to " + storageFile, e);
        }
    }

    private static List<GeoPin> defaultSeedPins() {
        String now = Instant.now().toString();
        return List.of(
                new GeoPin(
                        "seed-nasa-ames",
                        "NASA Ames Research Center",
                        "Home of NASA WorldWind open-source virtual globe technology.",
                        37.4152,
                        -122.0626,
                        "",
                        now),
                new GeoPin(
                        "seed-rome",
                        "Colosseum, Rome",
                        "Mediterranean geospatial reference waypoint in Italy.",
                        41.8902,
                        12.4922,
                        "",
                        now),
                new GeoPin(
                        "seed-greenwich",
                        "Royal Observatory, Greenwich",
                        "Prime Meridian reference point (0 degrees longitude).",
                        51.4769,
                        -0.0005,
                        "",
                        now));
    }
}
