package net.jforum.worldwind;

import gov.nasa.worldwind.util.EGM2008;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;

class WorldWindGeoServiceImplTest {

    private final WorldWindGeoServiceImpl service = new WorldWindGeoServiceImpl();

    @Test
    void registryLoadsRealWorldWindImplementation() {
        WorldWindGeoService loaded = WorldWindGeoRegistry.get();
        assertInstanceOf(WorldWindGeoServiceImpl.class, loaded);
    }

    @Test
    void isValidCoordinateChecksBoundsAndFiniteness() {
        assertTrue(service.isValidCoordinate(0.0, 0.0));
        assertTrue(service.isValidCoordinate(90.0, 180.0));
        assertTrue(service.isValidCoordinate(-90.0, -180.0));
        assertTrue(service.isValidCoordinate(45.4642, 9.1900));

        assertFalse(service.isValidCoordinate(90.0001, 0.0));
        assertFalse(service.isValidCoordinate(-90.0001, 0.0));
        assertFalse(service.isValidCoordinate(0.0, 180.0001));
        assertFalse(service.isValidCoordinate(0.0, -180.0001));
        assertFalse(service.isValidCoordinate(Double.NaN, 0.0));
        assertFalse(service.isValidCoordinate(0.0, Double.NaN));
        assertFalse(service.isValidCoordinate(Double.POSITIVE_INFINITY, 0.0));
        assertFalse(service.isValidCoordinate(0.0, Double.NEGATIVE_INFINITY));
    }

    @Test
    void computeDistanceMilanToRome() {
        GeoPoint milan = new GeoPoint(45.4642, 9.1900);
        GeoPoint rome = new GeoPoint(41.9028, 12.4964);

        GeoDistanceResult result = service.computeDistance(milan, rome);

        assertEquals(477_000.0, result.greatCircleMeters(), 3_000.0);
        assertTrue(result.rhumbMeters() >= result.greatCircleMeters() - 1.0);
        assertEquals(146.0, result.initialAzimuthDegrees(), 3.0);
        assertEquals(43.7, result.midpointLatitude(), 0.3);
        assertEquals(10.9, result.midpointLongitude(), 0.3);
    }

    @Test
    void computeDistanceSamePointIsZero() {
        GeoPoint p = new GeoPoint(45.4642, 9.1900);
        GeoDistanceResult result = service.computeDistance(p, p);
        assertEquals(0.0, result.greatCircleMeters(), 1e-6);
        assertEquals(0.0, result.rhumbMeters(), 1e-6);
    }

