package gov.nasa.worldwind.globes;

import gov.nasa.worldwind.geom.Angle;
import gov.nasa.worldwind.geom.LatLon;

/**
 * Minimal headless representation of an ellipsoidal globe for coordinate conversions.
 */
public interface Globe
{
    double getEquatorialRadius();

    double getPolarRadius();

    double getEccentricitySquared();

    double getRadius();

    double getRadiusAt(Angle latitude, Angle longitude);

    default double getRadiusAt(LatLon location)
    {
        return getRadiusAt(location.getLatitude(), location.getLongitude());
    }
}
