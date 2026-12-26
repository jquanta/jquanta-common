package jquanta.common.maps;

import org.djunits.quantity.Angle;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BinaryOperator;

/// Makes the shapes of routes and areas in one [MapProjection]. The whole map is 1 by 1: x goes from left (0) to right (1), and
/// y from top (0) to bottom (1), just like in [Mercator].
///
/// On a map with straight sides, the world repeats itself to the left and to the right. A line that crosses the edge goes on
/// past 0 or 1. Draw it again one world further, and cut off what is outside the map.
final class ProjectedShapes {

    /// A line is drawn in pieces that are not longer than this part of the map.
    private static final double PIECE = 0.01;
    /// So many times, a piece is cut in half. After that, two points far apart are really on two sides of the map.
    private static final int MOST_CUTS = 20;
    private static final double JUMP = 0.1;
    private static final int VIEW_STEPS = 24;

    private final MapProjection projection;
    /// The place that is the whole edge of a round map, or null on a map with straight sides.
    private final GeoPlace edge;

    ProjectedShapes(MapProjection projection) {
        this.projection = projection;
        this.edge = switch (projection) {
            case MapProjection.AzimuthalEquidistant(GeoPlace center) -> opposite(center);
            case MapProjection.AzimuthalEqualArea(GeoPlace center) -> opposite(center);
            default -> null;
        };
    }

    private static GeoPlace opposite(GeoPlace center) {
        return center.destination(new Angle(0, Angle.Unit.rad), GeoPlace.EARTH_RADIUS.scaleBy(Math.PI));
    }

    /// True if the world repeats itself to the left and to the right.
    boolean repeats() {
        return edge == null;
    }

    /// How wide the map is, compared with its height.
    double ratio() {
        return projection.width() / projection.height();
    }

    /// The line around the whole map.
    Shape outline() {
        return repeats() ? new Rectangle2D.Double(0, 0, 1, 1) : new Ellipse2D.Double(0, 0, 1, 1);
    }

    /// The part of the map with this box in it.
    Rectangle2D view(GeoBounds bounds) {
        double width = bounds.east() - bounds.west() + (bounds.west() > bounds.east() ? 360 : 0);
        Rectangle2D view = null;
        // On a round map, the farthest point can be on every side of the box
        for (int i = 0; i <= VIEW_STEPS; i++) {
            for (int j = 0; j <= VIEW_STEPS; j++) {
                double latitude = bounds.south() + (bounds.north() - bounds.south()) * i / VIEW_STEPS;
                double longitude = Math.IEEEremainder(bounds.west() + width * j / VIEW_STEPS, 360);
                Point2D point = point(new GeoPlace(Math.clamp(latitude, -90, 90), longitude));
                Rectangle2D dot = new Rectangle2D.Double(point.getX(), point.getY(), 0, 0);
                view = view == null ? dot : view.createUnion(dot);
            }
        }
        return view;
    }

    Point2D point(GeoPlace place) {
        MapProjection.Point point = projection.toMap(place);
        return new Point2D.Double(0.5 + point.x() / projection.width(), 0.5 - point.y() / projection.height());
    }

    /// A route. Between two places, it goes the shortest way over the round Earth.
    Path2D line(List<GeoPlace> places) {
        return line(places, ProjectedShapes::halfway);
    }

    /// A line that is straight in latitude and longitude, such as a line of latitude.
    Path2D degreesLine(List<GeoPlace> places) {
        return line(places, ProjectedShapes::halfwayInDegrees);
    }

    private Path2D line(List<GeoPlace> places, BinaryOperator<GeoPlace> middle) {
        Pen pen = new Pen(new Path2D.Double(), true);
        pen.start(point(places.getFirst()), 0);
        for (int i = 1; i < places.size(); i++) {
            walk(pen, places.get(i - 1), places.get(i), middle, 0);
        }
        return pen.path;
    }

    /// An area, to fill with a color. When the world repeats itself, this has the area in three worlds next to each other: this
    /// one, and the ones to the left and to the right. Draw it once.
    Path2D area(GeoPolygon polygon) {
        return area(polygon, true);
    }

    /// The line around an area, in one world. It is not just the line around [#area]: that one also follows the edge of the map
    /// when a pole is in the area.
    Path2D border(GeoPolygon polygon) {
        return area(polygon, false);
    }

