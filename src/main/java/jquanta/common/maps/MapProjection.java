package jquanta.common.maps;

import org.djunits.quantity.Angle;

/// A way to make the round Earth flat. No flat map is right about everything: each way keeps something, and stretches the rest.
///
/// | Projection | What it keeps | What goes wrong |
/// |---|---|---|
/// | [Mercator] | compass courses and small shapes | land near the poles is far too large |
/// | [EqualArea] | sizes | shapes: long near the equator, flat near the poles |
/// | [Equirectangular] | distances to the north and to the south | everything near the poles is too wide |
/// | [AzimuthalEquidistant] | distances and courses from one place | everything far away from that place |
/// | [AzimuthalEqualArea] | sizes | shapes far away from the place in the middle |
///
/// On all these maps, x goes to the right and y goes up. The middle of the map is (0, 0), and one radius of the Earth is 1. So
/// on the equator of a Mercator map, 1 is 6371 km.
///
/// ```
/// MapProjection projection = new MapProjection.Mercator();
/// MapProjection.Point point = projection.toMap(new GeoPlace(52.09, 5.12));
/// GeoPlace utrecht = projection.toPlace(point);
/// ```
///
/// The formulas come from John P. Snyder, [Map Projections: A Working Manual](https://doi.org/10.3133/pp1395), a free book of
/// the U.S. Geological Survey. In the formulas, φ is the latitude and λ is the longitude, in radians.
public sealed interface MapProjection {

    /// A point on the flat map.
    ///
    /// @param x how far to the right of the middle, in radii of the Earth
    /// @param y how far above the middle, in radii of the Earth
    record Point(double x, double y) {
    }

    /// How much a map stretches at one place: 1 is right, 2 is twice too large.
    ///
    /// @param north how much a short line to the north is stretched
    /// @param east  how much a short line to the east is stretched
    /// @param area  how much a small area is stretched
    record Stretch(double north, double east, double area) {
    }

    /// Where a place is on the map.
    Point toMap(GeoPlace place);

    /// Which place is at a point on the map.
    ///
    /// @throws IllegalArgumentException if the point is outside the map. [#contains] tells you that before
    GeoPlace toPlace(Point point);

    /// How much the map stretches at this place.
    Stretch stretch(GeoPlace place);

    /// How wide the map of the whole Earth is, in radii of the Earth.
    double width();

    /// How high the map of the whole Earth is, in radii of the Earth.
    double height();

    /// True if this point is on the map of the Earth, and not outside it.
    default boolean contains(Point point) {
        // A tiny bit more, because of rounding
        return Math.abs(point.x) <= width() / 2 + 1e-9 && Math.abs(point.y) <= height() / 2 + 1e-9;
    }

    /// The map of Gerardus Mercator, from 1569: x = λ and y = ln tan(45° + φ / 2). A line with one compass course is straight,
    /// so a captain could draw it with a ruler. All maps on the web use it too.
    ///
    /// The poles are infinitely far away on this map. So it ends at 85.05 degrees north and south, just like the maps on the
    /// web: then it is a square. What is closer to a pole is drawn on the edge.
    record Mercator() implements MapProjection {

        @Override
        public Point toMap(GeoPlace place) {
            // The same map as behind SimpleMap. That one is 1 wide, and its y goes down from the top
            return new Point((jquanta.common.maps.Mercator.x(place.longitude()) - 0.5) * width(),
                    (0.5 - jquanta.common.maps.Mercator.y(place.latitude())) * height());
        }

        @Override
        public GeoPlace toPlace(Point point) {
            return place(this, point, 2 * Math.atan(Math.exp(point.y)) - Math.PI / 2, point.x);
        }

        @Override
        public Stretch stretch(GeoPlace place) {
            double stretch = 1 / narrowing(place);
            return new Stretch(stretch, stretch, stretch * stretch);
        }

        @Override
        public double width() {
            return 2 * Math.PI;
        }

        @Override
        public double height() {
            return 2 * Math.PI;
        }
    }

    /// A map where every area has the right size compared with the others: x = λ · cos 45° and y = sin φ / cos 45°. James Gall
    /// described it in 1855, and Arno Peters made it famous in 1973. At 45 degrees, the shapes are right too.
    record EqualArea() implements MapProjection {

        private static final double AT_45_DEGREES = Math.sqrt(0.5);

        @Override
        public Point toMap(GeoPlace place) {
            return new Point(Math.toRadians(place.longitude()) * AT_45_DEGREES,
                    Math.sin(Math.toRadians(place.latitude())) / AT_45_DEGREES);
        }

        @Override
        public GeoPlace toPlace(Point point) {
            return place(this, point, Math.asin(Math.clamp(point.y * AT_45_DEGREES, -1, 1)), point.x / AT_45_DEGREES);
        }

        @Override
        public Stretch stretch(GeoPlace place) {
            double width = narrowing(place);
            return new Stretch(width / AT_45_DEGREES, AT_45_DEGREES / width, 1);
        }

        @Override
        public double width() {
            return 2 * Math.PI * AT_45_DEGREES;
        }

        @Override
        public double height() {
            return 2 / AT_45_DEGREES;
        }
    }

    /// The simplest map: x = λ and y = φ. One degree is equally long everywhere, to all sides. Most pictures of a whole planet
    /// are like this.
    record Equirectangular() implements MapProjection {

        @Override
        public Point toMap(GeoPlace place) {
            return new Point(Math.toRadians(place.longitude()), Math.toRadians(place.latitude()));
        }

        @Override
        public GeoPlace toPlace(Point point) {
            return place(this, point, point.y, point.x);
        }

