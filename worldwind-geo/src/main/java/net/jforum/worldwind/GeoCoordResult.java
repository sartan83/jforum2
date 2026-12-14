package net.jforum.worldwind;

public record GeoCoordResult(
        double latitude,
        double longitude,
        String utm,
        String mgrs,
        String dmsLatitude,
        String dmsLongitude) {
}
