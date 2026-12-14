package net.jforum.worldwind;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import gov.nasa.worldwind.formats.gpx.GpxReader;
import gov.nasa.worldwind.geom.Angle;
import gov.nasa.worldwind.geom.LatLon;
import gov.nasa.worldwind.geom.Position;
import gov.nasa.worldwind.geom.Sector;
import gov.nasa.worldwind.geom.coords.MGRSCoord;
import gov.nasa.worldwind.geom.coords.UPSCoord;
import gov.nasa.worldwind.geom.coords.UTMCoord;
import gov.nasa.worldwind.globes.Earth;
import gov.nasa.worldwind.tracks.Track;
import gov.nasa.worldwind.tracks.TrackPoint;
import gov.nasa.worldwind.tracks.TrackSegment;
import gov.nasa.worldwind.util.EGM2008;
import gov.nasa.worldwind.util.Logging;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.logging.Level;

/**
 * {@link WorldWindGeoService} implementation backed by the extracted headless NASA WorldWindJava core.
 */
public class WorldWindGeoServiceImpl implements WorldWindGeoService {

    private static final double EARTH_MEAN_RADIUS_METERS = Earth.WGS84_MEAN_RADIUS;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private record CachedEgm(String path, EGM2008 instance) {
    }

    private volatile CachedEgm cachedEgm;

    @Override
    public boolean isValidCoordinate(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
                && latitude >= -90.0 && latitude <= 90.0
                && longitude >= -180.0 && longitude <= 180.0;
    }

    @Override
    public GeoDistanceResult computeDistance(GeoPoint from, GeoPoint to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("from and to points must not be null");
        }
        validateCoordinate(from.latitude(), from.longitude());
        validateCoordinate(to.latitude(), to.longitude());

        LatLon p1 = LatLon.fromDegrees(from.latitude(), from.longitude());
        LatLon p2 = LatLon.fromDegrees(to.latitude(), to.longitude());

        double greatCircleMeters = LatLon.greatCircleDistance(p1, p2).radians * EARTH_MEAN_RADIUS_METERS;
        double rhumbMeters = LatLon.rhumbDistance(p1, p2).radians * EARTH_MEAN_RADIUS_METERS;

        double rawAzimuth = LatLon.greatCircleAzimuth(p1, p2).degrees;
        double initialAzimuthDegrees = ((rawAzimuth % 360.0) + 360.0) % 360.0;

