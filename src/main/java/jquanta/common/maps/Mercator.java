package jquanta.common.maps;

/// How the round Earth becomes a flat map. All maps on the web do it like this. It is called Web Mercator.
///
/// On this map, the whole world is a square of 1 by 1: x goes from left (0) to right (1), and y from top (0) to bottom (1).
final class Mercator {

    /// The average radius of the Earth, in meters.
    static final double EARTH_RADIUS = 6_371_008.8;

    /// The map ends here. Closer to the poles, everything becomes far too large.
    private static final double LAST_LATITUDE = 85.05112878;

    private Mercator() {
    }

    static double x(double longitude) {
        return (longitude + 180) / 360;
    }

    static double y(double latitude) {
        double angle = Math.toRadians(Math.clamp(latitude, -LAST_LATITUDE, LAST_LATITUDE));
        return 0.5 - Math.log(Math.tan(Math.PI / 4 + angle / 2)) / (2 * Math.PI);
    }

    /// The longitude at this x. Past the edge of the map, it is more than 180 or less than -180.
    static double longitude(double x) {
        return x * 360 - 180;
    }

    /// The latitude at this y.
    static double latitude(double y) {
        return Math.toDegrees(Math.atan(Math.sinh((1 - 2 * y) * Math.PI)));
    }

    /// How long a meter is on the map. The map stretches, so a meter in Norway is longer than a meter in Kenya.
    static double meter(double latitude) {
        double angle = Math.toRadians(Math.clamp(latitude, -LAST_LATITUDE, LAST_LATITUDE));
        return 1 / (2 * Math.PI * EARTH_RADIUS * Math.cos(angle));
    }
}
