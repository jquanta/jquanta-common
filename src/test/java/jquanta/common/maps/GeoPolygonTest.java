package jquanta.common.maps;

import org.djunits.quantity.Length;
import org.djunits.quantity.Angle;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class GeoPolygonTest {

    private static final double R = 6_371_008.8;
    private static final double EARTH = 4 * Math.PI * R * R;

    @Test
    public void testAnEighthOfTheEarth() {
        GeoPolygon eighth = GeoPolygon.of(new GeoPlace(0, 0), new GeoPlace(0, 90), new GeoPlace(90, 90), new GeoPlace(90, 0));
        assertEquals(EARTH / 8, eighth.area().si(), EARTH * 1e-14);
        // The same with one corner at the pole, and in the south
        assertEquals(EARTH / 8, GeoPolygon.of(new GeoPlace(0, 0), new GeoPlace(0, -90), new GeoPlace(-90, -90),
                new GeoPlace(-90, 0)).area().si(), EARTH * 1e-14);
        assertEquals(510.1e12, 8 * eighth.area().si(), 0.1e12);
    }

    @Test
    public void testBox() {
        // The area between two latitudes is R² · Δλ · (sin φ₂ − sin φ₁)
        double expected = R * R * Math.toRadians(9) * (Math.sin(Math.toRadians(57)) - Math.sin(Math.toRadians(48)));
        assertEquals(expected, box(48, 3, 57, 12).area().si(), expected * 1e-12);
        assertEquals(expected, box(-57, 3, -48, 12).area().si(), expected * 1e-12);
        // Over the equator, both sides count
        double tropics = R * R * Math.toRadians(9) * 2 * Math.sin(Math.toRadians(20));
        assertEquals(tropics, box(-20, 3, 20, 12).area().si(), tropics * 1e-12);
    }

    @Test
    public void testBothDirectionsAreFine() {
        GeoPolygon polygon = box(48, 3, 57, 12);
        GeoPolygon back = GeoPolygon.of(polygon.rings().getFirst().places().reversed());
        assertEquals(polygon.area().si(), back.area().si(), 1e-3);
        assertTrue(back.contains(new GeoPlace(50, 5)));
    }

    @Test
    public void testSmallAreaIsLikeOnPaper() {
        // One hectare in Utrecht: 100 by 100 meters
        GeoPlace corner = new GeoPlace(52.09, 5.12);
        double north = Math.toDegrees(100 / R);
        double east = north / Math.cos(Math.toRadians(52.09));
        assertEquals(10_000, box(corner.latitude(), corner.longitude(), corner.latitude() + north, corner.longitude() + east).area().si(), 0.5);
    }

    /** A side that isn't straight north or east: cut the area in 100 000 thin slices, and add them. */
    @Test
    public void testSlantedSides() {
        GeoPolygon triangle = GeoPolygon.of(new GeoPlace(10, 0), new GeoPlace(70, 40), new GeoPlace(-20, 60));
        double sum = 0;
        int slices = 100_000;
        for (int i = 0; i < slices; i++) {
            double east = 60 * (i + 0.5) / slices;
            double top = east < 40 ? 10 + 60 * east / 40 : 70 - 90 * (east - 40) / 20;
            double bottom = 10 - 30 * east / 60;
            sum += Math.toRadians(60.0 / slices) * (Math.sin(Math.toRadians(top)) - Math.sin(Math.toRadians(bottom)));
        }
        assertEquals(sum * R * R, triangle.area().si(), triangle.area().si() * 1e-8);
    }

    /** The area is also the part of the places that lie inside. That checks area() and contains() with each other. */
    @Test
    public void testAreaAndContainsAgree() {
        GeoPolygon antarctica = GeoPolygon.of(new GeoPlace(-70, 0), new GeoPlace(-65, 90), new GeoPlace(-75, 180), new GeoPlace(-60, -90));
        List<GeoPolygon> areas = List.of(
                GeoPolygon.of(new GeoPlace(10, 0), new GeoPlace(70, 40), new GeoPlace(-20, 60), new GeoPlace(0, 30)),
                GeoPolygon.of(new GeoPlace(-40, 150), new GeoPlace(30, 170), new GeoPlace(50, -140), new GeoPlace(-10, -170)),
                box(-40, 150, 50, -120).without(box(-20, 170, 20, -170)).and(box(60, 0, 80, 50)),
                antarctica,
                GeoPolygon.of(new GeoPlace(70, 0), new GeoPlace(65, 90), new GeoPlace(75, 180), new GeoPlace(60, -90)));
        for (GeoPolygon area : areas) {
            int inside = 0;
            int all = 0;
            // Rows with the same height on an equal area map
            for (int row = 0; row < 500; row++) {
                double latitude = Math.toDegrees(Math.asin((row + 0.5) / 250 - 1));
                for (int column = 0; column < 1000; column++) {
                    all++;
                    if (area.contains(new GeoPlace(latitude, -180 + 0.36 * (column + 0.5)))) {
                        inside++;
                    }
                }
            }
            assertEquals(area.area().si() / EARTH, (double) inside / all, 0.0005);
        }
        assertTrue(antarctica.contains(new GeoPlace(-90, 0)));
        assertFalse(antarctica.contains(new GeoPlace(90, 0)));
        assertFalse(antarctica.contains(new GeoPlace(-50, 45)));
    }

    /** Many files draw Antarctica with two extra corners at the pole, so that it looks right on a flat map. */
    @Test
    public void testAroundThePoleAsInAFile() {
        List<GeoPlace> places = new ArrayList<>();
        for (int longitude = 180; longitude >= -180; longitude -= 10) {
            places.add(new GeoPlace(-70, longitude));
        }
        double cap = 2 * Math.PI * R * R * (1 - Math.sin(Math.toRadians(70)));
        assertEquals(cap, GeoPolygon.of(places).area().si(), cap * 1e-12);
        places.add(new GeoPlace(-90, -180));
        places.add(new GeoPlace(-90, 180));
        GeoPolygon antarctica = GeoPolygon.of(places);
        assertEquals(cap, antarctica.area().si(), cap * 1e-12);
        assertTrue(antarctica.contains(new GeoPlace(-80, 5)));
        assertFalse(antarctica.contains(new GeoPlace(-60, 5)));
        assertEquals(new GeoBounds(-90, -180, -70, 180), antarctica.bounds());
    }

    @Test
    public void testAcrossTheLineOf180Degrees() {
        GeoPolygon fiji = box(-20, 175, -15, -175);
        assertEquals(box(-20, 0, -15, 10).area().si(), fiji.area().si(), 1);
        assertTrue(fiji.contains(new GeoPlace(-17, 178)));
        assertTrue(fiji.contains(new GeoPlace(-17, 180)));
        assertTrue(fiji.contains(new GeoPlace(-17, -178)));
        assertFalse(fiji.contains(new GeoPlace(-17, 0)));
        assertFalse(fiji.contains(new GeoPlace(-17, -170)));
        assertEquals(new GeoBounds(-20, 175, -15, -175), fiji.bounds());
    }

    @Test
    public void testHolesAndParts() {
        GeoPolygon land = box(10, 10, 20, 20);
        GeoPolygon lake = box(12, 12, 18, 18);
        GeoPolygon island = box(14, 14, 16, 16);
        GeoPolygon country = land.without(lake.without(island)).and(box(30, 10, 31, 11));
        assertEquals(land.area().si() - lake.area().si() + island.area().si() + box(30, 10, 31, 11).area().si(), country.area().si(), 1);
        assertTrue(country.contains(new GeoPlace(11, 11)));
        assertFalse(country.contains(new GeoPlace(13, 13)));
        assertTrue(country.contains(new GeoPlace(15, 15)));
        assertTrue(country.contains(new GeoPlace(30.5, 10.5)));
        assertFalse(country.contains(new GeoPlace(25, 10.5)));
        assertEquals(new GeoBounds(10, 10, 31, 20), country.bounds());
    }

    /** Neighbors share their sides. A place has to be in one of them, and not in both or in none, also at a corner. */
    @Test
    public void testNeighborsLeaveNoGap() {
        GeoPlace middle = new GeoPlace(50, 10);
        GeoPlace[] around = {new GeoPlace(40, 0), new GeoPlace(40, 20), new GeoPlace(60, 20), new GeoPlace(60, 0)};
        for (double latitude = 41; latitude < 60; latitude++) {
            for (double longitude = 1; longitude < 20; longitude++) {
                int found = 0;
                for (int i = 0; i < 4; i++) {
                    if (GeoPolygon.of(middle, around[i], around[(i + 1) % 4]).contains(new GeoPlace(latitude, longitude))) {
                        found++;
                    }
                }
                assertEquals(1, found, latitude + ", " + longitude);
            }
        }
    }

    @Test
    public void testFromFile() {
        GeoPolygon islands = GeoPolygon.fromResource("/areas/islands.csv");
        assertEquals(3, islands.rings().size());
        assertEquals(List.of(false, true, false), islands.rings().stream().map(GeoPolygon.Ring::hole).toList());
        assertEquals(4, islands.rings().getFirst().places().size());
        assertTrue(islands.contains(new GeoPlace(13, 13)));
        assertFalse(islands.contains(new GeoPlace(11.5, 11.5)));
        assertTrue(islands.contains(new GeoPlace(20.2, 10.2)));
        String message = assertThrows(IllegalArgumentException.class, () -> GeoPolygon.fromResource("/areas/wrong.csv")).getMessage();
        assertTrue(message.startsWith("Line 4 of /areas/wrong.csv is not a place: \"lake\""), message);
    }

    @Test
    public void testAreasThatDoNotExist() {
        GeoPlace a = new GeoPlace(0, 0);
        GeoPlace b = new GeoPlace(0, 1);
        assertThrows(IllegalArgumentException.class, () -> GeoPolygon.of(a, b));
        assertThrows(IllegalArgumentException.class, () -> GeoPolygon.of(a, b, a));
        assertThrows(IllegalArgumentException.class, () -> new GeoPolygon(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new GeoPolygon(List.of(new GeoPolygon.Ring(List.of(a, b, new GeoPlace(1, 1)), true))));
    }

    private static GeoPolygon box(double south, double west, double north, double east) {
        return GeoPolygon.of(new GeoPlace(south, west), new GeoPlace(south, east), new GeoPlace(north, east), new GeoPlace(north, west));
    }

    @Test
    public void testCircle() {
        double earth = GeoPlace.EARTH_RADIUS.si();
        for (GeoPlace center : List.of(new GeoPlace(52.09, 5.12), new GeoPlace(-17, 179.9), new GeoPlace(90, 0), new GeoPlace(-85, 40))) {
            for (double radius : new double[] {5_000, 500_000, 3_000_000}) {
                GeoPolygon circle = GeoPolygon.circle(center, new Length(radius, Length.Unit.m));
                // The part of a ball around a place: 2πR²(1 - cos(r / R))
                double area = 2 * Math.PI * earth * earth * 2 * Math.pow(Math.sin(radius / earth / 2), 2);
                assertEquals(1, circle.area().si() / area, 0.002, center + " with " + radius);
                assertTrue(circle.contains(center), center + " with " + radius);
                for (int course = 0; course < 360; course += 45) {
                    Angle angle = new Angle(course, Angle.Unit.deg);
                    assertTrue(circle.contains(center.destination(angle, new Length(0.98 * radius, Length.Unit.m))));
                    assertFalse(circle.contains(center.destination(angle, new Length(1.02 * radius, Length.Unit.m))));
                }
            }
        }
        for (double wrong : new double[] {0, -1, 10_008_000, Double.NaN}) {
            assertThrows(IllegalArgumentException.class,
                    () -> GeoPolygon.circle(new GeoPlace(0, 0), new Length(wrong, Length.Unit.m)));
        }
    }
}
