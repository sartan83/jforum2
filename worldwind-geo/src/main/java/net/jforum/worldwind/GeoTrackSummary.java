package net.jforum.worldwind;

import java.util.List;

public record GeoTrackSummary(
        String format,
        String name,
        int pointCount,
        double totalDistanceMeters,
        double minLat,
        double maxLat,
        double minLon,
        double maxLon,
        List<GeoPoint> points) {
}
