package net.jforum.geo;

import net.jforum.worldwind.GeoPoint;
import net.jforum.worldwind.GeoTrackSummary;

import java.util.List;
import java.util.Locale;

/**
 * Builds a self-contained offline inline SVG map plotting forum pins,
 * optional distance routes, and parsed GPX/GeoJSON/KML tracks.
 */
public final class GeoSvgMapBuilder {

    public static final int WIDTH = 840;
    public static final int HEIGHT = 420;

    // Simplified continent polygons (lon, lat pairs) for crisp offline context
    private static final double[][][] CONTINENTS = new double[][][] {
            // North America
            {{-168, 66}, {-140, 70}, {-120, 69}, {-95, 68}, {-80, 62}, {-60, 50}, {-66, 44},
             {-75, 35}, {-81, 25}, {-90, 29}, {-97, 26}, {-88, 15}, {-80, 9}, {-85, 11},
             {-105, 20}, {-117, 32}, {-125, 48}, {-140, 60}, {-165, 60}},
            // South America
            {{-80, 9}, {-62, 10}, {-50, 0}, {-35, -6}, {-39, -15}, {-48, -26}, {-58, -38},
             {-68, -55}, {-75, -50}, {-72, -35}, {-70, -18}, {-81, -5}},
            // Europe
            {{-10, 36}, {-9, 43}, {-2, 43}, {-5, 48}, {2, 51}, {8, 54}, {10, 58}, {5, 61},
             {15, 68}, {28, 70}, {40, 66}, {45, 55}, {38, 46}, {29, 41}, {23, 37}, {15, 38},
             {12, 44}, {5, 43}, {0, 39}},
            // Africa
            {{-17, 15}, {-13, 28}, {-6, 36}, {10, 37}, {25, 32}, {33, 31}, {43, 12}, {51, 11},
             {40, -5}, {35, -24}, {20, -35}, {14, -22}, {12, -6}, {9, 4}, {-8, 5}},
            // Asia
            {{40, 66}, {70, 72}, {105, 76}, {140, 72}, {170, 66}, {162, 55}, {140, 52},
             {135, 44}, {128, 35}, {122, 31}, {114, 22}, {105, 10}, {100, 14}, {92, 21},
             {80, 8}, {72, 21}, {66, 25}, {56, 26}, {48, 30}, {36, 36}, {42, 42}},
            // Australia
            {{114, -22}, {122, -17}, {132, -12}, {142, -11}, {153, -27}, {148, -38},
             {137, -35}, {128, -32}, {115, -34}},
            // Greenland
            {{-52, 60}, {-42, 60}, {-20, 70}, {-24, 82}, {-50, 82}, {-65, 76}, {-55, 68}}
    };

    private GeoSvgMapBuilder() {
    }

