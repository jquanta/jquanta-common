package jquanta.common.maps;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Length;

import java.util.stream.IntStream;

/// The way over the Earth that keeps one compass course, from the start to the end. It was easy for the captain of a ship: on a
/// map of Mercator, it is a straight line. But it is longer than the [GreatCircle], unless you go straight north or south, or
/// along the equator.
///
/// It takes the short way around the Earth, also across the line where 180 and -180 degrees meet.
///
/// Source of the formulas: [Rhumb line](https://en.wikipedia.org/wiki/Rhumb_line) on Wikipedia.
///
/// @param from where you start
/// @param to   where you arrive
public record RhumbLine(GeoPlace from, GeoPlace to) {

    /// Makes the line.
    ///
    /// @throws IllegalArgumentException if the places are the same, or if one of them is a pole: with one course, you turn
    ///                                  around a pole forever
    public RhumbLine {
        if (Math.abs(from.latitude()) == 90 || Math.abs(to.latitude()) == 90) {
            throw new IllegalArgumentException("With one compass course you never reach a pole: you turn around it forever.");
        }
        if (from.latitude() == to.latitude() && from.degreesEastTo(to) == 0) {
            throw new IllegalArgumentException("This line starts and ends at the same place, " + from + ", so it has no course.");
        }
    }

    /// How long it is.
    public Length length() {
        double north = Math.toRadians(to.latitude() - from.latitude());
        double width = north == 0 ? Math.cos(Math.toRadians(from.latitude())) : north / stretched(from.latitude(), to.latitude());
        double east = Math.toRadians(from.degreesEastTo(to)) * width;
        return new Length(Math.hypot(north, east) * Mercator.EARTH_RADIUS, Length.Unit.m);
    }

    /// The compass course, from 0 up to 360 degrees: 0 is north, 90 is east, 180 is south and 270 is west. It is the same all
    /// the way. That is clockwise, the other way around than a [org.djunits.quantity.Direction], which counts like in maths.
    public Angle course() {
        return GeoPlace.compass(Math.atan2(Math.toRadians(from.degreesEastTo(to)), stretched(from.latitude(), to.latitude())));
    }

    /// The place where you are after a part of the way.
    ///
    /// @param part from 0, the start, to 1, the end. Halfway is 0.5
    public GeoPlace pointAt(double part) {
        GreatCircle.checkPart(part);
        double latitude = from.latitude() + part * (to.latitude() - from.latitude());
        // On a map of Mercator the line is straight, so there the part to the east is the same as the part to the north
        double all = stretched(from.latitude(), to.latitude());
        double east = all == 0 ? part : stretched(from.latitude(), latitude) / all;
        return new GeoPlace(latitude, Math.IEEEremainder(from.longitude() + east * from.degreesEastTo(to), 360));
    }

    /// A route along this line, with a place at least every 50 km.
    public GeoCorridor corridor() {
        int pieces = GreatCircle.pieces(length());
        return new GeoCorridor(IntStream.rangeClosed(0, pieces)
                .mapToObj(i -> i == 0 ? from : i == pieces ? to : pointAt((double) i / pieces)).toList());
    }

    /// How far north it is from one latitude to another on a map of Mercator, where one radian on the equator is 1. Over a very
    /// small distance, the difference between two large numbers is not precise, so then it uses the stretch halfway.
    private static double stretched(double from, double to) {
        double north = Math.toRadians(to - from);
        if (Math.abs(north) < 1e-5) {
            return north / Math.cos(Math.toRadians((from + to) / 2));
        }
        return onMercator(to) - onMercator(from);
    }

    private static double onMercator(double latitude) {
        return Math.log(Math.tan(Math.PI / 4 + Math.toRadians(latitude) / 2));
    }
}
