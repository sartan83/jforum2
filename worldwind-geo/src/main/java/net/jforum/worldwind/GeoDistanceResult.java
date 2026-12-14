package net.jforum.worldwind;

public record GeoDistanceResult(
        double greatCircleMeters,
        double rhumbMeters,
        double initialAzimuthDegrees,
        double midpointLatitude,
        double midpointLongitude) {
}
