package net.jforum.worldwind;

public record GeoPoint(double latitude, double longitude, double elevationMeters) {
    public GeoPoint(double latitude, double longitude) {
        this(latitude, longitude, 0.0);
    }
}
