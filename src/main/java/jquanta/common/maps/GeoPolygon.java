package jquanta.common.maps;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Area;
import org.djunits.quantity.Length;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/// An area on the Earth: a country, a lake, or the zone of an ambulance station. You give the places around it, in the order in
/// which you walk around.
///
/// ```
/// GeoPolygon triangle = GeoPolygon.of(new GeoPlace(52, 4), new GeoPlace(52, 6), new GeoPlace(53, 5));
/// Area size = triangle.area();
/// ```
///
/// An area can have more parts, such as a country with islands: add them with [#and]. It can have holes, such as a lake: take
/// them out with [#without].
///
/// Between two places, the side of the area is a straight line in latitude and longitude, as in most files with borders. So
/// between two places on the same latitude, it follows that latitude. It takes the short way around the Earth. Is a side longer
/// than half of the way around? Then add a place in the middle.
///
/// An area can also lie around a pole, such as Antarctica. Then it is the smallest of the two sides of its line.
///
/// @param rings the lines around the parts and the holes
public record GeoPolygon(List<Ring> rings) {

    /// A closed line around a part of the area, or around a hole in it.
    ///
    /// @param places the places on the line. The last one is connected to the first one
    /// @param hole   true if it is around a hole
    public record Ring(List<GeoPlace> places, boolean hole) {

        /// Makes the line. It leaves out the last place if it is the same as the first one, as in many files.
        ///
        /// @throws IllegalArgumentException if there are fewer than three places
        public Ring {
            if (places.size() > 1 && places.getFirst().equals(places.getLast())) {
                places = places.subList(0, places.size() - 1);
            }
            places = List.copyOf(places);
            if (places.size() < 3) {
                throw new IllegalArgumentException("An area needs at least three places around it, not " + places.size());
            }
        }

        GeoPlace after(int i) {
            return places.get((i + 1) % places.size());
        }

        /// How many degrees you turn around the Earth when you walk along the line: 0, or 360 when it goes around a pole.
        private double turn() {
            double degrees = 0;
            for (int i = 0; i < places.size(); i++) {
                degrees += places.get(i).degreesEastTo(after(i));
            }
            return degrees;
        }

        boolean aroundPole() {
            return Math.abs(turn()) > 180;
        }

        /// The area between the line and the equator, on a ball with radius 1. What is south of the equator counts as
        /// negative, and so does everything when you walk to the west.
        private double toEquator() {
            double sum = 0;
            for (int i = 0; i < places.size(); i++) {
                double from = Math.toRadians(places.get(i).latitude());
                double to = Math.toRadians(after(i).latitude());
                double half = (to - from) / 2;
                // The mean of the sine of the latitude along this side
                double mean = Math.sin((from + to) / 2) * (half == 0 ? 1 : Math.sin(half) / half);
                sum += Math.toRadians(places.get(i).degreesEastTo(after(i))) * mean;
            }
            return sum;
        }

        /// True if this line goes around the North Pole: then that pole is on the smallest side of it.
        boolean aroundNorthPole() {
            return aroundPole() && toEquator() * Math.signum(turn()) > 0;
        }

        /// The area inside the line, on a ball with radius 1. Half of that ball is 2π.
        private double area() {
            return aroundPole() ? 2 * Math.PI - Math.abs(toEquator()) : Math.abs(toEquator());
        }

        /// Walk from the place straight to the North Pole, and count how often you cross the line. Outside, you cross it an even
        /// number of times: in and out again. If the pole itself is inside, it is the other way around.
        boolean contains(GeoPlace place) {
            boolean inside = aroundNorthPole();
            for (int i = 0; i < places.size(); i++) {
                GeoPlace from = places.get(i);
                double width = from.degreesEastTo(after(i));
                double start = place.degreesEastTo(from);
                double end = place.degreesEastTo(after(i));
                // The second part: on the other side of the Earth, you don't cross it
                if (start < 0 != end < 0 && Math.abs(start + width - end) < 1) {
                    double latitude = from.latitude() - start / width * (after(i).latitude() - from.latitude());
                    if (latitude > place.latitude()) {
                        inside = !inside;
                    }
                }
            }
            return inside;
        }

        private GeoBounds.Span span() {
            double east = 0;
            double least = 0;
            double most = 0;
            for (int i = 0; i < places.size(); i++) {
                east += places.get(i).degreesEastTo(after(i));
                least = Math.min(least, east);
                most = Math.max(most, east);
            }
            double west = Math.IEEEremainder(places.getFirst().longitude() + least, 360);
            return aroundPole() ? new GeoBounds.Span(-180, 360) : new GeoBounds.Span(west, most - least);
        }
    }