    private Path2D area(GeoPolygon polygon, boolean fill) {
        Path2D path = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        List<GeoPolygon.Ring> parts = new ArrayList<>();
        List<Rectangle2D> boxes = new ArrayList<>();
        for (GeoPolygon.Ring ring : polygon.rings()) {
            Rectangle2D box = border(ring, 0).getBounds2D();
            double shift = 0;
            if (repeats()) {
                shift = ring.hole() ? toItsPart(ring, box, parts, boxes) : boxes.isEmpty() ? 0
                        : Math.rint(boxes.getFirst().getCenterX() - box.getCenterX());
            }
            path.append(fill ? fill(ring, shift) : border(ring, shift), false);
            if (!ring.hole()) {
                parts.add(ring);
                boxes.add(new Rectangle2D.Double(box.getX() + shift, box.getY(), box.getWidth(), box.getHeight()));
            }
        }
        return path;
    }

    /// How many worlds a hole has to move, so that it is in the part that it belongs to.
    private static double toItsPart(GeoPolygon.Ring hole, Rectangle2D box, List<GeoPolygon.Ring> parts, List<Rectangle2D> boxes) {
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).contains(hole.places().getFirst())) {
                // The first copy that is not left of the part. A tiny difference is only rounding
                return Math.ceil(boxes.get(i).getMinX() - box.getMinX() - 1e-9);
            }
        }
        return 0;
    }

    private Path2D border(GeoPolygon.Ring ring, double shift) {
        Pen pen = around(ring, shift, 1);
        if (!(repeats() && ring.aroundPole())) {
            pen.path.closePath();
        }
        return pen.path;
    }

    private Path2D fill(GeoPolygon.Ring ring, double shift) {
        if (!repeats()) {
            Path2D path = border(ring, 0);
            if (ring.contains(edge)) {
                // The edge of the map is in the area. So it is everything outside the line, up to the edge
                path.append(outline(), false);
            }
            return path;
        }
        if (!ring.aroundPole()) {
            Path2D path = new Path2D.Double();
            for (int world = -1; world <= 1; world++) {
                path.append(border(ring, shift + world), false);
            }
            return path;
        }
        // The line goes from one side of the map to the other. Follow it through three worlds without a stop, and go back along
        // the top or the bottom of the map. Three separate shapes would be wrong: a coast can turn back into the world before
        Pen pen = around(ring, 0, 1);
        double start = Math.rint(pen.x - point(ring.places().getFirst()).getX());
        pen = around(ring, shift - start, 3);
        double pole = ring.aroundNorthPole() ? 0 : 1;
        pen.path.lineTo(pen.x, pole);
        pen.path.lineTo(pen.startX, pole);
        pen.path.closePath();
        return pen.path;
    }

    /// Goes around once, or more times.
    private Pen around(GeoPolygon.Ring ring, double shift, int times) {
        List<GeoPlace> places = ring.places();
        Pen pen = new Pen(new Path2D.Double(), false);
        pen.start(point(places.getFirst()), shift);
        for (int i = 0; i < times * places.size(); i++) {
            walk(pen, places.get(i % places.size()), ring.after(i % places.size()), ProjectedShapes::halfwayInDegrees, 0);
        }
        return pen;
    }

    private void walk(Pen pen, GeoPlace from, GeoPlace to, BinaryOperator<GeoPlace> middle, int cuts) {
        Point2D next = point(to);
        double x = repeats() ? next.getX() - Math.rint(next.getX() - pen.x) : next.getX();
        if (cuts < MOST_CUTS && Math.hypot(x - pen.x, next.getY() - pen.y) > PIECE) {
            GeoPlace half = middle.apply(from, to);
            walk(pen, from, half, middle, cuts + 1);
            walk(pen, half, to, middle, cuts + 1);
        } else {
            pen.go(x, next.getY());
        }
    }

    private static GeoPlace halfway(GeoPlace from, GeoPlace to) {
        return from.destination(GreatCircle.course(from, to), from.distanceTo(to).scaleBy(0.5));
    }

    private static GeoPlace halfwayInDegrees(GeoPlace from, GeoPlace to) {
        return new GeoPlace((from.latitude() + to.latitude()) / 2,
                Math.IEEEremainder(from.longitude() + from.degreesEastTo(to) / 2, 360));
    }

    /// Draws a path, and knows where it is.
    private static final class Pen {

        private final Path2D path;
        /// True if it goes up from the paper to jump to the other side of the map.
        private final boolean jumps;
        private double startX;
        private double x;
        private double y;

        Pen(Path2D path, boolean jumps) {
            this.path = path;
            this.jumps = jumps;
        }

        void start(Point2D point, double shift) {
            x = point.getX() + shift;
            startX = x;
            y = point.getY();
            path.moveTo(x, y);
        }

        void go(double toX, double toY) {
            if (jumps && Math.hypot(toX - x, toY - y) > JUMP) {
                path.moveTo(toX, toY);
            } else {
                path.lineTo(toX, toY);
            }
            x = toX;
            y = toY;
        }
    }
}
