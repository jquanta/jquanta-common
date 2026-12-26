package jquanta.common.maps;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class GreatCircleTest {

    private static final GeoPlace SCHIPHOL = new GeoPlace(52.3086, 4.7639);
    private static final GeoPlace VANCOUVER = new GeoPlace(49.1939, -123.1839);

    @Test
    public void testTheExampleOfWikipedia() {
        // https://en.wikipedia.org/wiki/Great-circle_navigation: from Valparaíso to Shanghai
        GreatCircle ship = new GreatCircle(new GeoPlace(-33, -71.6), new GeoPlace(31.4, 121.8));
        assertEquals(18743, ship.length().getInUnit(Length.Unit.km), 0.5);
        // Wikipedia gives -94.41 and -78.42 degrees: that is 265.59 and 281.58 on a compass
        assertEquals(265.59, degrees(ship.startCourse()), 0.005);
        assertEquals(281.58, degrees(ship.endCourse()), 0.005);
        assertPlace(-6.81, -159.18, ship.pointAt(0.5), 0.005);
    }

    @Test
    public void testFromAmsterdamToVancouver() {
        // PROJ, a program for maps, gives the same numbers for a ball of this size
        GreatCircle flight = new GreatCircle(SCHIPHOL, VANCOUVER);
        assertEquals(7_707_265.7298, flight.length().si(), 0.01);
        assertEquals(326.574744722, degrees(flight.startCourse()), 1e-6);
        assertEquals(211.022038874, degrees(flight.endCourse()), 1e-6);
    }

    @Test
    public void testDestination() {
        assertPlace(67.8646143765, -91.5826548211, SCHIPHOL.destination(new Angle(328, Angle.Unit.deg), new Length(5000, Length.Unit.km)), 1e-9);
        // A quarter of the Earth to the north from the equator is the pole
        Length quarter = GeoPlace.EARTH_RADIUS.scaleBy(Math.PI / 2);
        assertEquals(90, new GeoPlace(0, 20).destination(new Angle(0, Angle.Unit.deg), quarter).latitude(), 1e-6);
        // To the east, over the line of 180 degrees
        assertPlace(0, -100, new GeoPlace(0, 170).destination(new Angle(90, Angle.Unit.deg), quarter), 1e-9);
    }

    @Test
    public void testDestinationArrivesWhereTheGreatCircleGoes() {
        GreatCircle flight = new GreatCircle(SCHIPHOL, VANCOUVER);
        for (double part : new double[] {0.1, 0.5, 0.9, 1}) {
            GeoPlace there = SCHIPHOL.destination(flight.startCourse(), flight.length().scaleBy(part));
            assertEquals(0, there.distanceTo(flight.pointAt(part)).si(), 0.01);
        }
    }

    @Test
    public void testRouteHasTheRealLengthAndTheRealEnds() {
        GreatCircle flight = new GreatCircle(SCHIPHOL, VANCOUVER);
        GeoCorridor route = flight.corridor();
        assertEquals(SCHIPHOL, route.places().getFirst());
        assertEquals(VANCOUVER, route.places().getLast());
        assertEquals(flight.length().si(), route.length().si(), 0.01);
        for (int i = 1; i < route.places().size(); i++) {
            assertTrue(route.places().get(i - 1).distanceTo(route.places().get(i)).si() <= 50_001);
        }
        // It goes over Greenland, far to the north of both cities
        assertTrue(route.places().stream().mapToDouble(GeoPlace::latitude).max().orElseThrow() > 65);
        // A short way is still a route
        assertEquals(2, new GreatCircle(SCHIPHOL, new GeoPlace(52.31, 4.77)).corridor().places().size());
    }

    @Test
    public void testAcrossTheLineOf180Degrees() {
        GreatCircle fiji = new GreatCircle(new GeoPlace(0, 170), new GeoPlace(0, -170));
        assertEquals(20 / 360.0 * 2 * Math.PI * 6371.0088, fiji.length().getInUnit(Length.Unit.km), 1e-6);
        assertEquals(90, degrees(fiji.startCourse()), 1e-9);
        assertPlace(0, 175, fiji.pointAt(0.25), 1e-9);
        assertPlace(0, -175, fiji.pointAt(0.75), 1e-9);
    }

    @Test
    public void testOverThePole() {
        GreatCircle over = new GreatCircle(new GeoPlace(80, 10), new GeoPlace(80, -170));
        assertEquals(0, degrees(over.startCourse()), 1e-9);
        assertEquals(180, degrees(over.endCourse()), 1e-9);
        assertEquals(90, over.pointAt(0.5).latitude(), 1e-6);
        // From a pole, you can only go south
        assertEquals(180, degrees(new GreatCircle(new GeoPlace(90, 0), new GeoPlace(50, 0)).startCourse()), 1e-9);
    }

    @Test
    public void testWithoutASingleShortestWay() {
        String same = assertThrows(IllegalArgumentException.class, () -> new GreatCircle(SCHIPHOL, SCHIPHOL)).getMessage();
        assertTrue(same.endsWith("they are the same place."), same);
        // Not on the equator, so the numbers are rounded a little
        GeoPlace opposite = new GeoPlace(-52.3086, 4.7639 - 180);
        String far = assertThrows(IllegalArgumentException.class, () -> new GreatCircle(SCHIPHOL, opposite)).getMessage();
        assertTrue(far.endsWith("they are on opposite sides of the Earth."), far);
        assertThrows(IllegalArgumentException.class, () -> new GreatCircle(new GeoPlace(90, 0), new GeoPlace(90, 50)));
    }

    @Test
    public void testAlmostOppositePlacesStillWork() {
        // 11 meters from the opposite place
        GreatCircle far = new GreatCircle(new GeoPlace(0, 0), new GeoPlace(0.0001, 180));
        assertPlace(90, 0, far.pointAt(0.5), 0.001);
        assertEquals(0, degrees(far.startCourse()), 1e-6);
    }

    @Test
    public void testPartOfTheWay() {
        GreatCircle flight = new GreatCircle(SCHIPHOL, VANCOUVER);
        assertPlace(52.3086, 4.7639, flight.pointAt(0), 1e-9);
        assertPlace(49.1939, -123.1839, flight.pointAt(1), 1e-9);
        for (double wrong : new double[] {-0.1, 1.1, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> flight.pointAt(wrong));
        }
    }

    @Test
    public void testNorthIsZeroAndNot360() {
        assertEquals(0, degrees(GeoPlace.compass(-1e-20)));
        assertEquals(359, degrees(GeoPlace.compass(Math.toRadians(-1))), 1e-9);
    }

    private static void assertPlace(double latitude, double longitude, GeoPlace place, double precision) {
        assertEquals(latitude, place.latitude(), precision);
        if (Math.abs(latitude) < 90) {
            assertEquals(longitude, place.longitude(), precision);
        }
    }

    private static double degrees(Angle angle) {
        return angle.getInUnit(Angle.Unit.deg);
    }
}
