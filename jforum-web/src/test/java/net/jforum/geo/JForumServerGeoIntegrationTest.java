package net.jforum.geo;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.jforum.JForumServer;
import net.jforum.util.preferences.SystemGlobals;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JForumServerGeoIntegrationTest {

    @TempDir
    static Path tempRoot;

    private static JForumServer server;
    private static HttpClient client;
    private static String baseUrl;
    private static String previousGeoDataDir;

    @BeforeAll
    static void startServer() throws Exception {
        Path sourceWebapp = JForumServer.detectWebappDir();
        Path isolatedWebapp = tempRoot.resolve("webapp");
        copyDirectory(sourceWebapp, isolatedWebapp);
        Files.deleteIfExists(isolatedWebapp.resolve("WEB-INF/config/jforum-custom.conf"));

        Path dataDir = tempRoot.resolve("data");
        previousGeoDataDir = System.getProperty(GeoPinStore.DATA_DIR_PROPERTY);
        System.setProperty(GeoPinStore.DATA_DIR_PROPERTY, dataDir.resolve("geo").toString());
        GeoPinStore.resetDefault();

        server = new JForumServer(0, isolatedWebapp, dataDir);
        server.start();
        assertTrue(server.getPort() > 0, "Server should bind to an ephemeral port");

        baseUrl = "http://127.0.0.1:" + server.getPort();
        client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @AfterAll
    static void stopServer() throws Exception {
        if (server != null) {
            server.stop();
        }
        if (previousGeoDataDir == null) {
            System.clearProperty(GeoPinStore.DATA_DIR_PROPERTY);
        } else {
            System.setProperty(GeoPinStore.DATA_DIR_PROPERTY, previousGeoDataDir);
        }
        GeoPinStore.resetDefault();
        SystemGlobals.reset();
    }

    @Test
    void forumsListRendersBootstrappedHsqldbForumWithGeoMapLink() throws Exception {
        HttpResponse<String> response = get("/forums/list.page");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Test Forum"), "Bootstrapped HSQLDB forum should appear");
        assertTrue(response.body().contains("Geo Map"), "Header should contain Geo Map link");
        assertTrue(response.body().contains("/geo/list.page"), "Header should link to /geo/list.page");
    }

    @Test
    void geoListRendersHubWithSvgMapAndSeedPins() throws Exception {
        HttpResponse<String> response = get("/geo/list.page");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Geospatial Hub"));
        assertTrue(response.body().contains("<svg "));
        assertTrue(response.body().contains("NASA Ames Research Center"));
        assertTrue(response.body().contains("Colosseum, Rome"));
    }

    @Test
    void geoConvertHandlesValidAndInvalidCoordinates() throws Exception {
        HttpResponse<String> ok = postForm("/geo/convert.page", Map.of(
                "module", "geo",
                "action", "convert",
                "lat", "41.8902",
                "lon", "12.4922"));
        assertEquals(200, ok.statusCode());
        assertTrue(ok.body().contains("id=\"coord-result\""), "Valid coordinate conversion should render result box");
        assertTrue(ok.body().contains("41.890200"));
        assertTrue(ok.body().contains("12.492200"));

        HttpResponse<String> invalid = postForm("/geo/convert.page", Map.of(
                "module", "geo",
                "action", "convert",
                "lat", "123.45",
                "lon", "12.4922"));
        assertEquals(200, invalid.statusCode());
        assertTrue(invalid.body().contains("Invalid coordinates"), "Out-of-range latitude should show validation error");
    }

    @Test
    void geoCalculateComputesDistanceBetweenTwoPoints() throws Exception {
        HttpResponse<String> response = postForm("/geo/calculate.page", Map.of(
                "module", "geo",
                "action", "calculate",
                "fromLat", "41.8902",
                "fromLon", "12.4922",
                "toLat", "37.4152",
                "toLon", "-122.0626"));
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("id=\"distance-result\""), "Distance calculation should render result box");
        assertTrue(response.body().contains("Great-Circle Distance"));
        assertTrue(response.body().contains("km"));
    }

    @Test
    void geoParseTrackAcceptsGpxContent() throws Exception {
        String sampleGpx = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<gpx version=\"1.1\"><trk><name>Test</name><trkseg>"
                + "<trkpt lat=\"41.8902\" lon=\"12.4922\"></trkpt>"
                + "<trkpt lat=\"41.9028\" lon=\"12.4964\"></trkpt>"
                + "</trkseg></trk></gpx>";

        HttpResponse<String> response = postForm("/geo/parseTrack.page", Map.of(
                "module", "geo",
                "action", "parseTrack",
                "trackFilename", "rome.gpx",
                "trackContent", sampleGpx));
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("id=\"track-result\""), "Track inspector should render result box");
    }

    @Test
    void geoAddPinPersistsAndAppearsInPinsJson() throws Exception {
        HttpResponse<String> addResp = postForm("/geo/addPin.page", Map.of(
                "module", "geo",
                "action", "addPin",
                "title", "Eiffel Tower",
                "description", "Paris landmark waypoint",
                "pinLat", "48.8584",
                "pinLon", "2.2945",
                "topicUrl", "/posts/list/1.page"));
        assertEquals(200, addResp.statusCode());
        assertTrue(addResp.body().contains("Eiffel Tower"));

        HttpResponse<String> jsonResp = get("/geo/pinsJson.page");
        assertEquals(200, jsonResp.statusCode());
        assertTrue(jsonResp.headers().firstValue("Content-Type").orElse("").contains("application/json"));

        ObjectMapper mapper = new ObjectMapper();
        List<GeoPin> pins = mapper.readValue(jsonResp.body(), new TypeReference<List<GeoPin>>() {});
        assertTrue(pins.size() >= 4);
        assertTrue(pins.stream().anyMatch(p -> "Eiffel Tower".equals(p.title())));
    }

    private static HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<String> postForm(String path, Map<String, String> params) throws Exception {
        StringBuilder form = new StringBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (form.length() > 0) {
                form.append('&');
            }
            form.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
            form.append('=');
            form.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(form.toString(), StandardCharsets.UTF_8))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static void copyDirectory(Path source, Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Path destDir = target.resolve(source.relativize(dir));
                Files.createDirectories(destDir);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Path destFile = target.resolve(source.relativize(file));
                Files.copy(file, destFile, StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
