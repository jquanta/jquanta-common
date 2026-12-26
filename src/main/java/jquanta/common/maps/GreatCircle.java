package jquanta.common.maps;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Length;

import java.util.stream.IntStream;

/// The shortest way over the round Earth from one place to another: the line that a tight string makes on a globe. Planes fly
/// like this. On most flat maps, it is a curve.
///
/// ```
/// GreatCircle flight = new GreatCircle(new GeoPlace(52.31, 4.76), new GeoPlace(49.19, -123.18));
/// map.addCorridor("Amsterdam to Vancouver", flight.corridor());
/// ```
///
/// On the way, your compass course changes all the time. The way that keeps one course is a [RhumbLine].
///
/// Source of the formulas: [Great-circle navigation](https://en.wikipedia.org/wiki/Great-circle_navigation) on Wikipedia.
///
/// @param from where you start
/// @param to   where you arrive
public record GreatCircle(GeoPlace from, GeoPlace to) {

    /// Closer together than this, there is no direction to go. It is a part of the radius: less than a hundredth of a
    /// millimeter on the Earth.
    private static final double NOTHING = 1e-12;

    /// Makes the great circle.
    ///
    /// @throws IllegalArgumentException if the places are the same, or exactly on opposite sides of the Earth: then every
    ///                                  direction is equally short
    public GreatCircle {
        if (sine(arrow(from), arrow(to)) < NOTHING) {
            throw new IllegalArgumentException("Between " + from + " and " + to + " there is no single shortest way: "
                    + (from.distanceTo(to).si() < 1 ? "they are the same place." : "they are on opposite sides of the Earth."));
        }
    }

    /// How long it is.
    public Length length() {
        return from.distanceTo(to);
    }

    /// The compass course when you leave, from 0 up to 360 degrees: 0 is north, 90 is east, 180 is south and 270 is west. That
    /// is clockwise, the other way around than a [org.djunits.quantity.Direction], which counts like in maths.
    public Angle startCourse() {
        return course(from, to);
    }

    /// The compass course when you arrive, from 0 up to 360 degrees. It counts in the same way as [#startCourse()].
    public Angle endCourse() {
        // The way back, turned around
        return GeoPlace.compass(course(to, from).si() + Math.PI);
    }

    /// The compass course from one place, along the shortest way to another.
    static Angle course(GeoPlace from, GeoPlace to) {
        double south = Math.toRadians(from.latitude());
        double north = Math.toRadians(to.latitude());
        double east = Math.toRadians(to.longitude() - from.longitude());
        return GeoPlace.compass(Math.atan2(Math.sin(east) * Math.cos(north),
                Math.cos(south) * Math.sin(north) - Math.sin(south) * Math.cos(north) * Math.cos(east)));
    }

    /// The place where you are after a part of the way.
    ///
    /// @param part from 0, the start, to 1, the end. Halfway is 0.5
    public GeoPlace pointAt(double part) {
        checkPart(part);
        double[] a = arrow(from);
        double[] b = arrow(to);
        double sine = sine(a, b);
        double angle = Math.atan2(sine, a[0] * b[0] + a[1] * b[1] + a[2] * b[2]);
        // The arrow turns at an even speed from a to b
        double ofA = Math.sin((1 - part) * angle) / sine;
        double ofB = Math.sin(part * angle) / sine;
        double x = ofA * a[0] + ofB * b[0];
        double y = ofA * a[1] + ofB * b[1];
        double z = ofA * a[2] + ofB * b[2];
        return new GeoPlace(Math.toDegrees(Math.atan2(z, Math.hypot(x, y))), Math.toDegrees(Math.atan2(y, x)));
    }

    /// A route along this great circle, with a place at least every 50 km. So it is drawn as the right curve, and its length is
    /// the real length.
    public GeoCorridor corridor() {
        int pieces = pieces(length());
        return new GeoCorridor(IntStream.rangeClosed(0, pieces)
                .mapToObj(i -> i == 0 ? from : i == pieces ? to : pointAt((double) i / pieces)).toList());
    }

    static int pieces(Length length) {
        return Math.max(1, (int) Math.ceil(length.si() / 50_000));
    }

    static void checkPart(double part) {
        if (!(part >= 0 && part <= 1)) {
            throw new IllegalArgumentException("A part of the way is between 0 and 1, not " + part);
        }
    }

    /// The place as an arrow of length 1 from the center of the Earth: x to Greenwich on the equator, z to the North Pole.
    private static double[] arrow(GeoPlace place) {
        double latitude = Math.toRadians(place.latitude());
        double longitude = Math.toRadians(place.longitude());
        return new double[] {Math.cos(latitude) * Math.cos(longitude), Math.cos(latitude) * Math.sin(longitude), Math.sin(latitude)};
    }

    /// The sine of the angle between two arrows: the length of their cross product.
    private static double sine(double[] a, double[] b) {
        double x = a[1] * b[2] - a[2] * b[1];
        double y = a[2] * b[0] - a[0] * b[2];
        double z = a[0] * b[1] - a[1] * b[0];
        return Math.sqrt(x * x + y * y + z * z);
    }
}
