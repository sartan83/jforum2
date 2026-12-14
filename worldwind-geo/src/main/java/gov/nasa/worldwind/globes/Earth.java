package gov.nasa.worldwind.globes;

import gov.nasa.worldwind.geom.Angle;

/**
 * WGS84 Earth ellipsoid constants and headless {@link Globe} implementation.
 */
public final class Earth implements Globe
{
    public static final double WGS84_EQUATORIAL_RADIUS = 6378137.0;
    public static final double WGS84_POLAR_RADIUS = 6356752.3;
    public static final double WGS84_ES = 0.00669437999013;
    public static final double WGS84_MEAN_RADIUS = 6371008.8;

    public static final Earth INSTANCE = new Earth();

    @Override
    public double getEquatorialRadius()
    {
        return WGS84_EQUATORIAL_RADIUS;
    }

    @Override
    public double getPolarRadius()
    {
        return WGS84_POLAR_RADIUS;
    }

    @Override
    public double getEccentricitySquared()
    {
        return WGS84_ES;
    }

    @Override
    public double getRadius()
    {
        return WGS84_EQUATORIAL_RADIUS;
    }

    @Override
    public double getRadiusAt(Angle latitude, Angle longitude)
    {
        if (latitude == null)
        {
            return WGS84_EQUATORIAL_RADIUS;
        }
        double sinLat = latitude.sin();
        double cosLat = latitude.cos();
        double a = WGS84_EQUATORIAL_RADIUS;
        double b = WGS84_POLAR_RADIUS;
        double num = (a * a * cosLat) * (a * a * cosLat) + (b * b * sinLat) * (b * b * sinLat);
        double den = (a * cosLat) * (a * cosLat) + (b * sinLat) * (b * sinLat);
        return Math.sqrt(num / den);
    }
}
