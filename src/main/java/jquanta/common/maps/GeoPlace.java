package jquanta.common.maps;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Length;

/// A place on the Earth. Utrecht, for example, is `new GeoPlace(52.09, 5.12)`.
///
/// @param latitude  how far north, in degrees: 0 is the equator, 90 is the North Pole and -90 is the South Pole
/// @param longitude how far east, in degrees: 0 is Greenwich, near London. West of Greenwich, the number is negative.
public record GeoPlace(double latitude, double longitude) {

    /// The radius of the Earth, 6371.0088 km. All maps in this package see the Earth as a ball of this size. The real Earth is
    /// a bit flat at the poles, and this is its mean radius, as published by the IUGG.
    /// Source: [Earth radius](https://en.wikipedia.org/wiki/Earth_radius) on Wikipedia.
    public static final Length EARTH_RADIUS = new Length(Mercator.EARTH_RADIUS, Length.Unit.m);

    /// Makes the place.
    ///
    /// @throws IllegalArgumentException if the latitude is not between -90 and 90, or the longitude not between -180 and 180
    public GeoPlace {
        if (!(latitude >= -90 && latitude <= 90)) {
            throw new IllegalArgumentException("A latitude is between -90 and 90, not " + latitude);
        }
        if (!(longitude >= -180 && longitude <= 180)) {
            throw new IllegalArgumentException("A longitude is between -180 and 180, not " + longitude);
        }
    }

    /// The shortest distance over the surface of the Earth, as a bird flies. The Earth is not perfectly round, so the
    /// answer can be up to half a percent off.
    public Length distanceTo(GeoPlace other) {
        // The haversine formula: https://en.wikipedia.org/wiki/Haversine_formula
        double north = Math.sin(Math.toRadians(other.latitude - latitude) / 2);
        double east = Math.sin(Math.toRadians(other.longitude - longitude) / 2);
        double h = north * north
                + Math.cos(Math.toRadians(latitude)) * Math.cos(Math.toRadians(other.latitude)) * east * east;
        return new Length(2 * Mercator.EARTH_RADIUS * Math.asin(Math.min(1, Math.sqrt(h))), Length.Unit.m);
    }

    /// Where you arrive when you leave from here with this compass course, and go straight ahead over this distance. Straight
    /// ahead is a [GreatCircle], so on the way your compass slowly shows another course.
    ///
    /// @param course   a compass course: 0 degrees is north, 90 is east, 180 is south and 270 is west
    /// @param distance how far you go, over the surface of the Earth
    public GeoPlace destination(Angle course, Length distance) {
        double angle = distance.si() / Mercator.EARTH_RADIUS;
        double from = Math.toRadians(latitude);
        double north = Math.sin(angle) * Math.cos(course.si());
        double east = Math.sin(angle) * Math.sin(course.si());
        // An arrow of length 1 from the center of the Earth: x to your own longitude on the equator, z to the North Pole.
        // It starts at this place, and turns toward the course
        double x = Math.cos(angle) * Math.cos(from) - north * Math.sin(from);
        double z = Math.cos(angle) * Math.sin(from) + north * Math.cos(from);
        return new GeoPlace(Math.toDegrees(Math.atan2(z, Math.hypot(x, east))),
                Math.IEEEremainder(longitude + Math.toDegrees(Math.atan2(east, x)), 360));
    }

    /// How many degrees to the east another place is, along the short way around the Earth: from -180 to 180. It also works
    /// across the line where 180 and -180 degrees meet.
    double degreesEastTo(GeoPlace other) {
        // Not with a remainder: to see if a place is in an area, this runs for every side of the area
        double degrees = other.longitude - longitude;
        return degrees > 180 ? degrees - 360 : degrees < -180 ? degrees + 360 : degrees;
    }

    /// A direction in radians as a compass course, from 0 up to 360 degrees.
    static Angle compass(double radians) {
        double degrees = Math.toDegrees(radians) % 360;
        double positive = degrees < 0 ? degrees + 360 : degrees;
        // A tiny bit to the left of north is rounded to 360, and that is north
        return new Angle(positive == 360 ? 0 : positive, Angle.Unit.deg);
    }
}
