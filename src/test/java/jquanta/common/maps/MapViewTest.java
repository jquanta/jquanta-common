package jquanta.common.maps;

import org.junit.jupiter.api.Test;
import org.jxmapviewer.cache.LocalCache;
import org.jxmapviewer.viewer.GeoPosition;

import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tiles here are made by the test itself, so the test needs no internet.
 */
public class MapViewTest {

    private static final int WIDTH = 800;
    private static final int HEIGHT = 600;
    private static final int LEFT = 0x3366CC;
    private static final int RIGHT = 0xCC6633;
    private static final GeoCorridor EAST = GeoCorridor.of(new GeoPlace(0, 10), new GeoPlace(0, 10.2));
    private static final GeoCorridor NORTH = GeoCorridor.of(new GeoPlace(10, 10), new GeoPlace(12, 10));

    /** Tiles of OpenStreetMap, with one color on the left half and another one on the right half. */
    private static class Tiles implements LocalCache {

        /** The zoom levels of OpenStreetMap that have tiles. Without internet, the other ones never come. */
        private final Set<Integer> levels;
        final List<String> asked = new CopyOnWriteArrayList<>();

        Tiles(Integer... levels) {
            this.levels = Set.of(levels);
        }

        @Override
        public InputStream get(URL address) throws IOException {
            asked.add(address.getPath());
            if (!levels.contains(Integer.parseInt(address.getPath().split("/")[1]))) {
                throw new IOException("No internet");
            }
            return new ByteArrayInputStream(TILE);
        }

        @Override
        public void put(URL address, InputStream tile) {
        }
    }

    private static final byte[] TILE = tile();

    @Test
    public void testTilesAreDrawn() throws InterruptedException {
        Tiles tiles = new Tiles(farthestLevel());
        MapView map = new SimpleMap("").panel(WIDTH, HEIGHT, MapSource.OPENSTREETMAP, tiles).map;
        assertEquals(MapSource.FARTHEST, map.getZoom(), "the whole world");
        // The world is 1024 pixels wide, so the middle of the window is the left side of the third tile
        waitUntil(map, WIDTH / 2 + 10, HEIGHT / 2, LEFT);
        // The tiles come one by one, so the second tile can come after the third
        waitUntil(map, WIDTH / 2 - 10, HEIGHT / 2, RIGHT);
    }

    @Test
    public void testOnlyTheTilesThatYouSeeAreAskedFor() throws InterruptedException {
        Tiles tiles = new Tiles(farthestLevel());
        MapView map = new SimpleMap("").panel(WIDTH, HEIGHT, MapSource.OPENSTREETMAP, tiles).map;
        // Only a small part in the top left corner. The window starts 212 pixels below the top of the world, and the
        // second row of tiles starts at 256 pixels, so this part shows only the tile in the first column and the first row.
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        long tooLate = System.currentTimeMillis() + 10_000;
        while ((image.getRGB(5, 5) & 0xFFFFFF) != LEFT && System.currentTimeMillis() < tooLate) {
            Graphics2D graphics = image.createGraphics();
            graphics.setClip(0, 0, 40, 40);
            map.paint(graphics);
            graphics.dispose();
            Thread.sleep(5);
        }
        assertEquals(LEFT, image.getRGB(5, 5) & 0xFFFFFF);
        assertEquals(List.of("/" + farthestLevel() + "/0/0.png"), tiles.asked.stream().distinct().toList());
    }

    @Test
    public void testATileFartherAwayHelpsUntilTheTileComes() throws InterruptedException {
        // Only the tiles one step farther away come
        Tiles tiles = new Tiles(farthestLevel());
        MapView map = new SimpleMap("").panel(WIDTH, HEIGHT, MapSource.OPENSTREETMAP, tiles).map;
        map.zoom(-1);
        assertEquals(MapSource.FARTHEST - 1, map.getZoom());
        // Two times as close, the world is 2048 pixels wide. The middle of the window is the left side of the fifth
        // tile. That is the left quarter of the third tile that is farther away.
        waitUntil(map, WIDTH / 2 + 200, HEIGHT / 2, LEFT);
        // The sixth tile shows the right quarter of it
        waitUntil(map, WIDTH / 2 + 300, HEIGHT / 2, RIGHT);
    }

    @Test
    public void testOnlyADoubleClickWithTheLeftButtonZooms() {
        MapView map = map(EAST);
        int zoom = map.getZoom();
        click(map, 1, MouseEvent.BUTTON1);
        click(map, 2, MouseEvent.BUTTON3);
        assertEquals(zoom, map.getZoom());
        click(map, 2, MouseEvent.BUTTON1);
        assertEquals(zoom - 1, map.getZoom());
    }

    @Test
    public void testTheWheelDoesNotZoomTooQuickly() {
        MapView map = map(EAST);
        int zoom = map.getZoom();
        turnWheel(map, 1000, 1);
        assertEquals(zoom + 1, map.getZoom());
        turnWheel(map, 1050, 1);
        assertEquals(zoom + 1, map.getZoom(), "too soon after the last step");
        turnWheel(map, 1200, 1);
        assertEquals(zoom + 2, map.getZoom());
    }

    @Test
    public void testAnotherSourceShowsTheSamePlace() {
        MapView map = map(EAST);
        map.zoom(-2);
        int zoom = map.getZoom();
        GeoPlace place = map.place();
        map.show(MapSource.MAPBOX_OUTDOORS, null);
        assertEquals(zoom, map.getZoom());
        assertEquals(place.longitude(), map.place().longitude(), 1e-6);
        assertEquals(place.latitude(), map.place().latitude(), 1e-6);
    }

    @Test
    public void testThePlaceInTheMiddle() {
        MapView map = map(EAST);
        assertEquals(10.1, map.place().longitude(), 1e-3);
        assertEquals(0, map.place().latitude(), 1e-3);
    }

