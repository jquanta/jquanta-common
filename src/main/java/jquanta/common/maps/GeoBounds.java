package jquanta.common.maps;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/// A box on the map: everything between two latitudes and two longitudes. When the box crosses the line where 180 and -180
/// degrees meet, such as a box around Fiji, west is a larger number than east.
///
/// @param south the lowest latitude, in degrees
/// @param west  the longitude of the left side, in degrees
/// @param north the highest latitude, in degrees
/// @param east  the longitude of the right side, in degrees
public record GeoBounds(double south, double west, double north, double east) {

    /// A piece of the way around the Earth: where it starts, and how many degrees it goes to the east.
    record Span(double west, double width) {
    }

    /// Makes the box.
    ///
    /// @throws IllegalArgumentException if one of the corners doesn't exist, or if south is larger than north
    public GeoBounds {
        new GeoPlace(south, west);
        new GeoPlace(north, east);
        if (south > north) {
            throw new IllegalArgumentException("The south side, " + south + ", has to be lower than the north side, " + north);
        }
    }

    /// The smallest box around these places.
    ///
    /// @throws IllegalArgumentException if there are no places
    public static GeoBounds around(Collection<GeoPlace> places) {
        if (places.isEmpty()) {
            throw new IllegalArgumentException("A box needs at least one place");
        }
        return around(places.stream().mapToDouble(GeoPlace::latitude).min().orElseThrow(),
                places.stream().mapToDouble(GeoPlace::latitude).max().orElseThrow(),
                places.stream().map(place -> new Span(place.longitude(), 0)).toList());
    }

    /// The narrowest box around all these pieces: it leaves out the largest gap between them.
    static GeoBounds around(double south, double north, List<Span> spans) {
        List<Span> sorted = spans.stream().sorted(Comparator.comparingDouble(Span::west)).toList();
        double last = sorted.stream().mapToDouble(span -> span.west + span.width).max().orElseThrow();
        // The piece that ends last can go around the Earth, and cover the beginning
        double end = last - 360;
        double largest = 0;
        double west = -180;
        double east = 180;
        for (Span span : sorted) {
            if (span.west - end > largest) {
                largest = span.west - end;
                west = span.west;
                // The gap before the first piece begins after the last one
                east = span == sorted.getFirst() && last <= 180 ? last : end;
            }
            end = Math.max(end, span.west + span.width);
        }
        return new GeoBounds(south, west, north, east);
    }

    /// True if this place is in the box, or on its side.
    public boolean contains(GeoPlace place) {
        boolean between = west <= east
                ? place.longitude() >= west && place.longitude() <= east
                : place.longitude() >= west || place.longitude() <= east;
        return between && place.latitude() >= south && place.latitude() <= north;
    }
}
