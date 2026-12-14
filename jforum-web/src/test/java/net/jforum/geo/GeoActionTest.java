package net.jforum.geo;

import net.jforum.JForumServer;
import net.jforum.worldwind.GeoCoordResult;
import net.jforum.worldwind.GeoDistanceResult;
import net.jforum.worldwind.GeoPoint;
import net.jforum.worldwind.GeoTrackSummary;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoActionTest {

    @Test
    void parsesDoublesSafely() {
        assertEquals(41.8902, GeoAction.parseDouble(" 41.8902 "), 1e-6);
        assertEquals(-122.0626, GeoAction.parseDouble("-122.0626"), 1e-6);
        assertNull(GeoAction.parseDouble(""));
        assertNull(GeoAction.parseDouble("not-a-number"));
        assertNull(GeoAction.parseDouble("NaN"));
        assertNull(GeoAction.parseDouble("Infinity"));
    }

    @Test
    void sanitizesTopicUrls() {
        assertEquals("https://example.com/topic/1", GeoAction.sanitizeTopicUrl("https://example.com/topic/1"));
        assertEquals("http://localhost:8080/posts/list/1.page", GeoAction.sanitizeTopicUrl("http://localhost:8080/posts/list/1.page"));
        assertEquals("/posts/list/1.page", GeoAction.sanitizeTopicUrl("/posts/list/1.page"));
        assertEquals("", GeoAction.sanitizeTopicUrl("javascript:alert(1)"));
        assertEquals("", GeoAction.sanitizeTopicUrl("   "));
    }

    @Test
    void infersTrackFilenameFromContent() {
        assertEquals("custom.kml", GeoAction.inferTrackFilename("custom.kml", "<gpx/>"));
        assertEquals("track.geojson", GeoAction.inferTrackFilename("", "{\"type\":\"FeatureCollection\"}"));
        assertEquals("track.kml", GeoAction.inferTrackFilename(null, "<kml xmlns=\"http://www.opengis.net/kml/2.2\"></kml>"));
        assertEquals("track.gpx", GeoAction.inferTrackFilename(null, "<gpx version=\"1.1\"></gpx>"));
    }

    @Test
    void formatsCoordDistanceAndTrackViews() {
        GeoCoordResult coord = new GeoCoordResult(41.8902, 12.4922, "33T 291952 4640622", "33TTG9195240622", "41d 53m 24.7s N", "12d 29m 31.9s E");
        Map<String, Object> coordView = GeoAction.toCoordView(coord, OptionalDouble.of(48.35));
        assertEquals("41.890200", coordView.get("latitude"));
        assertEquals("48.35 m", coordView.get("geoidOffset"));

        Map<String, Object> noGeoid = GeoAction.toCoordView(coord, OptionalDouble.empty());
        assertEquals("Unavailable", noGeoid.get("geoidOffset"));

        GeoDistanceResult dist = new GeoDistanceResult(10000.0, 10050.0, 123.45, 40.0, 10.0);
        Map<String, Object> distView = GeoAction.toDistanceView(dist);
        assertEquals("10.00", distView.get("greatCircleKm"));
        assertEquals("10.05", distView.get("rhumbKm"));
        assertEquals("123.45", distView.get("initialAzimuthDegrees"));

        GeoTrackSummary track = new GeoTrackSummary("GPX", "demo.gpx", 2, 5400.0, 41.0, 42.0, 12.0, 13.0,
                List.of(new GeoPoint(41.0, 12.0), new GeoPoint(42.0, 13.0)));
        Map<String, Object> trackView = GeoAction.toTrackView(track);
        assertEquals("GPX", trackView.get("format"));
        assertEquals(2, trackView.get("pointCount"));
        assertEquals("5.40", trackView.get("totalDistanceKm"));
    }

    @Test
    void buildsEscapedOfflineSvgMap() {
        List<GeoPin> pins = List.of(new GeoPin("1", "Test <Pin> & Co", "Desc", 45.0, 9.0, "", "2026-01-01T00:00:00Z"));
        GeoTrackSummary track = new GeoTrackSummary("GPX", "route.gpx", 2, 1000.0, 44.0, 46.0, 8.0, 10.0,
                List.of(new GeoPoint(44.0, 8.0), new GeoPoint(46.0, 10.0)));

        String svg = GeoSvgMapBuilder.buildWorldMapSvg(
                pins,
                new GeoPoint(41.89, 12.49),
                new GeoPoint(37.41, -122.06),
                new GeoPoint(39.65, -54.78),
                track,
                new GeoPoint(51.47, 0.0));

        assertTrue(svg.startsWith("<svg "));
        assertTrue(svg.endsWith("</svg>"));
        assertTrue(svg.contains("Test &lt;Pin&gt; &amp; Co"));
        assertTrue(svg.contains("<polyline "));
        assertEquals(GeoSvgMapBuilder.WIDTH / 2.0, GeoSvgMapBuilder.lonToX(0.0), 1e-6);
        assertEquals(GeoSvgMapBuilder.HEIGHT / 2.0, GeoSvgMapBuilder.latToY(0.0), 1e-6);
    }

    @Test
    void resolvesServerPortFromCliArgs() {
        assertEquals(9090, JForumServer.resolvePort(new String[] {"--port", "9090"}));
        assertEquals(9191, JForumServer.resolvePort(new String[] {"--port=9191"}));
        assertEquals(JForumServer.DEFAULT_PORT, JForumServer.resolvePort(new String[] {"--port=invalid"}));
    }
}
