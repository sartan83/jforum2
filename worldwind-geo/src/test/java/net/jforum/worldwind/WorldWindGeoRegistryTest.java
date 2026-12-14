package net.jforum.worldwind;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorldWindGeoRegistryTest {

    @Test
    void registryReturnsWorkingService() {
        WorldWindGeoService service = WorldWindGeoRegistry.get();
        assertNotNull(service);
        assertTrue(service.isValidCoordinate(45.4642, 9.1900));
        assertFalse(service.isValidCoordinate(95.0, 0.0));
        GeoDistanceResult dist = service.computeDistance(
                new GeoPoint(45.4642, 9.1900),
                new GeoPoint(41.9028, 12.4964));
        assertTrue(dist.greatCircleMeters() > 450_000 && dist.greatCircleMeters() < 510_000);
    }
}
