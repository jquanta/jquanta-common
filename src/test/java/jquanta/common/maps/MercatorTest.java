package jquanta.common.maps;

import org.junit.jupiter.api.Test;
import org.jxmapviewer.viewer.DefaultTileFactory;
import org.jxmapviewer.viewer.GeoPosition;

import java.awt.geom.Path2D;
import java.awt.geom.Point2D;

import static org.junit.jupiter.api.Assertions.*;

public class MercatorTest {

    @Test
    public void testMiddleAndCorners() {
        assertEquals(0.5, Mercator.x(0));
        assertEquals(0.5, Mercator.y(0), 1e-12);
        assertEquals(0, Mercator.y(85.05112878), 1e-9);
        assertEquals(1, Mercator.y(-90), 1e-9);
    }

    /** Our lines are drawn with our own formula, and the tiles with the one of JXMapViewer2. They have to agree. */
    @Test
    public void testSameAsTheTiles() {
        for (MapSource source : MapSource.values()) {
            for (int zoom : new int[] {0, 5, 17}) {
                double world = MapSource.LARGEST_WORLD >> zoom;
                Point2D point = new DefaultTileFactory(source.info()).geoToPixel(new GeoPosition(52.09, 5.12), zoom);
                assertEquals(point.getX(), Mercator.x(5.12) * world, 0.01);
                assertEquals(point.getY(), Mercator.y(52.09) * world, 0.01);
            }
        }
    }

    @Test
    public void testZoneAgreesWithDistance() {
        GeoCorridor corridor = GeoCorridor.of(new GeoPlace(52, 5), new GeoPlace(52.05, 5.1), new GeoPlace(52.0, 5.15));
        Path2D zone = Shapes.zone(corridor, 1000);
        int inside = 0;
        for (double latitude = 51.95; latitude < 52.1; latitude += 0.001) {
            for (double longitude = 4.95; longitude < 5.2; longitude += 0.001) {
                double distance = corridor.distanceFrom(new GeoPlace(latitude, longitude)).si();
                boolean drawn = zone.contains(Mercator.x(longitude), Mercator.y(latitude));
                if (distance < 995) {
                    assertTrue(drawn, latitude + ", " + longitude + ": " + distance);
                    inside++;
                } else if (distance > 1005) {
                    assertFalse(drawn, latitude + ", " + longitude + ": " + distance);
                }
            }
        }
        assertTrue(inside > 1000);
    }

    @Test
    public void testLineAcrossTheEdgeOfTheMapIsShort() {
        Path2D line = Shapes.line(GeoCorridor.of(new GeoPlace(0, 179), new GeoPlace(0, -179)));
        assertEquals(2 / 360.0, line.getBounds2D().getWidth(), 1e-9);
    }
}