    @Test
    void computeDistanceRejectsInvalidInputs() {
        GeoPoint valid = new GeoPoint(45.0, 9.0);
        assertThrows(IllegalArgumentException.class, () -> service.computeDistance(null, valid));
        assertThrows(IllegalArgumentException.class, () -> service.computeDistance(valid, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.computeDistance(new GeoPoint(95.0, 0.0), valid));
    }

    @Test
    void convertCoordinatesMidLatitudeAndPolar() {
        GeoCoordResult milan = service.convertCoordinates(45.4642, 9.1900);
        assertEquals(45.4642, milan.latitude(), 1e-6);
        assertEquals(9.1900, milan.longitude(), 1e-6);
        assertTrue(milan.utm().startsWith("32 N"), "Expected UTM zone 32 N, got: " + milan.utm());
        assertTrue(milan.mgrs().startsWith("32T"), "Expected MGRS 32T, got: " + milan.mgrs());
        assertTrue(milan.dmsLatitude().contains("45"));
        assertTrue(milan.dmsLongitude().contains("9"));

        GeoCoordResult sydney = service.convertCoordinates(-33.8688, 151.2093);
        assertTrue(sydney.utm().startsWith("56 S"), "Expected UTM zone 56 S, got: " + sydney.utm());
        assertTrue(sydney.mgrs().startsWith("56H"), "Expected MGRS 56H, got: " + sydney.mgrs());

        GeoCoordResult northPole = service.convertCoordinates(88.5, 10.0);
        assertNotNull(northPole.utm());
        assertFalse(northPole.utm().isBlank());
        assertNotNull(northPole.mgrs());
        assertFalse(northPole.mgrs().isBlank());

        assertThrows(IllegalArgumentException.class, () -> service.convertCoordinates(-91.0, 0.0));
    }

    @Test
    void parseGpxTrack() throws IOException {
        String gpx = """
                <?xml version="1.0" encoding="UTF-8"?>
                <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
                  <trk>
                    <name>Alpine Ridge</name>
                    <trkseg>
                      <trkpt lat="45.0" lon="9.0"><ele>120.5</ele></trkpt>
                      <trkpt lat="45.1" lon="9.1"><ele>240.0</ele></trkpt>
                      <trkpt lat="45.2" lon="9.2"><ele>360.0</ele></trkpt>
                    </trkseg>
                  </trk>
                </gpx>
                """;

        GeoTrackSummary summary = service.parseTrack("ridge.gpx",
                new ByteArrayInputStream(gpx.getBytes(StandardCharsets.UTF_8)));

        assertEquals("GPX", summary.format());
        assertEquals("Alpine Ridge", summary.name());
        assertEquals(3, summary.pointCount());
        assertEquals(45.0, summary.minLat(), 1e-6);
        assertEquals(45.2, summary.maxLat(), 1e-6);
        assertEquals(9.0, summary.minLon(), 1e-6);
        assertEquals(9.2, summary.maxLon(), 1e-6);
        assertEquals(120.5, summary.points().get(0).elevationMeters(), 1e-6);
        assertTrue(summary.totalDistanceMeters() > 25_000.0 && summary.totalDistanceMeters() < 30_000.0);
    }

    @Test
    void parseGeoJsonTrack() throws IOException {
        String geojson = """
                {
                  "type": "FeatureCollection",
                  "features": [
                    {
                      "type": "Feature",
                      "properties": { "name": "Milan Loop" },
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [
                          [9.1900, 45.4642, 122.0],
                          [9.2000, 45.4742, 125.0],
                          [9.2100, 45.4642, 120.0]
                        ]
                      }
                    }
                  ]
                }
                """;

        GeoTrackSummary summary = service.parseTrack("loop.geojson",
                new ByteArrayInputStream(geojson.getBytes(StandardCharsets.UTF_8)));

        assertEquals("GEOJSON", summary.format());
        assertEquals("Milan Loop", summary.name());
        assertEquals(3, summary.pointCount());
        assertEquals(45.4642, summary.minLat(), 1e-6);
        assertEquals(45.4742, summary.maxLat(), 1e-6);
        assertEquals(9.1900, summary.minLon(), 1e-6);
        assertEquals(9.2100, summary.maxLon(), 1e-6);
        assertEquals(122.0, summary.points().get(0).elevationMeters(), 1e-6);
        assertTrue(summary.totalDistanceMeters() > 2_000.0 && summary.totalDistanceMeters() < 4_000.0);
    }

    @Test
    void parseKmlTrack() throws IOException {
        String kml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <kml xmlns="http://www.opengis.net/kml/2.2">
                  <Document>
                    <name>Como Shoreline</name>
                    <Placemark>
                      <LineString>
                        <coordinates>
                          9.0852,45.8081,200
                          9.1052,45.8281,210
                          9.1252,45.8481,215
                        </coordinates>
                      </LineString>
                    </Placemark>
                  </Document>
                </kml>
                """;

        GeoTrackSummary summary = service.parseTrack("como.kml",
                new ByteArrayInputStream(kml.getBytes(StandardCharsets.UTF_8)));

        assertEquals("KML", summary.format());
        assertEquals("Como Shoreline", summary.name());
        assertEquals(3, summary.pointCount());
        assertEquals(45.8081, summary.minLat(), 1e-6);
        assertEquals(45.8481, summary.maxLat(), 1e-6);
        assertEquals(9.0852, summary.minLon(), 1e-6);
        assertEquals(9.1252, summary.maxLon(), 1e-6);
        assertEquals(200.0, summary.points().get(0).elevationMeters(), 1e-6);
        assertTrue(summary.totalDistanceMeters() > 5_000.0 && summary.totalDistanceMeters() < 6_000.0);
    }

    @Test
    void parseTrackRejectsUnsupportedFormatOrNullStream() {
        assertThrows(IllegalArgumentException.class,
                () -> service.parseTrack("route.csv", new ByteArrayInputStream(new byte[0])));
        assertThrows(IllegalArgumentException.class,
                () -> service.parseTrack("route.gpx", null));
    }

    @Test
    void geoidOffsetUsesEgm2008WhenConfigured(@TempDir Path tempDir) throws IOException {
        String previous = System.getProperty("egm2008.data");
        try {
            System.clearProperty("egm2008.data");
            assertTrue(service.geoidOffsetMeters(45.0, 9.0).isEmpty());

            Path synthetic = tempDir.resolve("egm2008_synthetic.dat");
            ByteBuffer row = ByteBuffer.allocate(EGM2008.N_LAT_ROW_BYTES).order(ByteOrder.LITTLE_ENDIAN);
            try (FileOutputStream out = new FileOutputStream(synthetic.toFile())) {
                for (int r = 0; r < 10; r++) {
                    row.clear();
                    row.putFloat(1.0e6f);
                    for (int c = 0; c < EGM2008.N_DATA_COLS; c++) {
                        row.putFloat(15.25f);
                    }
                    row.putFloat(1.0e6f);
                    out.write(row.array());
                }
            }

            System.setProperty("egm2008.data", synthetic.toString());
            OptionalDouble offset = service.geoidOffsetMeters(89.9, 10.0);
            assertTrue(offset.isPresent());
            assertEquals(15.25, offset.getAsDouble(), 1e-3);

            assertTrue(service.geoidOffsetMeters(95.0, 0.0).isEmpty());
        } finally {
            if (previous == null) {
                System.clearProperty("egm2008.data");
            } else {
                System.setProperty("egm2008.data", previous);
            }
        }
    }
}