        LatLon midpoint = LatLon.interpolateGreatCircle(0.5, p1, p2);
        return new GeoDistanceResult(
                greatCircleMeters,
                rhumbMeters,
                initialAzimuthDegrees,
                midpoint.getLatitude().degrees,
                midpoint.getLongitude().degrees);
    }

    @Override
    public GeoCoordResult convertCoordinates(double latitude, double longitude) {
        validateCoordinate(latitude, longitude);

        Angle lat = Angle.fromDegreesLatitude(latitude);
        Angle lon = Angle.fromDegreesLongitude(longitude);

        String utmString;
        if (latitude >= -80.0 && latitude <= 84.0) {
            UTMCoord utm = UTMCoord.fromLatLon(lat, lon);
            utmString = utm.toString();
        } else {
            UPSCoord ups = UPSCoord.fromLatLon(lat, lon);
            utmString = ups.toString();
        }

        MGRSCoord mgrs = MGRSCoord.fromLatLon(lat, lon);
        return new GeoCoordResult(
                latitude,
                longitude,
                utmString,
                mgrs.toString().trim(),
                lat.toDMSString(),
                lon.toDMSString());
    }

    @Override
    public GeoTrackSummary parseTrack(String filename, InputStream content) throws IOException {
        if (content == null) {
            throw new IllegalArgumentException("Track content stream must not be null");
        }

        String lowerName = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".gpx")) {
            return parseGpx(filename, content);
        }
        if (lowerName.endsWith(".geojson") || lowerName.endsWith(".json")) {
            return parseGeoJson(filename, content);
        }
        if (lowerName.endsWith(".kml")) {
            return parseKml(filename, content);
        }

        throw new IllegalArgumentException("Unsupported track format for file: " + filename);
    }

    @Override
    public OptionalDouble geoidOffsetMeters(double latitude, double longitude) {
        if (!isValidCoordinate(latitude, longitude)) {
            return OptionalDouble.empty();
        }

        String dataPath = resolveEgmDataPath();
        if (dataPath == null) {
            return OptionalDouble.empty();
        }

        EGM2008 egm = getOrCreateEgm(dataPath);
        if (!egm.isEGMDataAvailable()) {
            return OptionalDouble.empty();
        }

        try {
            return OptionalDouble.of(egm.getOffset(latitude, longitude));
        } catch (IOException e) {
            Logging.logger().log(Level.WARNING, "Failed to read EGM2008 geoid offset", e);
            return OptionalDouble.empty();
        }
    }

    private GeoTrackSummary parseGpx(String filename, InputStream content) throws IOException {
        try {
            GpxReader reader = new GpxReader();
            reader.readStream(content);

            List<GeoPoint> points = new ArrayList<>();
            String trackName = null;

            for (Track track : reader.getTracks()) {
                if (trackName == null && track.getName() != null && !track.getName().isBlank()) {
                    trackName = track.getName().trim();
                }
                for (TrackSegment segment : track.getSegments()) {
                    for (TrackPoint tp : segment.getPoints()) {
                        Position pos = tp.getPosition();
                        if (pos != null) {
                            points.add(new GeoPoint(
                                    pos.getLatitude().degrees,
                                    pos.getLongitude().degrees,
                                    pos.getElevation()));
                        }
                    }
                }
            }

            return buildSummary("GPX", trackName != null ? trackName : defaultTrackName(filename), points);
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("Failed to parse GPX track: " + filename, e);
        }
    }

    private GeoTrackSummary parseGeoJson(String filename, InputStream content) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(content);
        if (root == null || root.isMissingNode()) {
            throw new IOException("Empty GeoJSON content: " + filename);
        }

        List<GeoPoint> points = new ArrayList<>();
        String[] nameHolder = new String[1];
        extractGeoJsonNode(root, points, nameHolder);

        String trackName = nameHolder[0] != null ? nameHolder[0] : defaultTrackName(filename);
        return buildSummary("GEOJSON", trackName, points);
    }

    private void extractGeoJsonNode(JsonNode node, List<GeoPoint> points, String[] nameHolder) {
        if (node == null || !node.isObject()) {
            return;
        }

        if (nameHolder[0] == null) {
            JsonNode props = node.get("properties");
            if (props != null && props.hasNonNull("name") && !props.get("name").asText().isBlank()) {
                nameHolder[0] = props.get("name").asText().trim();
            } else if (node.hasNonNull("name") && !node.get("name").asText().isBlank()) {
                nameHolder[0] = node.get("name").asText().trim();
            }
        }

        String type = node.hasNonNull("type") ? node.get("type").asText() : "";
        switch (type) {
            case "FeatureCollection" -> {
                JsonNode features = node.get("features");
                if (features != null && features.isArray()) {
                    for (JsonNode feature : features) {
                        extractGeoJsonNode(feature, points, nameHolder);
                    }
                }
            }
            case "Feature" -> extractGeoJsonNode(node.get("geometry"), points, nameHolder);
            case "GeometryCollection" -> {
                JsonNode geometries = node.get("geometries");
                if (geometries != null && geometries.isArray()) {
                    for (JsonNode geom : geometries) {
                        extractGeoJsonNode(geom, points, nameHolder);
                    }
                }
            }
            case "Point" -> addGeoJsonPosition(node.get("coordinates"), points);
            case "MultiPoint", "LineString" -> addGeoJsonPositionList(node.get("coordinates"), points);
            case "MultiLineString", "Polygon" -> {
                JsonNode coords = node.get("coordinates");
                if (coords != null && coords.isArray()) {
                    for (JsonNode ringOrLine : coords) {
                        addGeoJsonPositionList(ringOrLine, points);
                    }
                }
            }
            case "MultiPolygon" -> {
                JsonNode coords = node.get("coordinates");
                if (coords != null && coords.isArray()) {
                    for (JsonNode polygon : coords) {
                        if (polygon != null && polygon.isArray()) {
                            for (JsonNode ring : polygon) {
                                addGeoJsonPositionList(ring, points);
                            }
                        }
                    }
                }
            }
            default -> {
                // Ignore unsupported GeoJSON node types
            }
        }
    }

    private void addGeoJsonPositionList(JsonNode arrayNode, List<GeoPoint> points) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return;
        }
        for (JsonNode coord : arrayNode) {
            addGeoJsonPosition(coord, points);
        }
    }

    private void addGeoJsonPosition(JsonNode coord, List<GeoPoint> points) {
        if (coord == null || !coord.isArray() || coord.size() < 2) {
            return;
        }
        double lon = coord.get(0).asDouble();
        double lat = coord.get(1).asDouble();
        double elev = coord.size() >= 3 && coord.get(2).isNumber() ? coord.get(2).asDouble() : 0.0;
        if (isValidCoordinate(lat, lon)) {
            points.add(new GeoPoint(lat, lon, elev));
        }
    }

    private GeoTrackSummary parseKml(String filename, InputStream content) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(content);
            Element root = doc.getDocumentElement();

            String trackName = extractFirstKmlName(root);
            List<GeoPoint> points = new ArrayList<>();

            NodeList coordNodes = doc.getElementsByTagNameNS("*", "coordinates");
            for (int i = 0; i < coordNodes.getLength(); i++) {
                String text = coordNodes.item(i).getTextContent();
                if (text != null) {
                    parseKmlCoordinatesText(text, points);
                }
            }

            NodeList gxCoordNodes = doc.getElementsByTagNameNS("*", "coord");
            for (int i = 0; i < gxCoordNodes.getLength(); i++) {
                String text = gxCoordNodes.item(i).getTextContent();
                if (text != null) {
                    parseKmlGxCoord(text, points);
                }
            }

            return buildSummary("KML", trackName != null ? trackName : defaultTrackName(filename), points);
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("Failed to parse KML track: " + filename, e);
        }
    }

    private String extractFirstKmlName(Element root) {
        if (root == null) {
            return null;
        }
        NodeList names = root.getElementsByTagNameNS("*", "name");
        for (int i = 0; i < names.getLength(); i++) {
            Node node = names.item(i);
            String text = node.getTextContent();
            if (text != null && !text.isBlank()) {
                return text.trim();
            }
        }
        return null;
    }

    private void parseKmlCoordinatesText(String text, List<GeoPoint> points) {
        String[] tuples = text.trim().split("\\s+");
        for (String tuple : tuples) {
            if (tuple.isEmpty()) {
                continue;
            }
            String[] parts = tuple.split(",");
            if (parts.length < 2) {
                continue;
            }
            try {
                double lon = Double.parseDouble(parts[0].trim());
                double lat = Double.parseDouble(parts[1].trim());
                double elev = parts.length >= 3 && !parts[2].isBlank()
                        ? Double.parseDouble(parts[2].trim())
                        : 0.0;
                if (isValidCoordinate(lat, lon)) {
                    points.add(new GeoPoint(lat, lon, elev));
                }
            } catch (NumberFormatException ignored) {
                // Skip malformed coordinate token
            }
        }
    }

    private void parseKmlGxCoord(String text, List<GeoPoint> points) {
        String[] parts = text.trim().split("\\s+");
        if (parts.length < 2) {
            return;
        }
        try {
            double lon = Double.parseDouble(parts[0]);
            double lat = Double.parseDouble(parts[1]);
            double elev = parts.length >= 3 ? Double.parseDouble(parts[2]) : 0.0;
            if (isValidCoordinate(lat, lon)) {
                points.add(new GeoPoint(lat, lon, elev));
            }
        } catch (NumberFormatException ignored) {
            // Skip malformed gx:coord token
        }
    }

    private GeoTrackSummary buildSummary(String format, String name, List<GeoPoint> points) {
        if (points.isEmpty()) {
            return new GeoTrackSummary(format, name, 0, 0.0, 0.0, 0.0, 0.0, 0.0, List.of());
        }

        List<LatLon> latLons = new ArrayList<>(points.size());
        double totalDistanceMeters = 0.0;
        LatLon prev = null;

        for (GeoPoint pt : points) {
            LatLon current = LatLon.fromDegrees(pt.latitude(), pt.longitude());
            latLons.add(current);
            if (prev != null) {
                totalDistanceMeters += LatLon.greatCircleDistance(prev, current).radians * EARTH_MEAN_RADIUS_METERS;
            }
            prev = current;
        }

        Sector sector = Sector.boundingSector(latLons);
        return new GeoTrackSummary(
                format,
                name,
                points.size(),
                totalDistanceMeters,
                sector.getMinLatitude().degrees,
                sector.getMaxLatitude().degrees,
                sector.getMinLongitude().degrees,
                sector.getMaxLongitude().degrees,
                List.copyOf(points));
    }

    private void validateCoordinate(double latitude, double longitude) {
        if (!isValidCoordinate(latitude, longitude)) {
            throw new IllegalArgumentException(
                    "Invalid coordinate: latitude=" + latitude + ", longitude=" + longitude);
        }
    }

    private String defaultTrackName(String filename) {
        return filename == null || filename.isBlank() ? "track" : filename;
    }

    private String resolveEgmDataPath() {
        String prop = System.getProperty("egm2008.data");
        if (prop != null && !prop.isBlank()) {
            File f = new File(prop.trim());
            if (f.isFile()) {
                return f.getAbsolutePath();
            }
        }
        String env = System.getenv("EGM2008_DATA");
        if (env != null && !env.isBlank()) {
            File f = new File(env.trim());
            if (f.isFile()) {
                return f.getAbsolutePath();
            }
        }
        return null;
    }

    private EGM2008 getOrCreateEgm(String dataPath) {
        CachedEgm current = this.cachedEgm;
        if (current != null && current.path().equals(dataPath)) {
            return current.instance();
        }
        synchronized (this) {
            current = this.cachedEgm;
            if (current != null && current.path().equals(dataPath)) {
                return current.instance();
            }
            EGM2008 created = new EGM2008(dataPath);
            this.cachedEgm = new CachedEgm(dataPath, created);
            return created;
        }
    }
}