    @Test
    public void testThePlaceInTheMiddleIsAlwaysOnTheEarth() {
        MapView map = map(EAST);
        map.zoom(100);
        // The whole world is 1024 pixels wide, and one step is 200 pixels. So this goes around the world.
        for (int i = 0; i < 7; i++) {
            map.pan(1, 0);
        }
        assertEquals(10.1 + 1400 / 1024.0 * 360 - 360, map.place().longitude(), 1e-3);
    }

    @Test
    public void testARouteFromSouthToNorthFits() {
        MapView map = map(NORTH);
        Point2D south = map.convertGeoPositionToPoint(new GeoPosition(10, 10));
        Point2D north = map.convertGeoPositionToPoint(new GeoPosition(12, 10));
        assertTrue(north.getY() > 0 && south.getY() < HEIGHT, north + " " + south);
        // One step closer, it would not fit any more
        assertTrue(south.getY() - north.getY() > (HEIGHT - 120) / 2.0, north + " " + south);
    }

    @Test
    public void testBoundsAcrossTheDateLine() {
        // A route from Vancouver to Tokyo goes west past x = 0. Tokyo itself is at x = 0.89, one world further.
        Rectangle2D flight = new Rectangle2D.Double(-0.11, 0.30, 0.27, 0.10);
        Rectangle2D vancouver = new Rectangle2D.Double(0.16, 0.35, 0, 0);
        Rectangle2D tokyo = new Rectangle2D.Double(0.89, 0.40, 0, 0);
        assertBounds(-0.11, 0.30, 0.27, 0.10, List.of(flight, vancouver, tokyo));
        assertBounds(0.89, 0.30, 0.27, 0.10, List.of(tokyo, vancouver, flight));
        // Only the places: the short way, over the Pacific Ocean
        assertBounds(0.89, 0.35, 0.27, 0.05, List.of(tokyo, vancouver));
        assertBounds(-0.11, 0.35, 0.27, 0.05, List.of(vancouver, tokyo));
    }

    @Test
    public void testBoundsAwayFromTheDateLineAreThePlainUnion() {
        Rectangle2D netherlands = new Rectangle2D.Double(0.512, 0.33, 0.004, 0.003);
        Rectangle2D utrecht = new Rectangle2D.Double(0.514, 0.335, 0, 0);
        Rectangle2D newYork = new Rectangle2D.Double(0.294, 0.37, 0, 0);
        // A route from Tokyo to Vancouver goes east past x = 1, and alone it stays there
        Rectangle2D flight = new Rectangle2D.Double(0.89, 0.30, 0.27, 0.10);
        for (List<Rectangle2D> rectangles : List.of(List.of(netherlands), List.of(netherlands, utrecht),
                List.of(utrecht, netherlands, newYork), List.of(flight))) {
            assertEquals(rectangles.stream().reduce(Rectangle2D::createUnion).orElseThrow(), MapView.bounds(rectangles));
        }
        // Exactly half the world: both ways are as wide, and nothing moves
        Rectangle2D west = new Rectangle2D.Double(0.25, 0.5, 0, 0);
        Rectangle2D east = new Rectangle2D.Double(0.75, 0.5, 0, 0);
        assertEquals(new Rectangle2D.Double(0.25, 0.5, 0.5, 0), MapView.bounds(List.of(west, east)));
        assertEquals(new Rectangle2D.Double(0, 0.1, 1, 0.8), MapView.bounds(List.of()), "nothing: the whole world");
    }

    private static void assertBounds(double x, double y, double width, double height, List<Rectangle2D> rectangles) {
        Rectangle2D bounds = MapView.bounds(rectangles);
        assertEquals(x, bounds.getX(), 1e-9, bounds.toString());
        assertEquals(y, bounds.getY(), 1e-9, bounds.toString());
        assertEquals(width, bounds.getWidth(), 1e-9, bounds.toString());
        assertEquals(height, bounds.getHeight(), 1e-9, bounds.toString());
    }

    /** The level of OpenStreetMap that shows the whole world. */
    private static int farthestLevel() {
        return MapSource.OPENSTREETMAP.level(MapSource.FARTHEST);
    }

    private static MapView map(GeoCorridor corridor) {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("route", corridor);
        return map.panel(WIDTH, HEIGHT, MapSource.OPENSTREETMAP, new Tiles()).map;
    }

    private static void click(MapView map, int times, int button) {
        map.dispatchEvent(new MouseEvent(map, MouseEvent.MOUSE_CLICKED, 0, 0, 150, 300, times, false, button));
    }

    private static void turnWheel(MapView map, long when, double steps) {
        map.dispatchEvent(new MouseWheelEvent(map, MouseEvent.MOUSE_WHEEL, when, 0, 150, 300, 150, 300, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, (int) steps, steps));
    }

    /** The tiles come a little later, so draw the map again until this pixel has this color. */
    private static void waitUntil(MapView map, int x, int y, int expected) throws InterruptedException {
        long tooLate = System.currentTimeMillis() + 10_000;
        while (color(map, x, y) != expected && System.currentTimeMillis() < tooLate) {
            Thread.sleep(5);
        }
        assertEquals(expected, color(map, x, y));
    }

    private static int color(MapView map, int x, int y) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setClip(0, 0, WIDTH, HEIGHT);
        map.paint(graphics);
        graphics.dispose();
        return image.getRGB(x, y) & 0xFFFFFF;
    }

    private static byte[] tile() {
        BufferedImage tile = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 256; x++) {
            for (int y = 0; y < 256; y++) {
                tile.setRGB(x, y, x < 128 ? LEFT : RIGHT);
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try {
            ImageIO.write(tile, "png", png);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return png.toByteArray();
    }
}
