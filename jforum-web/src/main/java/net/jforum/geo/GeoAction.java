package net.jforum.geo;

import net.jforum.Command;
import net.jforum.JForumExecutionContext;
import net.jforum.util.legacy.commons.fileupload.FileItem;
import net.jforum.worldwind.GeoCoordResult;
import net.jforum.worldwind.GeoDistanceResult;
import net.jforum.worldwind.GeoPoint;
import net.jforum.worldwind.GeoTrackSummary;
import net.jforum.worldwind.WorldWindGeoRegistry;
import net.jforum.worldwind.WorldWindGeoService;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * JForum MVC action exposing the WorldWindJava-backed Geospatial Hub:
 * coordinate conversion, great-circle/rhumb distance calculation,
 * GPX/GeoJSON/KML track inspection, and geotagged forum pins.
 */
public class GeoAction extends Command {

    public static final String TEMPLATE_GEO_HUB = "geo.hub";

    private static final double METERS_PER_KM = 1000.0;
    private static final double METERS_PER_MILE = 1609.344;
    private static final double METERS_PER_NM = 1852.0;

    private final WorldWindGeoService geoService;
    private final GeoPinStore pinStore;

    public GeoAction() {
        this(WorldWindGeoRegistry.get(), GeoPinStore.getDefault());
    }

    GeoAction(WorldWindGeoService geoService, GeoPinStore pinStore) {
        this.geoService = geoService;
        this.pinStore = pinStore;
    }

    @Override
    public void list() {
        populateCommonDefaults(null, null, null, null, null);
        this.setTemplateName(TEMPLATE_GEO_HUB);
    }

    public void convert() {
        String latStr = firstParam("lat", "latitude");
        String lonStr = firstParam("lon", "longitude");
        this.context.put("convertLat", safeValue(latStr, "41.8902"));
        this.context.put("convertLon", safeValue(lonStr, "12.4922"));

        Double lat = parseDouble(latStr);
        Double lon = parseDouble(lonStr);
        GeoPoint highlight = null;

        if (lat == null || lon == null || !geoService.isValidCoordinate(lat, lon)) {
            this.context.put("convertError", "Invalid coordinates. Latitude must be between -90 and 90, longitude between -180 and 180.");
        } else {
            GeoCoordResult result = geoService.convertCoordinates(lat, lon);
            OptionalDouble geoidOffset = geoService.geoidOffsetMeters(lat, lon);
            this.context.put("coordResult", toCoordView(result, geoidOffset));
            highlight = new GeoPoint(lat, lon);
        }

        populateCommonDefaults(null, null, null, null, highlight);
        this.setTemplateName(TEMPLATE_GEO_HUB);
    }

    public void calculate() {
        String fromLatStr = firstParam("fromLat", "lat1");
        String fromLonStr = firstParam("fromLon", "lon1");
        String toLatStr = firstParam("toLat", "lat2");
        String toLonStr = firstParam("toLon", "lon2");

        this.context.put("fromLat", safeValue(fromLatStr, "41.8902"));
        this.context.put("fromLon", safeValue(fromLonStr, "12.4922"));
        this.context.put("toLat", safeValue(toLatStr, "37.4152"));
        this.context.put("toLon", safeValue(toLonStr, "-122.0626"));

        Double fromLat = parseDouble(fromLatStr);
        Double fromLon = parseDouble(fromLonStr);
        Double toLat = parseDouble(toLatStr);
        Double toLon = parseDouble(toLonStr);

        GeoPoint from = null;
        GeoPoint to = null;
        GeoPoint midpoint = null;

        if (fromLat == null || fromLon == null || toLat == null || toLon == null
                || !geoService.isValidCoordinate(fromLat, fromLon)
                || !geoService.isValidCoordinate(toLat, toLon)) {
            this.context.put("calcError", "Invalid coordinates. Both From and To points require valid latitude (-90..90) and longitude (-180..180).");
        } else {
            from = new GeoPoint(fromLat, fromLon);
            to = new GeoPoint(toLat, toLon);
            GeoDistanceResult dist = geoService.computeDistance(from, to);
            midpoint = new GeoPoint(dist.midpointLatitude(), dist.midpointLongitude());
            this.context.put("distanceResult", toDistanceView(dist));
        }

        populateCommonDefaults(from, to, midpoint, null, null);
        this.setTemplateName(TEMPLATE_GEO_HUB);
    }

