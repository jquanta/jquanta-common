package jquanta.common.maps;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class RhumbLineTest {

    private static final double DEGREE = 2 * Math.PI * 6_371_008.8 / 360;

    @Test
    public void testHowMuchLongerThanTheShortestWay() {
        // https://www.movable-type.co.uk/scripts/latlong.html: from London to New York about 4%, from New York to Beijing about 30%
        GeoPlace london = new GeoPlace(51.5, -0.13);
        GeoPlace newYork = new GeoPlace(40.71, -74.01);
        GeoPlace beijing = new GeoPlace(39.9, 116.4);
        assertEquals(1.04, longer(london, newYork), 0.005);
        assertEquals(1.30, longer(newYork, beijing), 0.01);
    }

    @Test
    public void testAlongTheEquatorAndStraightNorth() {
        RhumbLine equator = new RhumbLine(new GeoPlace(0, 10), new GeoPlace(0, 40));
        assertEquals(30 * DEGREE, equator.length().si(), 1e-6);
        assertEquals(90, degrees(equator.course()), 1e-9);
        RhumbLine north = new RhumbLine(new GeoPlace(-20, 5), new GeoPlace(60, 5));
        assertEquals(80 * DEGREE, north.length().si(), 1e-6);
        assertEquals(0, degrees(north.course()));
        assertEquals(180, degrees(new RhumbLine(north.to(), north.from()).course()), 1e-9);
    }

    @Test
    public void testStraightWest() {
        // The circle at 60 degrees is half as long as the equator
        RhumbLine west = new RhumbLine(new GeoPlace(60, 20), new GeoPlace(60, -40));
        assertEquals(30 * DEGREE, west.length().si(), 1e-6);
        assertEquals(270, degrees(west.course()), 1e-9);
        assertEquals(new GeoPlace(60, -10), west.pointAt(0.5));
    }

    /** The formula for a straight line to the east is another one. Close to it, the two have to agree. */
    @Test
    public void testAlmostStraightEast() {
        GeoPlace from = new GeoPlace(60, 0);
        double exact = new RhumbLine(from, new GeoPlace(60, 60)).length().si();
        for (double more : new double[] {1e-13, 1e-10, 1e-7, 5.7e-4, 5.8e-4}) {
            RhumbLine line = new RhumbLine(from, new GeoPlace(60 + more, 60));
            // More to the north, the circle is shorter. Halfway is enough for this small difference
            double expected = exact * Math.cos(Math.toRadians(60 + more / 2)) / Math.cos(Math.toRadians(60));
            assertEquals(expected, line.length().si(), 0.01, "more: " + more);
            assertEquals(30, line.pointAt(0.5).longitude(), 1e-3);
        }
    }

    @Test
    public void testAcrossTheLineOf180Degrees() {
        RhumbLine line = new RhumbLine(new GeoPlace(10, 170), new GeoPlace(20, -170));
        assertTrue(degrees(line.course()) > 0 && degrees(line.course()) < 90);
        assertTrue(line.length().si() < 25 * DEGREE);
        // The Mercator map stretches more to the north, so halfway you are not halfway to the east yet
        GeoPlace halfway = line.pointAt(0.5);
        assertEquals(15, halfway.latitude(), 1e-9);
        assertTrue(halfway.longitude() > 179 && halfway.longitude() < 180, halfway.toString());
    }

    @Test
    public void testOneCourseAllTheWay() {
        RhumbLine line = new RhumbLine(new GeoPlace(52.31, 4.76), new GeoPlace(-33.9, 151.2));
        List<GeoPlace> places = line.corridor().places();
        assertEquals(line.from(), places.getFirst());
        assertEquals(line.to(), places.getLast());
        for (int i = 1; i < places.size(); i++) {
            assertEquals(degrees(line.course()), degrees(new RhumbLine(places.get(i - 1), places.get(i)).course()), 1e-6);
        }
        assertEquals(line.length().si(), line.corridor().length().si(), line.length().si() * 1e-5);
        // And on the map, it is a straight line
        MapProjection.Mercator map = new MapProjection.Mercator();
        MapProjection.Point a = map.toMap(line.from());
        MapProjection.Point b = map.toMap(line.pointAt(0.3));
        MapProjection.Point c = map.toMap(line.to());
        assertEquals((c.y() - a.y()) / (c.x() - a.x()), (b.y() - a.y()) / (b.x() - a.x()), 1e-9);
    }

    @Test
    public void testLinesThatDoNotExist() {
        GeoPlace place = new GeoPlace(50, 180);
        assertThrows(IllegalArgumentException.class, () -> new RhumbLine(new GeoPlace(90, 0), place));
        assertThrows(IllegalArgumentException.class, () -> new RhumbLine(place, new GeoPlace(-90, 0)));
        assertThrows(IllegalArgumentException.class, () -> new RhumbLine(place, new GeoPlace(50, -180)));
        assertThrows(IllegalArgumentException.class, () -> new RhumbLine(place, new GeoPlace(10, 0)).pointAt(2));
    }

    private static double longer(GeoPlace from, GeoPlace to) {
        return new RhumbLine(from, to).length().getInUnit(Length.Unit.m) / new GreatCircle(from, to).length().getInUnit(Length.Unit.m);
    }

    private static double degrees(Angle angle) {
        return angle.getInUnit(Angle.Unit.deg);
    }
}
