package net.jforum.worldwind;

import java.io.IOException;
import java.io.InputStream;
import java.util.OptionalDouble;

/**
 * Headless geospatial service contract backed by NASA WorldWindJava core classes.
 */
public interface WorldWindGeoService {

    boolean isValidCoordinate(double latitude, double longitude);

    GeoDistanceResult computeDistance(GeoPoint from, GeoPoint to);

    GeoCoordResult convertCoordinates(double latitude, double longitude);

    GeoTrackSummary parseTrack(String filename, InputStream content) throws IOException;

    OptionalDouble geoidOffsetMeters(double latitude, double longitude);
}