    public void parseTrack() {
        String trackFilename = firstParam("trackFilename", "filename");
        String trackContent = this.request.getParameter("trackContent");
        Object uploadedObj = this.request.getObjectParameter("trackFile");

        GeoTrackSummary summary = null;
        try {
            if (uploadedObj instanceof FileItem fileItem && fileItem.getSize() > 0) {
                String name = fileItem.getName();
                if (name == null || name.isBlank()) {
                    name = (trackFilename == null || trackFilename.isBlank()) ? "upload.gpx" : trackFilename;
                }
                try (InputStream in = fileItem.getInputStream()) {
                    summary = geoService.parseTrack(name, in);
                }
            } else if (trackContent != null && !trackContent.isBlank()) {
                String name = inferTrackFilename(trackFilename, trackContent);
                this.context.put("trackContent", trackContent);
                this.context.put("trackFilename", name);
                try (InputStream in = new ByteArrayInputStream(trackContent.getBytes(StandardCharsets.UTF_8))) {
                    summary = geoService.parseTrack(name, in);
                }
            } else {
                this.context.put("trackError", "Please paste GPX, GeoJSON, or KML content or choose a track file to inspect.");
            }
        } catch (IOException | RuntimeException e) {
            this.context.put("trackError", "Failed to parse track: " + e.getMessage());
        }

        if (summary != null) {
            this.context.put("trackResult", toTrackView(summary));
        }

        populateCommonDefaults(null, null, null, summary, null);
        this.setTemplateName(TEMPLATE_GEO_HUB);
    }

    public void addPin() {
        String title = this.request.getParameter("title");
        String description = this.request.getParameter("description");
        String latStr = firstParam("pinLat", "lat", "latitude");
        String lonStr = firstParam("pinLon", "lon", "longitude");
        String topicUrl = this.request.getParameter("topicUrl");

        Double lat = parseDouble(latStr);
        Double lon = parseDouble(lonStr);
        GeoPoint highlight = null;

        if (title == null || title.isBlank()) {
            this.context.put("pinError", "Pin title is required.");
            preservePinForm(title, description, latStr, lonStr, topicUrl);
        } else if (lat == null || lon == null || !geoService.isValidCoordinate(lat, lon)) {
            this.context.put("pinError", "Invalid pin coordinates. Latitude must be -90..90 and longitude -180..180.");
            preservePinForm(title, description, latStr, lonStr, topicUrl);
        } else {
            String safeUrl = sanitizeTopicUrl(topicUrl);
            if (topicUrl != null && !topicUrl.isBlank() && safeUrl.isEmpty()) {
                this.context.put("pinError", "Topic URL must start with http://, https://, or /.");
                preservePinForm(title, description, latStr, lonStr, topicUrl);
            } else {
                GeoPin created = pinStore.add(title, description, lat, lon, safeUrl);
                this.context.put("pinSuccess", "Added pin \"" + created.title() + "\".");
                highlight = new GeoPoint(created.latitude(), created.longitude());
            }
        }

        populateCommonDefaults(null, null, null, null, highlight);
        this.setTemplateName(TEMPLATE_GEO_HUB);
    }

    public void pinsJson() {
        JForumExecutionContext.setContentType("application/json; charset=UTF-8");
        JForumExecutionContext.enableCustomContent(true);
        try {
            byte[] jsonBytes = pinStore.toJson().getBytes(StandardCharsets.UTF_8);
            this.response.setContentType("application/json; charset=UTF-8");
            this.response.setContentLength(jsonBytes.length);
            OutputStream out = this.response.getOutputStream();
            out.write(jsonBytes);
            out.flush();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to write pins JSON response", e);
        }
    }

    private void populateCommonDefaults(
            GeoPoint routeFrom,
            GeoPoint routeTo,
            GeoPoint routeMidpoint,
            GeoTrackSummary track,
            GeoPoint highlight) {

        putIfAbsent("convertLat", "41.8902");
        putIfAbsent("convertLon", "12.4922");
        putIfAbsent("fromLat", "41.8902");
        putIfAbsent("fromLon", "12.4922");
        putIfAbsent("toLat", "37.4152");
        putIfAbsent("toLon", "-122.0626");
        putIfAbsent("trackFilename", "sample.gpx");
        putIfAbsent("trackContent", "");
        putIfAbsent("pinTitle", "");
        putIfAbsent("pinDescription", "");
        putIfAbsent("pinLat", "");
        putIfAbsent("pinLon", "");
        putIfAbsent("pinTopicUrl", "");

        List<GeoPin> pins = pinStore.list();
        this.context.put("pins", toPinViews(pins));
        this.context.put("pinCount", pins.size());
        this.context.put("pageTitle", "Geospatial Hub - WorldWindJava");
        this.context.put("svgMap", GeoSvgMapBuilder.buildWorldMapSvg(
                pins, routeFrom, routeTo, routeMidpoint, track, highlight));
    }

