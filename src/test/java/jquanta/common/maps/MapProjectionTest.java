package jquanta.common.maps;

import jquanta.common.maps.MapProjection.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class MapProjectionTest {

    private static final GeoPlace UTRECHT = new GeoPlace(52.09, 5.12);
    private static final GeoPlace SYDNEY = new GeoPlace(-33.9, 151.2);
    private static final GeoPlace NUUK = new GeoPlace(64.1, -51.7);
    private static final GeoPlace AMSTERDAM = new GeoPlace(52.37, 4.89);

    private static final List<MapProjection> ALL = List.of(new MapProjection.Mercator(), new EqualArea(), new Equirectangular(),
            new AzimuthalEquidistant(AMSTERDAM), new AzimuthalEquidistant(new GeoPlace(90, 0)),
            new AzimuthalEqualArea(AMSTERDAM), new AzimuthalEqualArea(new GeoPlace(90, 0)));

    /** The numbers come from PROJ, a program that most makers of maps use, for a ball with radius 1. */
    @Test
    public void testSameNumbersAsProj() {
        assertPoint(0.089360858, 1.068715676, new MapProjection.Mercator().toMap(UTRECHT));
        assertPoint(2.638937829, -0.62955411, new MapProjection.Mercator().toMap(SYDNEY));
        assertPoint(0.063187668, 1.115781776, new EqualArea().toMap(UTRECHT));
        assertPoint(-0.638047355, 1.272166811, new EqualArea().toMap(NUUK));
        MapProjection fromAmsterdam = new AzimuthalEquidistant(AMSTERDAM);
        assertPoint(0.002466457, -0.004883006, fromAmsterdam.toMap(UTRECHT));
        assertPoint(2.384098555, 1.068828099, fromAmsterdam.toMap(SYDNEY));
        assertPoint(-0.38275004, 0.376590793, fromAmsterdam.toMap(NUUK));
    }

    @Test
    public void testSameStretchAsProj() {
        assertStretch(1.627543, 1.627543, 2.648898, new MapProjection.Mercator().stretch(UTRECHT));
        assertStretch(0.617731, 1.618828, 1, new EqualArea().stretch(NUUK));
        assertStretch(3.553975, 3.896591, 5.178239, new AzimuthalEquidistant(AMSTERDAM).stretch(SYDNEY));
        assertStretch(1.049369, 1.000369, 1.04972, new AzimuthalEquidistant(AMSTERDAM).stretch(NUUK));
    }

    @Test
    public void testThereAndBack() {
        for (MapProjection projection : ALL) {
            // Mercator ends at 85 degrees
            for (int latitude = -85; latitude <= 85; latitude += 5) {
                for (int longitude = -175; longitude <= 180; longitude += 5) {
                    GeoPlace place = new GeoPlace(latitude, longitude);
                    Point point = projection.toMap(place);
                    assertTrue(projection.contains(point));
                    assertEquals(0, projection.toPlace(point).distanceTo(place).si(), 0.1, projection + " " + place);
                }
            }
        }
    }

    /** Measure the stretch with a very small step on the map, and compare it with the formula. */
    @Test
    public void testStretchIsWhatYouMeasure() {
        double step = 1e-4;
        double onEarth = Math.toRadians(step);
        for (MapProjection projection : ALL) {
            for (GeoPlace place : List.of(UTRECHT, SYDNEY, NUUK, new GeoPlace(0, 0), new GeoPlace(-80, 100))) {
                Point south = projection.toMap(new GeoPlace(place.latitude() - step / 2, place.longitude()));
                Point north = projection.toMap(new GeoPlace(place.latitude() + step / 2, place.longitude()));
                double wide = step / 2 / Math.cos(Math.toRadians(place.latitude()));
                Point west = projection.toMap(new GeoPlace(place.latitude(), place.longitude() - wide));
                Point east = projection.toMap(new GeoPlace(place.latitude(), place.longitude() + wide));
                Stretch stretch = projection.stretch(place);
                String where = projection + " " + place;
                assertEquals(Math.hypot(north.x() - south.x(), north.y() - south.y()) / onEarth, stretch.north(), 1e-4, where);
                assertEquals(Math.hypot(east.x() - west.x(), east.y() - west.y()) / onEarth, stretch.east(), 1e-4, where);
                double area = (east.x() - west.x()) * (north.y() - south.y()) - (east.y() - west.y()) * (north.x() - south.x());
                assertEquals(area / onEarth / onEarth, stretch.area(), 2e-4, where);
            }
        }
    }

    @Test
    public void testMercatorAt60Degrees() {
        assertStretch(2, 2, 4, new MapProjection.Mercator().stretch(new GeoPlace(60, 10)));
    }

    /** The background of SimpleMap has the same map, but is 1 wide, and starts at the top. */
    @Test
    public void testMercatorIsTheMapOfSimpleMap() {
        Point point = new MapProjection.Mercator().toMap(UTRECHT);
        assertEquals(jquanta.common.maps.Mercator.x(5.12), 0.5 + point.x() / (2 * Math.PI), 1e-12);
        assertEquals(jquanta.common.maps.Mercator.y(52.09), 0.5 - point.y() / (2 * Math.PI), 1e-12);
    }

    @Test
    public void testPoles() {
        GeoPlace pole = new GeoPlace(90, 0);
        Point top = new MapProjection.Mercator().toMap(pole);
        assertEquals(Math.PI, top.y(), 1e-6);
        assertEquals(85.0511, new MapProjection.Mercator().toPlace(top).latitude(), 1e-4);
        assertEquals(Double.POSITIVE_INFINITY, new MapProjection.Mercator().stretch(pole).area());
        assertEquals(new Stretch(0, Double.POSITIVE_INFINITY, 1), new EqualArea().stretch(new GeoPlace(-90, 0)));
        assertEquals(Double.POSITIVE_INFINITY, new Equirectangular().stretch(pole).area());
    }

    @Test
    public void testDistancesFromOnePlace() {
        AzimuthalEquidistant map = new AzimuthalEquidistant(AMSTERDAM);
        assertEquals(new Point(0, 0), map.toMap(AMSTERDAM));
        assertEquals(new Stretch(1, 1, 1), map.stretch(AMSTERDAM));
        GeoPlace opposite = new GeoPlace(-52.37, 4.89 - 180);
        Point edge = map.toMap(opposite);
        assertEquals(Math.PI, Math.hypot(edge.x(), edge.y()), 1e-6);
        assertEquals(Double.POSITIVE_INFINITY, map.stretch(opposite).east());
        assertEquals(0, map.toPlace(new Point(0, Math.PI)).distanceTo(opposite).si(), 0.2);
        // The corners of the square around the round map are not on the Earth
        assertFalse(map.contains(new Point(3, 3)));
        assertThrows(IllegalArgumentException.class, () -> map.toPlace(new Point(3, 3)));
    }

    /** The numbers come from the formula in "Map Projections" of John Snyder, page 185. It works in another way. */
    @Test
    public void testEqualAreaFromOnePlace() {
        AzimuthalEqualArea map = new AzimuthalEqualArea(AMSTERDAM);
        assertPoint(0, 0, map.toMap(AMSTERDAM));
        assertPoint(0.002466454, -0.004883000, map.toMap(UTRECHT));
        assertPoint(1.761555585, 0.789732498, map.toMap(SYDNEY));
        assertPoint(-0.378168508, 0.372082987, map.toMap(NUUK));
        // The North Pole is the middle, so the equator is a circle with half of the area of the whole map
        Point equator = new AzimuthalEqualArea(new GeoPlace(90, 0)).toMap(new GeoPlace(0, 30));
        assertEquals(Math.sqrt(2), Math.hypot(equator.x(), equator.y()), 1e-9);
        GeoPlace opposite = new GeoPlace(-52.37, 4.89 - 180);
        assertEquals(new Stretch(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 1), map.stretch(opposite));
        assertEquals(0, map.toPlace(new Point(0, 2)).distanceTo(opposite).si(), 0.2);
        assertThrows(IllegalArgumentException.class, () -> map.toPlace(new Point(1.9, 1.9)));
    }

    @Test
    public void testCornersOfTheWorld() {
        for (MapProjection projection : ALL.subList(0, 3)) {
            Point corner = projection.toMap(new GeoPlace(90, 180));
            assertEquals(projection.width() / 2, corner.x(), 1e-6);
            assertEquals(projection.height() / 2, corner.y(), 1e-6);
            assertTrue(projection.contains(corner));
            assertThrows(IllegalArgumentException.class, () -> projection.toPlace(new Point(0, projection.height())));
            assertThrows(IllegalArgumentException.class, () -> projection.toPlace(new Point(-projection.width(), 0)));
        }
    }

    private static void assertPoint(double x, double y, Point point) {
        assertEquals(x, point.x(), 1e-8);
        assertEquals(y, point.y(), 1e-8);
    }

    private static void assertStretch(double north, double east, double area, Stretch stretch) {
        assertEquals(north, stretch.north(), 1e-6);
        assertEquals(east, stretch.east(), 1e-6);
        assertEquals(area, stretch.area(), 2e-6);
    }
}
