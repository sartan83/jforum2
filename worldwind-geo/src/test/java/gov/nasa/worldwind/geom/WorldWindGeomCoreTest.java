package gov.nasa.worldwind.geom;

import gov.nasa.worldwind.geom.coords.MGRSCoord;
import gov.nasa.worldwind.geom.coords.TMCoord;
import gov.nasa.worldwind.geom.coords.UPSCoord;
import gov.nasa.worldwind.geom.coords.UTMCoord;
import gov.nasa.worldwind.globes.Earth;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WorldWindGeomCoreTest {

    @Test
    void angleConversionsAndNormalization() {
        Angle a = Angle.fromDegrees(45.5);
        assertEquals(45.5, a.degrees, 1e-9);
        assertEquals(Math.toRadians(45.5), a.radians, 1e-9);
        assertTrue(a.toDMSString().contains("45"));
        assertEquals(-90.0, Angle.normalizedLongitude(Angle.fromDegrees(270.0)).degrees, 1e-9);
        assertEquals(90.0, Angle.normalizedLatitude(Angle.fromDegrees(90.0)).degrees, 1e-9);
    }

    @Test
    void latLonGreatCircleRhumbAndInterpolation() {
        LatLon nyc = LatLon.fromDegrees(40.7128, -74.0060);
        LatLon london = LatLon.fromDegrees(51.5074, -0.1278);

        double gcMeters = LatLon.greatCircleDistance(nyc, london).radians * Earth.WGS84_MEAN_RADIUS;
        double rhumbMeters = LatLon.rhumbDistance(nyc, london).radians * Earth.WGS84_MEAN_RADIUS;

        assertEquals(5_570_000.0, gcMeters, 20_000.0);
        assertTrue(rhumbMeters > gcMeters, "Rhumb line across Atlantic should exceed great-circle distance");

        LatLon mid = LatLon.interpolateGreatCircle(0.5, nyc, london);
        assertTrue(mid.getLatitude().degrees > 51.0, "Transatlantic great-circle midpoint arches north");
        assertTrue(mid.getLongitude().degrees > -45.0 && mid.getLongitude().degrees < -35.0);
    }

    @Test
    void sectorBoundingAndContainment() {
        List<LatLon> pts = List.of(
                LatLon.fromDegrees(41.9, 12.5),
                LatLon.fromDegrees(45.5, 9.2),
                LatLon.fromDegrees(43.8, 11.2));

        Sector sector = Sector.boundingSector(pts);
        assertEquals(41.9, sector.getMinLatitude().degrees, 1e-9);
        assertEquals(45.5, sector.getMaxLatitude().degrees, 1e-9);
        assertEquals(9.2, sector.getMinLongitude().degrees, 1e-9);
        assertEquals(12.5, sector.getMaxLongitude().degrees, 1e-9);
        assertTrue(sector.contains(LatLon.fromDegrees(43.8, 11.2)));
        assertFalse(sector.contains(LatLon.fromDegrees(48.8, 2.3)));

        Sector other = Sector.fromDegrees(44.0, 46.0, 10.0, 14.0);
        assertTrue(sector.intersects(other));
        Sector union = sector.union(other);
        assertEquals(41.9, union.getMinLatitude().degrees, 1e-9);
        assertEquals(46.0, union.getMaxLatitude().degrees, 1e-9);
        assertEquals(9.2, union.getMinLongitude().degrees, 1e-9);
        assertEquals(14.0, union.getMaxLongitude().degrees, 1e-9);
    }

    @Test
    void utmCoordRoundTrip() {
        Angle lat = Angle.fromDegrees(45.4642);
        Angle lon = Angle.fromDegrees(9.1900);

        UTMCoord utm = UTMCoord.fromLatLon(lat, lon);
        assertEquals(32, utm.getZone());

        UTMCoord roundTrip = UTMCoord.fromUTM(utm.getZone(), utm.getHemisphere(), utm.getEasting(), utm.getNorthing());
        assertEquals(lat.degrees, roundTrip.getLatitude().degrees, 1e-5);
        assertEquals(lon.degrees, roundTrip.getLongitude().degrees, 1e-5);
    }

    @Test
    void mgrsCoordRoundTrip() {
        Angle lat = Angle.fromDegrees(41.9028);
        Angle lon = Angle.fromDegrees(12.4964);

        MGRSCoord mgrs = MGRSCoord.fromLatLon(lat, lon);
        assertTrue(mgrs.toString().startsWith("33T"));

        MGRSCoord parsed = MGRSCoord.fromString(mgrs.toString(), null);
        assertEquals(lat.degrees, parsed.getLatitude().degrees, 1e-4);
        assertEquals(lon.degrees, parsed.getLongitude().degrees, 1e-4);
    }

    @Test
    void upsAndTmCoordConversions() {
        UPSCoord ups = UPSCoord.fromLatLon(Angle.fromDegrees(86.0), Angle.fromDegrees(25.0));
        assertNotNull(ups.toString());
        UPSCoord upsBack = UPSCoord.fromUPS(ups.getHemisphere(), ups.getEasting(), ups.getNorthing(), null);
        assertEquals(86.0, upsBack.getLatitude().degrees, 1e-4);

        TMCoord tm = TMCoord.fromLatLon(Angle.fromDegrees(45.0), Angle.fromDegrees(9.0),
                null, null, null, Angle.ZERO, Angle.fromDegrees(9.0), 500_000.0, 0.0, 0.9996);
        assertEquals(500_000.0, tm.getEasting(), 1.0);
    }

    @Test
    void vec4MatrixQuaternionLinePlane() {
        Vec4 a = new Vec4(1, 0, 0);
        Vec4 b = new Vec4(0, 1, 0);
        assertEquals(new Vec4(0, 0, 1), a.cross3(b));
        assertEquals(0.0, a.dot3(b), 1e-9);

        Matrix rotZ90 = Matrix.fromRotationZ(Angle.POS90);
        Vec4 rotated = a.transformBy4(rotZ90);
        assertEquals(0.0, rotated.x, 1e-9);
        assertEquals(1.0, rotated.y, 1e-9);

        Quaternion q = Quaternion.fromAxisAngle(Angle.POS90, Vec4.UNIT_Z);
        Matrix fromQ = Matrix.fromQuaternion(q);
        Vec4 rotatedQ = a.transformBy4(fromQ);
        assertEquals(0.0, rotatedQ.x, 1e-9);
        assertEquals(1.0, rotatedQ.y, 1e-9);

        Plane xy = new Plane(0, 0, 1, 0);
        Line ray = new Line(new Vec4(2, 3, 5), new Vec4(0, 0, -1));
        Vec4 hit = xy.intersect(ray);
        assertNotNull(hit);
        assertEquals(2.0, hit.x, 1e-9);
        assertEquals(3.0, hit.y, 1e-9);
        assertEquals(0.0, hit.z, 1e-9);
    }
}
