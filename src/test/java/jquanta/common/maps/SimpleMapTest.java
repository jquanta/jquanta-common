package jquanta.common.maps;

import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;
import org.jxmapviewer.cache.LocalCache;

import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Arrays;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JTextArea;

import static org.junit.jupiter.api.Assertions.*;

public class SimpleMapTest {

    private static final int FIRST = SimpleMap.COLORS[0].getRGB();
    private static final GeoCorridor EAST = GeoCorridor.of(new GeoPlace(0, 10), new GeoPlace(0, 10.2));

    /** The tests need no internet: there are no tiles, so there are only lines and zones. */
    private static final LocalCache NO_TILES = new LocalCache() {
        @Override
        public InputStream get(URL address) throws IOException {
            throw new IOException("No internet");
        }

        @Override
        public void put(URL address, InputStream tile) {
        }
    };

    @Test
    public void testRouteIsInTheMiddle() {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        BufferedImage image = image(map);
        assertEquals(FIRST, image.getRGB(400, 300));
        assertNotEquals(FIRST, image.getRGB(400, 310));
        assertNotEquals(FIRST, image.getRGB(5, 300));
        assertNotEquals(FIRST, image.getRGB(795, 300));
    }

    @Test
    public void testZoneHasTheRightWidth() {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        map.addBuffer("zone", EAST, new Length(2, Length.Unit.km));
        BufferedImage image = image(map);
        int empty = image.getRGB(400, 590);
        int high = 0;
        for (int y = 0; y < 600; y++) {
            high += image.getRGB(400, y) == empty ? 0 : 1;
        }
        int wide = 0;
        for (int x = 0; x < 800; x++) {
            wide += image.getRGB(x, 304 + 5) == empty ? 0 : 1;
        }
        // The route is 22.24 km long. The zone is 4 km high, and 2 km longer at both ends.
        assertEquals(4 / 26.24, high / (double) wide, 0.01);
        assertEquals(FIRST, image.getRGB(400, 300));
    }

    @Test
    public void testBothSourcesShowTheSamePlace() {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        assertEquals(map.createImage(800, 600, MapSource.MAPBOX_OUTDOORS, NO_TILES).getRGB(400, 300),
                map.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES).getRGB(400, 300));
    }

    @Test
    public void testAddressOfATile() {
        // Mapbox has tiles of 512 pixels, so it needs one zoom level less for the same view
        assertEquals("https://tile.openstreetmap.org/11/5/6.png", MapSource.OPENSTREETMAP.info().getTileUrl(5, 6, 8));
        assertEquals("https://api.mapbox.com/styles/v1/mapbox/outdoors-v12/tiles/512/10/5/6@2x",
                MapSource.MAPBOX_OUTDOORS.info().getTileUrl(5, 6, 8));
    }

    @Test
    public void testLinkKnowsThePlace() {
        assertEquals("https://apps.mapbox.com/feedback/#/5.1200/52.0900/10",
                MapSource.MAPBOX_OUTDOORS.links().getLast().address(new GeoPlace(52.09, 5.12), 10));
    }

    @Test
    public void testZoomKeepsThePlaceUnderTheMouse() {
        MapView map = map();
        int zoom = map.getZoom();
        // The west end of the route. Two times as close, it is still under the mouse.
        double before = longitude(map, 150);
        click(map, MouseEvent.MOUSE_CLICKED, 150, 300, 2);
        assertEquals(zoom - 1, map.getZoom());
        assertEquals(before, longitude(map, 150), 0.001);
        turnWheel(map, 1);
        assertEquals(zoom, map.getZoom());
        assertEquals(before, longitude(map, 150), 0.001);
    }

    @Test
    public void testSmallStepsOfTheWheelComeTogether() {
        MapView map = map();
        int zoom = map.getZoom();
        for (int i = 0; i < 4; i++) {
            turnWheel(map, -0.2);
        }
        assertEquals(zoom, map.getZoom());
        turnWheel(map, -0.3);
        assertEquals(zoom - 1, map.getZoom());
    }

    @Test
    public void testZoomStopsAtBothEnds() {
        MapView map = map();
        map.zoom(-100);
        assertEquals(0, map.getZoom());
        map.zoom(100);
        assertEquals(MapSource.FARTHEST, map.getZoom());
    }

    @Test
    public void testDragMovesTheMap() {
        MapView map = map();
        double before = longitude(map, 400);
        click(map, MouseEvent.MOUSE_PRESSED, 400, 300, 1);
        click(map, MouseEvent.MOUSE_DRAGGED, 300, 300, 1);
        click(map, MouseEvent.MOUSE_RELEASED, 300, 300, 1);
        assertEquals(before, longitude(map, 300), 0.001);
        map.fit();
        assertEquals(before, longitude(map, 400), 0.001);
        map.pan(1, 0);
        assertEquals(before, longitude(map, 200), 0.001);
    }

    @Test
    public void testInfoIsInThePanel() {
        JComponent panel = new InfoPanel(List.of(new InfoPanel.Info("Length", "26.2 km"), new InfoPanel.Info("Question", "How long? ".repeat(30))));
        List<String> texts = Arrays.stream(panel.getComponents()).filter(part -> part instanceof JTextArea)
                .map(part -> ((JTextArea) part).getText()).toList();
        assertEquals(List.of("Length", "26.2 km", "Question"), texts.subList(0, 3));
        // A long text gets more lines, and doesn't make the panel wider
        assertTrue(panel.getPreferredSize().width <= 300, panel.getPreferredSize().toString());
        assertTrue(panel.getPreferredSize().height > 200, panel.getPreferredSize().toString());
    }

    @Test
    public void testEmptyMap() {
        assertEquals(800, image(new SimpleMap("")).getWidth());
    }

    @Test
    public void testImpossibleZoneIsRefused() {
        SimpleMap map = new SimpleMap("");
        assertThrows(IllegalArgumentException.class, () -> map.addBuffer("zone", EAST, new Length(0, Length.Unit.m)));
        assertThrows(IllegalArgumentException.class, () -> map.addBuffer("zone", EAST, new Length(Double.NaN, Length.Unit.m)));
    }

    private static MapView map() {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        return map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES).map;
    }

    private static double longitude(MapView map, int x) {
        return map.convertPointToGeoPosition(new Point(x, 300)).getLongitude();
    }

    private static void click(MapView map, int kind, int x, int y, int times) {
        map.dispatchEvent(new MouseEvent(map, kind, 0, MouseEvent.BUTTON1_DOWN_MASK, x, y, times, false, MouseEvent.BUTTON1));
    }

    private static void turnWheel(MapView map, double steps) {
        map.dispatchEvent(new MouseWheelEvent(map, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, 150, 300, 150, 300, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, (int) steps, steps));
    }

    private static BufferedImage image(SimpleMap map) {
        return map.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES);
    }
}
