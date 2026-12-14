package gov.nasa.worldwind.util;

/**
 * Headless math utilities extracted from WorldWindJava.
 */
public class WWMath
{
    public static final double SECOND_TO_MILLIS = 1000.0;
    public static final double MINUTE_TO_MILLIS = 60.0 * SECOND_TO_MILLIS;
    public static final double HOUR_TO_MILLIS = 60.0 * MINUTE_TO_MILLIS;
    public static final double DAY_TO_MILLIS = 24.0 * HOUR_TO_MILLIS;

    public static final double METERS_TO_KILOMETERS = 1e-3;
    public static final double METERS_TO_MILES = 0.000621371192;
    public static final double METERS_TO_NAUTICAL_MILES = 0.000539956803;
    public static final double METERS_TO_FEET = 3.280839895;

    private WWMath()
    {
    }

    public static double clamp(double v, double min, double max)
    {
        return v < min ? min : (v > max ? max : v);
    }

    public static int clamp(int v, int min, int max)
    {
        return v < min ? min : (v > max ? max : v);
    }

    public static double mix(double a, double x, double y)
    {
        double t = clamp(a, 0d, 1d);
        return x + t * (y - x);
    }

    public static double smoothStep(double min, double max, double value)
    {
        if (value <= min)
            return 0d;
        if (value >= max)
            return 1d;
        double t = (value - min) / (max - min);
        return t * t * (3d - 2d * t);
    }

    public static double computeInterpolationFactor(double v, double x, double y)
    {
        return clamp((v - x) / (y - x), 0d, 1d);
    }
}
