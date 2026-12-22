package jquanta.common.maps;

import org.djunits.quantity.Length;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/// A route over the Earth: a road, a river, a dike or a power line. It is a list of places, with straight lines between them.
///
/// @param places at least two places, in the right order
public record GeoCorridor(List<GeoPlace> places) {

    /// Excel and Notepad on Windows put this invisible letter at the start of a file in UTF-8.
    private static final String BYTE_ORDER_MARK = "\uFEFF";

    /// Makes the route. Changing the list afterwards does not change the route.
    ///
    /// @throws IllegalArgumentException if there are fewer than two places
    public GeoCorridor {
        places = List.copyOf(places);
        if (places.size() < 2) {
            throw new IllegalArgumentException("A route needs at least two places, not " + places.size());
        }
    }

    /// A route along these places, in this order.
    public static GeoCorridor of(GeoPlace... places) {
        return new GeoCorridor(List.of(places));
    }

    /// Reads a route from a file in the folder src/main/resources of your project. Every line is one place: first the
    /// latitude, then the longitude, with a comma between them. Lines that start with # are skipped.
    ///
    /// ```
    /// # From Utrecht to Amersfoort
    /// 52.0893, 5.1101
    /// 52.1536, 5.3738
    /// ```
    ///
    /// @param name the name of the file, such as "/corridors/utrecht-amersfoort.csv"
    public static GeoCorridor fromResource(String name) {
        String path = name.startsWith("/") ? name : "/" + name;
        InputStream file = GeoCorridor.class.getResourceAsStream(path);
        if (file == null) {
            throw new IllegalArgumentException("There is no file " + path + ". Is it in src/main/resources" + path + "?");
        }
        List<GeoPlace> places = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8))) {
            int number = 0;
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                number++;
                if (number == 1 && line.startsWith(BYTE_ORDER_MARK)) {
                    line = line.substring(1);
                }
                if (!line.isBlank() && !line.strip().startsWith("#")) {
                    places.add(place(line, number, path));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + path, e);
        }
        return new GeoCorridor(places);
    }

    private static GeoPlace place(String line, int number, String path) {
        String[] parts = line.split(",", -1);
        try {
            if (parts.length == 2) {
                return new GeoPlace(Double.parseDouble(parts[0].strip()), Double.parseDouble(parts[1].strip()));
            }
        } catch (IllegalArgumentException e) {
            // Not a number, or a place that doesn't exist: the message below helps with both
        }
        throw new IllegalArgumentException("Line " + number + " of " + path + " is not a place: \"" + line.strip()
                + "\". Write the latitude and the longitude, such as 52.09, 5.12");
    }

    /// The length of the whole route.
    public Length length() {
        double meters = 0;
        for (int i = 1; i < places.size(); i++) {
            meters += places.get(i - 1).distanceTo(places.get(i)).si();
        }
        return new Length(meters, Length.Unit.m);
    }

    /// The shortest distance from a place to this route.
    ///
    /// It uses a flat map around the place. That is accurate when the place is near the route: for 20 km, it is less
    /// than 0.5% off.
    public Length distanceFrom(GeoPlace place) {
        double shortest = Double.POSITIVE_INFINITY;
        for (int i = 1; i < places.size(); i++) {
            shortest = Math.min(shortest, distance(place, places.get(i - 1), places.get(i)));
        }
        return new Length(shortest, Length.Unit.m);
    }

    /// From a place to the line between two other places, in meters. The place itself is the point (0, 0).
    private static double distance(GeoPlace origin, GeoPlace from, GeoPlace to) {
        // Closer to the poles, one degree to the east is a shorter distance
        double width = Math.cos(Math.toRadians(origin.latitude()));
        double x = degreesEast(origin, from) * width;
        double y = from.latitude() - origin.latitude();
        double dx = degreesEast(from, to) * width;
        double dy = to.latitude() - from.latitude();
        double lengthSquared = dx * dx + dy * dy;
        // How far along the line the nearest point is: 0 is the beginning, and 1 is the end
        double along = lengthSquared == 0 ? 0 : Math.clamp(-(x * dx + y * dy) / lengthSquared, 0, 1);
        return Math.toRadians(Math.hypot(x + along * dx, y + along * dy)) * Mercator.EARTH_RADIUS;
    }

    /// The short way around the Earth, also when that crosses the line between 180 and -180 degrees.
    private static double degreesEast(GeoPlace from, GeoPlace to) {
        return Math.IEEEremainder(to.longitude() - from.longitude(), 360);
    }
}
