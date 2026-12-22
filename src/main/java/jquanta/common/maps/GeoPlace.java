package jquanta.common.maps;

import org.djunits.quantity.Length;

/// A place on the Earth. Utrecht, for example, is `new GeoPlace(52.09, 5.12)`.
///
/// @param latitude  how far north, in degrees: 0 is the equator, 90 is the North Pole and -90 is the South Pole
/// @param longitude how far east, in degrees: 0 is Greenwich, near London. West of Greenwich, the number is negative.
public record GeoPlace(double latitude, double longitude) {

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
}