    private void preservePinForm(String title, String description, String latStr, String lonStr, String topicUrl) {
        this.context.put("pinTitle", title == null ? "" : title);
        this.context.put("pinDescription", description == null ? "" : description);
        this.context.put("pinLat", latStr == null ? "" : latStr);
        this.context.put("pinLon", lonStr == null ? "" : lonStr);
        this.context.put("pinTopicUrl", topicUrl == null ? "" : topicUrl);
    }

    private void putIfAbsent(String key, Object defaultValue) {
        try {
            if (this.context.get(key) == null) {
                this.context.put(key, defaultValue);
            }
        } catch (Exception e) {
            this.context.put(key, defaultValue);
        }
    }

    private String firstParam(String... names) {
        for (String name : names) {
            String value = this.request.getParameter(name);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static String safeValue(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }

    static Double parseDouble(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            double val = Double.parseDouble(raw.trim());
            return Double.isFinite(val) ? val : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String sanitizeTopicUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || trimmed.startsWith("/")) {
            return trimmed;
        }
        return "";
    }

    static String inferTrackFilename(String explicitName, String content) {
        if (explicitName != null && !explicitName.isBlank()) {
            return explicitName.trim();
        }
        String trimmed = content == null ? "" : content.trim();
        if (trimmed.startsWith("{")) {
            return "track.geojson";
        }
        if (trimmed.contains("<kml")) {
            return "track.kml";
        }
        return "track.gpx";
    }

    static Map<String, Object> toCoordView(GeoCoordResult r, OptionalDouble geoidOffset) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("latitude", String.format(Locale.ROOT, "%.6f", r.latitude()));
        map.put("longitude", String.format(Locale.ROOT, "%.6f", r.longitude()));
        map.put("utm", r.utm());
        map.put("mgrs", r.mgrs());
        map.put("dmsLatitude", r.dmsLatitude());
        map.put("dmsLongitude", r.dmsLongitude());
        map.put("geoidOffset", geoidOffset.isPresent()
                ? String.format(Locale.ROOT, "%.2f m", geoidOffset.getAsDouble())
                : "Unavailable");
        return map;
    }

    static Map<String, Object> toDistanceView(GeoDistanceResult d) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("greatCircleMeters", String.format(Locale.ROOT, "%.1f", d.greatCircleMeters()));
        map.put("greatCircleKm", String.format(Locale.ROOT, "%.2f", d.greatCircleMeters() / METERS_PER_KM));
        map.put("greatCircleMiles", String.format(Locale.ROOT, "%.2f", d.greatCircleMeters() / METERS_PER_MILE));
        map.put("greatCircleNm", String.format(Locale.ROOT, "%.2f", d.greatCircleMeters() / METERS_PER_NM));
        map.put("rhumbMeters", String.format(Locale.ROOT, "%.1f", d.rhumbMeters()));
        map.put("rhumbKm", String.format(Locale.ROOT, "%.2f", d.rhumbMeters() / METERS_PER_KM));
        map.put("initialAzimuthDegrees", String.format(Locale.ROOT, "%.2f", d.initialAzimuthDegrees()));
        map.put("midpointLatitude", String.format(Locale.ROOT, "%.5f", d.midpointLatitude()));
        map.put("midpointLongitude", String.format(Locale.ROOT, "%.5f", d.midpointLongitude()));
        return map;
    }

    static Map<String, Object> toTrackView(GeoTrackSummary t) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("format", t.format());
        map.put("name", t.name());
        map.put("pointCount", t.pointCount());
        map.put("totalDistanceMeters", String.format(Locale.ROOT, "%.1f", t.totalDistanceMeters()));
        map.put("totalDistanceKm", String.format(Locale.ROOT, "%.2f", t.totalDistanceMeters() / METERS_PER_KM));
        map.put("minLat", String.format(Locale.ROOT, "%.5f", t.minLat()));
        map.put("maxLat", String.format(Locale.ROOT, "%.5f", t.maxLat()));
        map.put("minLon", String.format(Locale.ROOT, "%.5f", t.minLon()));
        map.put("maxLon", String.format(Locale.ROOT, "%.5f", t.maxLon()));
        return map;
    }

    static List<Map<String, Object>> toPinViews(List<GeoPin> pins) {
        List<Map<String, Object>> list = new ArrayList<>(pins.size());
        for (GeoPin pin : pins) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", pin.id());
            m.put("title", pin.title());
            m.put("description", pin.description());
            m.put("latitude", String.format(Locale.ROOT, "%.5f", pin.latitude()));
            m.put("longitude", String.format(Locale.ROOT, "%.5f", pin.longitude()));
            m.put("topicUrl", pin.topicUrl());
            m.put("createdAt", pin.createdAt());
            list.add(m);
        }
        return list;
    }
}