        @Override
        public Stretch stretch(GeoPlace place) {
            double stretch = 1 / narrowing(place);
            return new Stretch(1, stretch, stretch);
        }

        @Override
        public double width() {
            return 2 * Math.PI;
        }

        @Override
        public double height() {
            return Math.PI;
        }
    }

    /// A round map with one place in the middle. From there, every distance and every compass course is right: the shortest way
    /// to another place is a straight line. Between two other places, it is not. The flag of the United Nations has a map like
    /// this, with the North Pole in the middle.
    ///
    /// The place on the opposite side of the Earth is the whole edge of the map. As a point, you get one point on that edge.
    ///
    /// @param center the place in the middle
    record AzimuthalEquidistant(GeoPlace center) implements MapProjection {

        @Override
        public Point toMap(GeoPlace place) {
            double distance = distance(place);
            if (distance < 1e-12) {
                return new Point(0, 0);
            }
            double course = course(center, place);
            return new Point(distance * Math.sin(course), distance * Math.cos(course));
        }

        @Override
        public GeoPlace toPlace(Point point) {
            check(this, point);
            return center.destination(new Angle(Math.atan2(point.x, point.y), Angle.Unit.rad),
                    GeoPlace.EARTH_RADIUS.scaleBy(Math.min(Math.PI, Math.hypot(point.x, point.y))));
        }

        @Override
        public Stretch stretch(GeoPlace place) {
            double distance = distance(place);
            if (distance < 1e-9) {
                return new Stretch(1, 1, 1);
            }
            if (Math.PI - distance < 1e-6) {
                return new Stretch(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
            }
            // Away from the center, a distance is right. Around the center, a circle is too long: on the ball it is smaller
            double around = distance / Math.sin(distance);
            double course = course(place, center);
            return new Stretch(Math.hypot(Math.cos(course), around * Math.sin(course)),
                    Math.hypot(Math.sin(course), around * Math.cos(course)), around);
        }

        @Override
        public double width() {
            return 2 * Math.PI;
        }

        @Override
        public double height() {
            return 2 * Math.PI;
        }

        @Override
        public boolean contains(Point point) {
            return Math.hypot(point.x, point.y) <= Math.PI + 1e-9;
        }

        /// From the center, in radii of the Earth.
        private double distance(GeoPlace place) {
            return center.distanceTo(place).si() / jquanta.common.maps.Mercator.EARTH_RADIUS;
        }

        /// On the opposite side of the Earth, every course is right, and this gives one of them.
        private static double course(GeoPlace from, GeoPlace to) {
            return GreatCircle.course(from, to).si();
        }
    }

    /// A round map with one place in the middle, where every area has the right size compared with the others. Around the middle,
    /// the shapes are almost right too. So it is a good map for one country or continent. Johann Heinrich Lambert thought of it
    /// in 1772.
    ///
    /// The place on the opposite side of the Earth is the whole edge of the map. As a point, you get one point on that edge.
    ///
    /// @param center the place in the middle
    record AzimuthalEqualArea(GeoPlace center) implements MapProjection {

        @Override
        public Point toMap(GeoPlace place) {
            double distance = distance(place);
            if (distance < 1e-12) {
                return new Point(0, 0);
            }
            // The straight line through the Earth, from the middle to this place
            double tunnel = 2 * Math.sin(distance / 2);
            double course = GreatCircle.course(center, place).si();
            return new Point(tunnel * Math.sin(course), tunnel * Math.cos(course));
        }

        @Override
        public GeoPlace toPlace(Point point) {
            check(this, point);
            return center.destination(new Angle(Math.atan2(point.x, point.y), Angle.Unit.rad),
                    GeoPlace.EARTH_RADIUS.scaleBy(2 * Math.asin(Math.min(1, Math.hypot(point.x, point.y) / 2))));
        }

        @Override
        public Stretch stretch(GeoPlace place) {
            double distance = distance(place);
            if (distance < 1e-9) {
                return new Stretch(1, 1, 1);
            }
            if (Math.PI - distance < 1e-6) {
                return new Stretch(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 1);
            }
            // Away from the center, a line is too short. Around the center, it is just as much too long
            double away = Math.cos(distance / 2);
            double course = GreatCircle.course(place, center).si();
            return new Stretch(Math.hypot(away * Math.cos(course), Math.sin(course) / away),
                    Math.hypot(away * Math.sin(course), Math.cos(course) / away), 1);
        }

        @Override
        public double width() {
            return 4;
        }

        @Override
        public double height() {
            return 4;
        }

        @Override
        public boolean contains(Point point) {
            return Math.hypot(point.x, point.y) <= 2 + 1e-9;
        }

        /// From the center, in radii of the Earth.
        private double distance(GeoPlace place) {
            return center.distanceTo(place).si() / jquanta.common.maps.Mercator.EARTH_RADIUS;
        }
    }

    /// How wide the Earth is at this latitude, compared with the equator. At a pole that is 0, and not a tiny bit more.
    private static double narrowing(GeoPlace place) {
        return Math.abs(place.latitude()) == 90 ? 0 : Math.cos(Math.toRadians(place.latitude()));
    }

    private static GeoPlace place(MapProjection projection, Point point, double latitude, double longitude) {
        check(projection, point);
        return new GeoPlace(Math.clamp(Math.toDegrees(latitude), -90, 90), Math.clamp(Math.toDegrees(longitude), -180, 180));
    }

    private static void check(MapProjection projection, Point point) {
        if (!projection.contains(point)) {
            throw new IllegalArgumentException("The point (" + point.x + ", " + point.y + ") is not on the map of the Earth");
        }
    }
}