    public static String buildWorldMapSvg(
            List<GeoPin> pins,
            GeoPoint routeFrom,
            GeoPoint routeTo,
            GeoPoint routeMidpoint,
            GeoTrackSummary track,
            GeoPoint highlightPoint) {

        StringBuilder svg = new StringBuilder(4096);
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ")
                .append(WIDTH).append(' ').append(HEIGHT)
                .append("\" width=\"100%\" style=\"max-width:840px;height:auto;border:1px solid #8aa4bf;border-radius:4px;background:#e8f2fa;display:block;\">\n");

        // Ocean background gradient
        svg.append("  <defs>\n")
                .append("    <linearGradient id=\"oceanGrad\" x1=\"0\" y1=\"0\" x2=\"0\" y2=\"1\">\n")
                .append("      <stop offset=\"0%\" stop-color=\"#dfeefb\"/>\n")
                .append("      <stop offset=\"100%\" stop-color=\"#c7dff4\"/>\n")
                .append("    </linearGradient>\n")
                .append("  </defs>\n")
                .append("  <rect x=\"0\" y=\"0\" width=\"").append(WIDTH).append("\" height=\"").append(HEIGHT)
                .append("\" fill=\"url(#oceanGrad)\"/>\n");

        // Graticule grid every 30 degrees
        svg.append("  <g stroke=\"#aac4dc\" stroke-width=\"0.7\" stroke-dasharray=\"3,3\">\n");
        for (int lon = -150; lon <= 150; lon += 30) {
            double x = lonToX(lon);
            svg.append(String.format(Locale.ROOT,
                    "    <line x1=\"%.1f\" y1=\"0\" x2=\"%.1f\" y2=\"%d\"/>\n", x, x, HEIGHT));
        }
        for (int lat = -60; lat <= 60; lat += 30) {
            double y = latToY(lat);
            svg.append(String.format(Locale.ROOT,
                    "    <line x1=\"0\" y1=\"%.1f\" x2=\"%d\" y2=\"%.1f\"/>\n", y, WIDTH, y));
        }
        svg.append("  </g>\n");

        // Equator and Prime Meridian
        svg.append("  <g stroke=\"#7b9ec0\" stroke-width=\"1\">\n")
                .append(String.format(Locale.ROOT, "    <line x1=\"0\" y1=\"%.1f\" x2=\"%d\" y2=\"%.1f\"/>\n",
                        latToY(0), WIDTH, latToY(0)))
                .append(String.format(Locale.ROOT, "    <line x1=\"%.1f\" y1=\"0\" x2=\"%.1f\" y2=\"%d\"/>\n",
                        lonToX(0), lonToX(0), HEIGHT))
                .append("  </g>\n");

        // Simplified continents
        svg.append("  <g fill=\"#d7e4ce\" stroke=\"#9ab08e\" stroke-width=\"1\">\n");
        for (double[][] polygon : CONTINENTS) {
            svg.append("    <polygon points=\"");
            for (int i = 0; i < polygon.length; i++) {
                if (i > 0) {
                    svg.append(' ');
                }
                svg.append(String.format(Locale.ROOT, "%.1f,%.1f",
                        lonToX(polygon[i][0]), latToY(polygon[i][1])));
            }
            svg.append("\"/>\n");
        }
        svg.append("  </g>\n");

        // Parsed track bounding box & polyline
        if (track != null && track.points() != null && !track.points().isEmpty()) {
            double minX = lonToX(track.minLon());
            double maxX = lonToX(track.maxLon());
            double minY = latToY(track.maxLat());
            double maxY = latToY(track.minLat());
            double rectW = Math.max(4.0, maxX - minX);
            double rectH = Math.max(4.0, maxY - minY);
            svg.append(String.format(Locale.ROOT,
                    "  <rect x=\"%.1f\" y=\"%.1f\" width=\"%.1f\" height=\"%.1f\" fill=\"rgba(230,126,34,0.12)\" stroke=\"#e67e22\" stroke-width=\"1.2\" stroke-dasharray=\"4,2\"/>\n",
                    minX, minY, rectW, rectH));

            svg.append("  <polyline fill=\"none\" stroke=\"#d35400\" stroke-width=\"2.2\" points=\"");
            List<GeoPoint> pts = track.points();
            for (int i = 0; i < pts.size(); i++) {
                if (i > 0) {
                    svg.append(' ');
                }
                GeoPoint pt = pts.get(i);
                svg.append(String.format(Locale.ROOT, "%.1f,%.1f", lonToX(pt.longitude()), latToY(pt.latitude())));
            }
            svg.append("\"/>\n");

            GeoPoint first = pts.get(0);
            svg.append(String.format(Locale.ROOT,
                    "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"4\" fill=\"#e67e22\" stroke=\"#fff\" stroke-width=\"1.2\"><title>Track start</title></circle>\n",
                    lonToX(first.longitude()), latToY(first.latitude())));
        }

        // Distance route line & midpoint
        if (routeFrom != null && routeTo != null) {
            double x1 = lonToX(routeFrom.longitude());
            double y1 = latToY(routeFrom.latitude());
            double x2 = lonToX(routeTo.longitude());
            double y2 = latToY(routeTo.latitude());
            svg.append(String.format(Locale.ROOT,
                    "  <line x1=\"%.1f\" y1=\"%.1f\" x2=\"%.1f\" y2=\"%.1f\" stroke=\"#1f6feb\" stroke-width=\"2\" stroke-dasharray=\"6,3\"/>\n",
                    x1, y1, x2, y2));
            svg.append(String.format(Locale.ROOT,
                    "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"5\" fill=\"#1f6feb\" stroke=\"#fff\" stroke-width=\"1.5\"><title>From (%.4f, %.4f)</title></circle>\n",
                    x1, y1, routeFrom.latitude(), routeFrom.longitude()));
            svg.append(String.format(Locale.ROOT,
                    "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"5\" fill=\"#0969da\" stroke=\"#fff\" stroke-width=\"1.5\"><title>To (%.4f, %.4f)</title></circle>\n",
                    x2, y2, routeTo.latitude(), routeTo.longitude()));
            if (routeMidpoint != null) {
                double mx = lonToX(routeMidpoint.longitude());
                double my = latToY(routeMidpoint.latitude());
                svg.append(String.format(Locale.ROOT,
                        "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"4\" fill=\"#2da44e\" stroke=\"#fff\" stroke-width=\"1.2\"><title>Midpoint (%.4f, %.4f)</title></circle>\n",
                        mx, my, routeMidpoint.latitude(), routeMidpoint.longitude()));
            }
        }

        // Highlighted converted coordinate
        if (highlightPoint != null) {
            double hx = lonToX(highlightPoint.longitude());
            double hy = latToY(highlightPoint.latitude());
            svg.append(String.format(Locale.ROOT,
                    "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"7\" fill=\"none\" stroke=\"#8250df\" stroke-width=\"2\"/>\n",
                    hx, hy));
            svg.append(String.format(Locale.ROOT,
                    "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"3.5\" fill=\"#8250df\"><title>Converted (%.4f, %.4f)</title></circle>\n",
                    hx, hy, highlightPoint.latitude(), highlightPoint.longitude()));
        }

        // Forum geotagged pins
        if (pins != null) {
            for (GeoPin pin : pins) {
                double px = lonToX(pin.longitude());
                double py = latToY(pin.latitude());
                String safeTitle = escapeXml(pin.title());
                double labelX = px + 7;
                String anchor = "start";
                if (px > WIDTH - 140) {
                    labelX = px - 7;
                    anchor = "end";
                }
                svg.append("  <g>\n")
                        .append(String.format(Locale.ROOT,
                                "    <circle cx=\"%.1f\" cy=\"%.1f\" r=\"5\" fill=\"#cf222e\" stroke=\"#ffffff\" stroke-width=\"1.5\"><title>%s (%.4f, %.4f)</title></circle>\n",
                                px, py, safeTitle, pin.latitude(), pin.longitude()))
                        .append(String.format(Locale.ROOT,
                                "    <text x=\"%.1f\" y=\"%.1f\" font-family=\"sans-serif\" font-size=\"10\" font-weight=\"bold\" fill=\"#1f2328\" text-anchor=\"%s\">%s</text>\n",
                                labelX, py + 3.5, anchor, safeTitle))
                        .append("  </g>\n");
            }
        }

        // Coordinate labels
        svg.append("  <g font-family=\"sans-serif\" font-size=\"9\" fill=\"#4a6480\">\n")
                .append("    <text x=\"6\" y=\"14\">90N / 180W</text>\n")
                .append(String.format(Locale.ROOT, "    <text x=\"6\" y=\"%.1f\">0 Equator</text>\n", latToY(0) - 3))
                .append(String.format(Locale.ROOT, "    <text x=\"%.1f\" y=\"14\">0 Prime Meridian</text>\n", lonToX(0) + 4))
                .append(String.format(Locale.ROOT, "    <text x=\"%d\" y=\"%d\" text-anchor=\"end\">Equirectangular WGS84</text>\n", WIDTH - 6, HEIGHT - 6))
                .append("  </g>\n");

        svg.append("</svg>");
        return svg.toString();
    }

    public static double lonToX(double longitude) {
        double clamped = Math.max(-180.0, Math.min(180.0, longitude));
        return ((clamped + 180.0) / 360.0) * WIDTH;
    }

    public static double latToY(double latitude) {
        double clamped = Math.max(-90.0, Math.min(90.0, latitude));
        return ((90.0 - clamped) / 180.0) * HEIGHT;
    }

    public static String escapeXml(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
