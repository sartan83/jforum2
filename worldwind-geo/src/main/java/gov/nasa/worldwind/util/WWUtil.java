package gov.nasa.worldwind.util;

/**
 * Headless string and object utilities extracted from WorldWindJava.
 */
public class WWUtil
{
    private WWUtil()
    {
    }

    public static boolean isEmpty(Object s)
    {
        if (s == null)
            return true;
        if (s instanceof String str)
            return str.isEmpty();
        if (s instanceof CharSequence cs)
            return cs.length() == 0;
        return false;
    }

    public static Integer makeInteger(String s)
    {
        if (isEmpty(s))
            return null;
        try
        {
            return Integer.valueOf(s.trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    public static Long makeLong(String s)
    {
        if (isEmpty(s))
            return null;
        try
        {
            return Long.valueOf(s.trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    public static Double makeDouble(String s)
    {
        if (isEmpty(s))
            return null;
        try
        {
            return Double.valueOf(s.trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }
}