    /// Makes the area. Changing the list afterwards does not change the area.
    ///
    /// @throws IllegalArgumentException if there are only holes
    public GeoPolygon {
        rings = List.copyOf(rings);
        if (rings.stream().allMatch(Ring::hole)) {
            throw new IllegalArgumentException("An area needs at least one part that is not a hole");
        }
    }

    /// An area with these places around it, in the order in which you walk around. Both directions are fine.
    public static GeoPolygon of(GeoPlace... places) {
        return of(List.of(places));
    }

    /// An area with these places around it, in the order in which you walk around. Both directions are fine.
    public static GeoPolygon of(List<GeoPlace> places) {
        return new GeoPolygon(List.of(new Ring(places, false)));
    }

    /// Everything within this distance of a place, over the round Earth: where a siren can be heard, or how far a helicopter can
    /// fly. It is drawn as a figure with 360 corners.
    ///
    /// @throws IllegalArgumentException if the radius is not larger than 0, or not smaller than a quarter of the way around the
    ///                                  Earth, 10 007 km
    public static GeoPolygon circle(GeoPlace center, Length radius) {
        if (!(radius.si() > 0 && radius.si() < Math.PI / 2 * Mercator.EARTH_RADIUS)) {
            throw new IllegalArgumentException("The radius is between 0 and 10 007 km, not " + radius);
        }
        return of(IntStream.range(0, 360).mapToObj(i -> center.destination(new Angle(i, Angle.Unit.deg), radius)).toList());
    }

    /// Reads an area from a file in the folder src/main/resources of your project. Every line is one place, just like in
    /// [GeoCorridor#fromResource]. A line with only the word `part` starts a new part, such as an island. A line with only the
    /// word `hole` starts a hole, such as a lake.
    ///
    /// ```
    /// # An island with a lake
    /// 53.0, 5.0
    /// 53.0, 5.4
    /// 53.2, 5.2
    /// hole
    /// 53.05, 5.15
    /// 53.05, 5.25
    /// 53.10, 5.20
    /// ```
    ///
    /// @param name the name of the file, such as "/areas/texel.csv"
    public static GeoPolygon fromResource(String name) {
        List<Ring> rings = new ArrayList<>();
        List<GeoPlace> places = new ArrayList<>();
        boolean[] hole = {false};
        PlaceFile file = new PlaceFile(name);
        file.forEachLine((line, number) -> {
            if (line.equals("part") || line.equals("hole")) {
                // The first line may be the word part
                if (!places.isEmpty() || !rings.isEmpty()) {
                    rings.add(new Ring(places, hole[0]));
                }
                places.clear();
                hole[0] = line.equals("hole");
            } else {
                places.add(file.place(line, number));
            }
        });
        rings.add(new Ring(places, hole[0]));
        return new GeoPolygon(rings);
    }

    /// This area together with another one, such as a country and an island. The two must not overlap.
    public GeoPolygon and(GeoPolygon other) {
        return new GeoPolygon(Stream.concat(rings.stream(), other.rings.stream()).toList());
    }

    /// This area with a hole in it, such as a country without a lake. The hole has to be inside this area. Does the hole have a
    /// hole of its own, such as an island in the lake? Then that belongs to the area again.
    public GeoPolygon without(GeoPolygon hole) {
        return new GeoPolygon(Stream.concat(rings.stream(),
                hole.rings.stream().map(ring -> new Ring(ring.places, !ring.hole))).toList());
    }

    /// How large it is, on the round Earth.
    public Area area() {
        double area = rings.stream().mapToDouble(ring -> ring.hole ? -ring.area() : ring.area()).sum();
        return new Area(area * Mercator.EARTH_RADIUS * Mercator.EARTH_RADIUS, Area.Unit.m2);
    }

    /// True if this place is in the area. For a place exactly on the side, it can be both.
    public boolean contains(GeoPlace place) {
        int inside = 0;
        for (Ring ring : rings) {
            if (ring.contains(place)) {
                inside += ring.hole ? -1 : 1;
            }
        }
        return inside > 0;
    }

    /// The smallest box around this area. With a pole inside, it goes all the way around the Earth.
    public GeoBounds bounds() {
        List<GeoPlace> places = rings.stream().flatMap(ring -> ring.places.stream()).toList();
        double south = places.stream().mapToDouble(GeoPlace::latitude).min().orElseThrow();
        double north = places.stream().mapToDouble(GeoPlace::latitude).max().orElseThrow();
        for (Ring ring : rings) {
            if (ring.aroundPole()) {
                north = ring.aroundNorthPole() ? 90 : north;
                south = ring.aroundNorthPole() ? south : -90;
            }
        }
        return GeoBounds.around(south, north, rings.stream().map(Ring::span).toList());
    }
}
