package jquanta.common.maps;

import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/// Makes the shape of a route, and of the zone around it. They are in the coordinates of Mercator, so they are right at
/// every zoom level.
final class Shapes {

    /// A circle is drawn as a figure with this many corners.
    private static final int CORNERS = 72;

    private record Point(double x, double y, double meter) {
    }

    private Shapes() {
    }

    static Path2D line(GeoCorridor corridor) {
        Path2D line = new Path2D.Double();
        List<Point> points = points(corridor);
        line.moveTo(points.getFirst().x, points.getFirst().y);
        points.forEach(point -> line.lineTo(point.x, point.y));
        return line;
    }

    /// A place has no size on the map: the dot is always equally large, at every zoom level.
    static Path2D place(GeoPlace place) {
        Path2D point = new Path2D.Double();
        point.moveTo(Mercator.x(place.longitude()), Mercator.y(place.latitude()));
        point.lineTo(Mercator.x(place.longitude()), Mercator.y(place.latitude()));
        return point;
    }

    /// Every point closer to the route than this distance: a circle around every place, and a strip along every line. They
    /// overlap, and that is no problem. All of them go around in the same direction, so together they are filled once.
    static Path2D zone(GeoCorridor corridor, double meters) {
        Path2D zone = new Path2D.Double(Path2D.WIND_NON_ZERO);
        List<Point> points = points(corridor);
        for (Point point : points) {
            addCircle(zone, point, meters * point.meter);
        }
        for (int i = 1; i < points.size(); i++) {
            addStrip(zone, points.get(i - 1), points.get(i), meters);
        }
        return zone;
    }

    /// Every point at this distance from the center, over the round Earth: the edge of a wave that spreads from there. On
    /// the map, a large ring is not a circle, because the map stretches near the poles. Around a pole, the ring is an open
    /// line from the left to the right side of the map.
    static Path2D ring(GeoPlace center, double meters) {
        Path2D ring = new Path2D.Double();
        double angle = meters / Mercator.EARTH_RADIUS;
        double latitude = Math.toRadians(center.latitude());
        double longitude = Math.toRadians(center.longitude());
        double previous = Mercator.x(center.longitude());
        for (int i = 0; i <= CORNERS; i++) {
            double bearing = 2 * Math.PI * i / CORNERS;
            double to = Math.asin(Math.clamp(Math.sin(latitude) * Math.cos(angle)
                    + Math.cos(latitude) * Math.sin(angle) * Math.cos(bearing), -1, 1));
            double east = longitude + Math.atan2(Math.sin(bearing) * Math.sin(angle) * Math.cos(latitude),
                    Math.cos(angle) - Math.sin(latitude) * Math.sin(to));
            double x = Mercator.x(Math.toDegrees(east));
            // The short way from the point before, also across the edge of the map
            x -= Math.rint(x - previous);
            previous = x;
            add(ring, i == 0, x, Mercator.y(Math.toDegrees(to)));
        }
        return ring;
    }

    /// True if a ring with this center and distance goes around the North Pole or the South Pole.
    static boolean aroundPole(GeoPlace center, double meters) {
        double degrees = Math.toDegrees(meters / Mercator.EARTH_RADIUS);
        return degrees > 90 - center.latitude() || degrees > 90 + center.latitude();
    }

    private static List<Point> points(GeoCorridor corridor) {
        List<Point> points = new ArrayList<>();
        for (GeoPlace place : corridor.places()) {
            double x = Mercator.x(place.longitude());
            if (!points.isEmpty()) {
                // The short way around the Earth, also when that crosses the edge of the map
                x -= Math.rint(x - points.getLast().x);
            }
            points.add(new Point(x, Mercator.y(place.latitude()), Mercator.meter(place.latitude())));
        }
        return points;
    }

    private static void addCircle(Path2D path, Point center, double radius) {
        for (int i = 0; i < CORNERS; i++) {
            double angle = 2 * Math.PI * i / CORNERS;
            add(path, i == 0, center.x + radius * Math.cos(angle), center.y + radius * Math.sin(angle));
        }
        path.closePath();
    }

    private static void addStrip(Path2D path, Point from, Point to, double meters) {
        double length = Math.hypot(to.x - from.x, to.y - from.y);
        if (length == 0) {
            return;
        }
        // One meter to the side of the line
        double x = -(to.y - from.y) / length;
        double y = (to.x - from.x) / length;
        double begin = meters * from.meter;
        double end = meters * to.meter;
        add(path, true, from.x - x * begin, from.y - y * begin);
        add(path, false, to.x - x * end, to.y - y * end);
        add(path, false, to.x + x * end, to.y + y * end);
        add(path, false, from.x + x * begin, from.y + y * begin);
        path.closePath();
    }

    private static void add(Path2D path, boolean first, double x, double y) {
        if (first) {
            path.moveTo(x, y);
        } else {
            path.lineTo(x, y);
        }
    }
}
