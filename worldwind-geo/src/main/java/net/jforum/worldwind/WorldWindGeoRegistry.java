package net.jforum.worldwind;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.OptionalDouble;
import java.util.ServiceLoader;

/**
 * Service locator for the WorldWindJava-backed {@link WorldWindGeoService}.
 */
public final class WorldWindGeoRegistry {

    private static volatile WorldWindGeoService instance;

    private WorldWindGeoRegistry() {
    }

    public static WorldWindGeoService get() {
        WorldWindGeoService current = instance;
        if (current == null) {
            synchronized (WorldWindGeoRegistry.class) {
                current = instance;
                if (current == null) {
                    current = ServiceLoader.load(WorldWindGeoService.class)
                            .findFirst()
                            .orElseGet(FallbackGeoService::new);
                    instance = current;
                }
            }
        }
        return current;
    }

    static final class FallbackGeoService implements WorldWindGeoService {
        private static final double EARTH_RADIUS_METERS = 6_371_008.8;

        @Override
        public boolean isValidCoordinate(double latitude, double longitude) {
            return !Double.isNaN(latitude) && !Double.isNaN(longitude)
                    && latitude >= -90.0 && latitude <= 90.0
                    && longitude >= -180.0 && longitude <= 180.0;
        }

        @Override
        public GeoDistanceResult computeDistance(GeoPoint from, GeoPoint to) {
            double lat1 = Math.toRadians(from.latitude());
            double lat2 = Math.toRadians(to.latitude());
            double dLat = lat2 - lat1;
            double dLon = Math.toRadians(to.longitude() - from.longitude());
            double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                    + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
            double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
            double dist = EARTH_RADIUS_METERS * c;
            double y = Math.sin(dLon) * Math.cos(lat2);
            double x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLon);
            double bearing = (Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0;
            return new GeoDistanceResult(
                    dist,
                    dist,
                    bearing,
                    (from.latitude() + to.latitude()) / 2.0,
                    (from.longitude() + to.longitude()) / 2.0);
        }

        @Override
        public GeoCoordResult convertCoordinates(double latitude, double longitude) {
            return new GeoCoordResult(
                    latitude,
                    longitude,
                    "PENDING_WORLDWIND",
                    "PENDING_WORLDWIND",
                    String.format("%.4f", latitude),
                    String.format("%.4f", longitude));
        }

        @Override
        public GeoTrackSummary parseTrack(String filename, InputStream content) throws IOException {
            return new GeoTrackSummary("UNKNOWN", filename, 0, 0.0, 0, 0, 0, 0, List.of());
        }

        @Override
        public OptionalDouble geoidOffsetMeters(double latitude, double longitude) {
            return OptionalDouble.empty();
        }
    }
}
