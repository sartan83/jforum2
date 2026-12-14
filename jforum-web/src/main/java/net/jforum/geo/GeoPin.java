package net.jforum.geo;

/**
 * Immutable geotagged forum location pin persisted by {@link GeoPinStore}.
 */
public record GeoPin(
        String id,
        String title,
        String description,
        double latitude,
        double longitude,
        String topicUrl,
        String createdAt) {
}
