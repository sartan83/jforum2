package gov.nasa.worldwind.util;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;

/**
 * Headless I/O utilities extracted from WorldWindJava.
 */
public class WWIO
{
    private WWIO()
    {
    }

    public static File getFileForLocalAddress(Object src)
    {
        if (WWUtil.isEmpty(src))
        {
            String message = Logging.getMessage("nullValue.SourceIsNull");
            Logging.logger().severe(message);
            throw new IllegalArgumentException(message);
        }

        if (src instanceof File f)
            return f;

        if (src instanceof URL url)
            return convertURLToFile(url);

        if (src instanceof URI uri)
            return convertURIToFile(uri);

        if (!(src instanceof String sourceName))
            return null;

        File file = new File(sourceName);
        if (file.exists())
            return file;

        try
        {
            return convertURIToFile(new URI(sourceName));
        }
        catch (URISyntaxException e)
        {
            return null;
        }
    }

    public static File convertURLToFile(URL url)
    {
        if (url == null)
            return null;
        try
        {
            return convertURIToFile(url.toURI());
        }
        catch (URISyntaxException e)
        {
            return new File(url.getPath());
        }
    }

    public static File convertURIToFile(URI uri)
    {
        if (uri == null || !"file".equalsIgnoreCase(uri.getScheme()))
            return null;
        return new File(uri);
    }

    public static void closeStream(Object stream, String name)
    {
        if (stream instanceof Closeable closeable)
        {
            try
            {
                closeable.close();
            }
            catch (IOException e)
            {
                Logging.logger().fine("Exception closing stream " + name + ": " + e.getMessage());
            }
        }
    }
}
