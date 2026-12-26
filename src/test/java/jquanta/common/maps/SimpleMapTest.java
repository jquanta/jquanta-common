package jquanta.common.maps;

import jquanta.common.charts.Slider;
import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.jxmapviewer.cache.LocalCache;
import org.jxmapviewer.viewer.GeoPosition;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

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
    public void testAPlaceIsADotOnTopWithItsName() {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        map.addBuffer("zone", EAST, new Length(2, Length.Unit.km));
        map.addPlace("Middle", new GeoPlace(0, 10.1));
        BufferedImage image = image(map);
        assertEquals(SimpleMap.COLORS[2].getRGB(), image.getRGB(400, 300), "the place is on top of the route");
        assertEquals(FIRST, image.getRGB(300, 300), "the route is still there");
        boolean name = false;
        for (int x = 410; x < 470; x++) {
            for (int y = 290; y < 310; y++) {
                name |= image.getRGB(x, y) == Color.BLACK.getRGB();
            }
        }
        assertTrue(name, "the name is next to the dot");
    }

    @Test
    public void testOnlyAPlace() {
        SimpleMap map = new SimpleMap("");
        map.addPlace("Utrecht", new GeoPlace(52.09, 5.12));
        assertEquals(FIRST, image(map).getRGB(400, 300));
    }

    @Test
    public void testTheLegendShowsWhatEachIs() {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        map.addBuffer("zone", EAST, new Length(2, Length.Unit.km));
        map.addPlace("Middle", new GeoPlace(0, 10.1));
        JComponent legend = (JComponent) map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES).getComponent(1);
        List<String> names = Arrays.stream(legend.getComponents()).map(part -> ((JLabel) part).getText()).toList();
        assertEquals(List.of("Middle", "east", "zone"), names, "what lies on top is at the top");

        int white = Color.WHITE.getRGB();
        BufferedImage zone = swatch(legend, 2);
        assertNotEquals(white, zone.getRGB(0, 0), "a zone is a full block");
        BufferedImage line = swatch(legend, 1);
        assertEquals(FIRST, line.getRGB(11, 7));
        assertEquals(white, line.getRGB(11, 0), "a line is thin");
        BufferedImage place = swatch(legend, 0);
        assertEquals(SimpleMap.COLORS[2].getRGB(), place.getRGB(11, 7));
        assertEquals(white, place.getRGB(5, 1), "a place is round");
    }

    /** Moves the slider in the window, and looks at the map and the panel next to it. */
    @Test
    @DisabledIf("java.awt.GraphicsEnvironment#isHeadless")
    public void testASliderChangesTheGridAndTheInformation(@TempDir Path folder) throws Exception {
        SimpleMap map = new SimpleMap("");
        Slider sea = map.addSlider("Sea", 0, 10, 0, "m");
        ColorScale scale = ColorScale.of(0, 10, "m");
        map.addGrid("Water", () -> GeoGrid.of(new GeoBounds(0, 0, 1, 1), new double[][] {{sea.value()}}), scale);
        map.addInfo("Sea", () -> "It is now " + Math.round(sea.value()) + " m high. ".repeat((int) sea.value() + 1));
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = map.window(new MapboxToken("", ""), folder);
            Container content = window.getContentPane();
            MapPanel panel = (MapPanel) content.getComponent(0);
            Container information = (Container) ((JScrollPane) content.getComponent(1)).getViewport().getView();
            JTextArea text = (JTextArea) information.getComponent(2);
            assertEquals("It is now 0 m high. ", text.getText());
            int height = text.getPreferredSize().height;
            int before = middle(panel);
            JSlider slider = (JSlider) ((Container) ((Container) content.getComponent(2)).getComponent(0)).getComponent(0);
            slider.setValue(slider.getMaximum());
            assertTrue(text.getText().startsWith("It is now 10 m high."));
            assertTrue(text.getPreferredSize().height > 3 * height, "a longer text gets more lines");
            assertFalse(close(before, middle(panel)));
            window.dispose();
        });
    }

    private static int middle(MapPanel panel) {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.createGraphics());
        return image.getRGB(panel.getWidth() / 2 + 30, panel.getHeight() / 2 + 30);
    }

    @Test
    public void testAGridCanNotMove() {
        List<GeoGrid> grids = new ArrayList<>(List.of(GeoGrid.of(new GeoBounds(0, 0, 1, 1), new double[1][1]),
                GeoGrid.of(new GeoBounds(0, 0, 1, 1), new double[1][1]), GeoGrid.of(new GeoBounds(0, 0, 1, 2), new double[1][1])));
        GridPainter painter = new GridPainter(grids::removeFirst, ColorScale.of(0, 1, ""));
        painter.refresh();
        assertThrows(IllegalArgumentException.class, painter::refresh);
    }

    @Test
    public void testNoMoreThanTwoSliders() {
        SimpleMap map = new SimpleMap("");
        map.addSlider("one", 0, 1, 0, "");
        map.addSlider("two", 0, 1, 0, "");
        assertThrows(IllegalStateException.class, () -> map.addSlider("three", 0, 1, 0, ""));
    }

    /** The window is never shown. But once it is made, the map can't change anymore. */
    @Test
    @DisabledIf("java.awt.GraphicsEnvironment#isHeadless")
    public void testNothingChangesAfterTheWindowIsMade(@TempDir Path folder) throws Exception {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        SwingUtilities.invokeAndWait(window(map, folder)::dispose);
        for (Executable change : List.<Executable>of(
                () -> map.addCorridor("again", EAST), () -> map.addBuffer("zone", EAST, new Length(1, Length.Unit.km)),
                () -> map.addPlace("place", new GeoPlace(0, 10)), () -> map.addInfo("Length", "22.2 km"),
                () -> map.addArea("area", GeoPolygon.circle(new GeoPlace(0, 10), new Length(1, Length.Unit.km))),
                () -> map.addGrid("grid", GeoGrid.of(new GeoBounds(0, 0, 1, 1), new double[1][1]), ColorScale.of(0, 1, "")),
                () -> map.addInfo("Length", () -> "22.2 km"), () -> map.addSlider("Sea", 0, 1, 0, "m"),
                () -> map.addSource("© CBS", "https://www.cbs.nl"))) {
            IllegalStateException refusal = assertThrows(IllegalStateException.class, change);
            assertEquals("This map is shown already, so it can't change anymore. Add everything before show().",
                    refusal.getMessage());
        }
    }

    @Test
    public void testPlacesOnBothSidesOfTheDateLineFit() {
        for (GeoCorridor flight : List.of(greatCircle(VANCOUVER, TOKYO), greatCircle(TOKYO, VANCOUVER))) {
            SimpleMap map = new SimpleMap("");
            map.addBuffer("zone", flight, new Length(100, Length.Unit.km));
            map.addCorridor("flight", flight);
            map.addPlace("Vancouver", VANCOUVER);
            map.addPlace("Tokyo", TOKYO);
            MapView view = map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES).map;
            // A quarter of the world: in 800 pixels, that is one step closer than the whole world
            assertEquals(MapSource.FARTHEST - 1, view.getZoom(), "not the whole world");
            assertTrue(isVisible(view, VANCOUVER), "Vancouver");
            assertTrue(isVisible(view, TOKYO), "Tokyo");
            // The middle is above the Pacific Ocean, not above the Atlantic Ocean
            assertTrue(Math.abs(view.place().longitude()) > 150, "the middle is at " + view.place());

            BufferedImage image = image(map);
            assertTrue(contains(image, SimpleMap.COLORS[2]), "the dot of Vancouver");
            assertTrue(contains(image, SimpleMap.COLORS[3]), "the dot of Tokyo");
        }
    }

    @Test
    public void testOnlyPlacesOnBothSidesOfTheDateLineFit() {
        SimpleMap map = new SimpleMap("");
        map.addPlace("Vancouver", VANCOUVER);
        map.addPlace("Tokyo", TOKYO);
        MapView view = map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES).map;
        assertTrue(isVisible(view, VANCOUVER) && isVisible(view, TOKYO));
        assertTrue(Math.abs(view.place().longitude()) > 150, "the short way, over the Pacific: " + view.place());
    }

    @Test
    public void testAMapAwayFromTheDateLineFitsAsBefore() {
        // A route, a zone and two places, all in the Netherlands
        GeoCorridor dike = GeoCorridor.fromResource("/routes/afsluitdijk.csv");
        SimpleMap map = new SimpleMap("");
        map.addBuffer("zone", dike, new Length(2, Length.Unit.km));
        map.addCorridor("dike", dike);
        map.addPlace("Utrecht", new GeoPlace(52.09, 5.12));
        map.addPlace("Den Helder", new GeoPlace(52.96, 4.76));
        MapView view = map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES).map;
        // The union of everything, as fit() always did
        Rectangle2D all = Shapes.zone(dike, 2000).getBounds2D();
        all.add(new Point2D.Double(Mercator.x(5.12), Mercator.y(52.09)));
        all.add(new Point2D.Double(Mercator.x(4.76), Mercator.y(52.96)));
        assertTrue(all.getMaxY() == Mercator.y(52.09), "Utrecht is the south end");
        double west = all.getMinX();
        double east = all.getMaxX();
        double north = all.getMinY();
        double south = all.getMaxY();
        double world = MapSource.LARGEST_WORLD >> view.getZoom();
        assertEquals((west + east) / 2 * world, view.getCenter().getX(), 1e-6);
        assertEquals((north + south) / 2 * world, view.getCenter().getY(), 1e-6);
        assertTrue((east - west) * world <= 800 - 120 && (south - north) * world <= 600 - 120);
        assertTrue((east - west) * world > (800 - 120) / 2.0 || (south - north) * world > (600 - 120) / 2.0,
                "one step closer, it would not fit");
    }

    private static final GeoPlace VANCOUVER = new GeoPlace(49.19472, -123.18250);
    private static final GeoPlace TOKYO = new GeoPlace(35.55333, 139.78111);

    /// The shortest way over the Earth, in 50 steps.
    private static GeoCorridor greatCircle(GeoPlace from, GeoPlace to) {
        double[] a = vector(from);
        double[] b = vector(to);
        double angle = Math.acos(a[0] * b[0] + a[1] * b[1] + a[2] * b[2]);
        List<GeoPlace> places = new ArrayList<>();
        for (int i = 0; i <= 50; i++) {
            double f = i / 50.0;
            double wa = Math.sin((1 - f) * angle) / Math.sin(angle);
            double wb = Math.sin(f * angle) / Math.sin(angle);
            double x = wa * a[0] + wb * b[0];
            double y = wa * a[1] + wb * b[1];
            double z = wa * a[2] + wb * b[2];
            places.add(new GeoPlace(Math.toDegrees(Math.atan2(z, Math.hypot(x, y))), Math.toDegrees(Math.atan2(y, x))));
        }
        return new GeoCorridor(places);
    }

    private static double[] vector(GeoPlace place) {
        double latitude = Math.toRadians(place.latitude());
        double longitude = Math.toRadians(place.longitude());
        return new double[] {Math.cos(latitude) * Math.cos(longitude), Math.cos(latitude) * Math.sin(longitude), Math.sin(latitude)};
    }

    /// In the window, in one of the copies of the world next to each other.
    private static boolean isVisible(MapView view, GeoPlace place) {
        Point2D pixel = view.getTileFactory().geoToPixel(
                new GeoPosition(place.latitude(), place.longitude()), view.getZoom());
        Rectangle window = view.getViewportBounds();
        double world = MapSource.LARGEST_WORLD >> view.getZoom();
        for (int copy = -1; copy <= 1; copy++) {
            if (window.contains(pixel.getX() + copy * world, pixel.getY())) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(BufferedImage image, Color color) {
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                if (image.getRGB(x, y) == color.getRGB()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static BufferedImage swatch(JComponent legend, int number) {
        Icon icon = ((JLabel) legend.getComponent(number)).getIcon();
        BufferedImage image = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        icon.paintIcon(legend, graphics, 0, 0);
        graphics.dispose();
        return image;
    }

    @Test
    public void testAnAreaIsFilledAndHasALineAroundIt() {
        SimpleMap map = new SimpleMap("");
        map.addArea("town", GeoPolygon.of(new GeoPlace(-1, 10), new GeoPlace(-1, 12), new GeoPlace(1, 12), new GeoPlace(1, 10))
                .without(GeoPolygon.circle(new GeoPlace(0, 11), new Length(30, Length.Unit.km))));
        BufferedImage image = image(map);
        int empty = image.getRGB(5, 300);
        assertEquals(empty, image.getRGB(400, 300), "the hole is empty");
        // The town is 2 degrees wide. At zoom level 10 of 17, one degree is 364 pixels; one step farther away it is 182
        int filled = image.getRGB(400 + 120, 300);
        assertNotEquals(empty, filled);
        assertNotEquals(FIRST, filled, "you can see the map through it");
        assertEquals(filled, image.getRGB(400, 300 + 120));
        assertTrue(contains(image, SimpleMap.COLORS[0]), "the line around it");
    }

    @Test
    public void testAnAreaWithYourOwnColor() {
        SimpleMap map = new SimpleMap("");
        map.addArea("town", GeoPolygon.circle(new GeoPlace(0, 11), new Length(30, Length.Unit.km)), Color.GREEN);
        map.addPlace("place", new GeoPlace(0, 11));
        BufferedImage image = image(map);
        assertTrue(contains(image, Color.GREEN));
        assertEquals(SimpleMap.COLORS[1].getRGB(), image.getRGB(400, 300), "the place is on top");
    }

    /** For every pixel, the color of the grid has to be the color of the number at that place. */
    @Test
    public void testEveryPixelOfAGridHasTheRightColor() {
        double[][] values = new double[20][30];
        Random random = new Random(1);
        for (double[] row : values) {
            Arrays.setAll(row, _ -> random.nextInt(5) == 0 ? Double.NaN : random.nextDouble());
        }
        ColorScale scale = ColorScale.of(0, 1, "");
        for (GeoGrid grid : List.of(
                GeoGrid.ofDutchGrid(new DutchGrid(100_000, 400_000), new Length(5, Length.Unit.km), values),
                GeoGrid.of(new GeoBounds(-40, 150, 30, -120), values))) {
            SimpleMap map = new SimpleMap("");
            map.addGrid("numbers", grid, scale);
            BufferedImage image = image(map);
            MapView view = map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES).map;
            Rectangle window = view.getViewportBounds();
            double world = MapSource.LARGEST_WORLD >> view.getZoom();
            int empty = new Color(0xEEECE8).getRGB();
            int wrong = 0;
            int checked = 0;
            // Not under the legend and the buttons
            for (int x = 230; x < 740; x += 3) {
                for (int y = 5; y < 560; y += 3) {
                    double longitude = Math.IEEEremainder(Mercator.longitude((window.x + x + 0.5) / world), 360);
                    double value = grid.valueAt(new GeoPlace(Mercator.latitude((window.y + y + 0.5) / world), longitude));
                    int expected = Double.isNaN(value) ? empty : over(scale.color(value), empty);
                    wrong += close(expected, image.getRGB(x, y)) ? 0 : 1;
                    checked++;
                }
            }
            // Only right on the line between two cells it may be the other one
            assertTrue(wrong < checked / 100, wrong + " of " + checked + " pixels are wrong");
        }
    }

    private static int over(Color color, int background) {
        Color behind = new Color(background);
        double part = GridPainter.ALPHA / 255.0;
        return new Color((int) (part * color.getRed() + (1 - part) * behind.getRed()),
                (int) (part * color.getGreen() + (1 - part) * behind.getGreen()),
                (int) (part * color.getBlue() + (1 - part) * behind.getBlue())).getRGB();
    }

    private static boolean close(int one, int other) {
        Color a = new Color(one);
        Color b = new Color(other);
        return Math.abs(a.getRed() - b.getRed()) <= 3 && Math.abs(a.getGreen() - b.getGreen()) <= 3
                && Math.abs(a.getBlue() - b.getBlue()) <= 3;
    }

    /** Many small cells in one pixel: half of them has a number, so the color is half as strong. */
    @Test
    public void testSmallCellsAreMixed() {
        double[][] values = new double[2400][2400];
        for (int row = 0; row < 2400; row++) {
            for (int column = 0; column < 2400; column++) {
                values[row][column] = (row + column) % 2 == 0 ? 1 : Double.NaN;
            }
        }
        SimpleMap map = new SimpleMap("");
        map.addGrid("chessboard", GeoGrid.of(new GeoBounds(-1, 10, 1, 12), values), ColorScale.of(0, 1, ""));
        BufferedImage image = image(map);
        double darkness = 0;
        for (int x = 350; x < 450; x++) {
            for (int y = 250; y < 350; y++) {
                darkness += (0xEC - new Color(image.getRGB(x, y)).getGreen()) / 10_000.0;
            }
        }
        // The full color would be 0xEC - 0x01 darker, times how see-through it is
        assertEquals((0xEC - 0x01) * GridPainter.ALPHA / 255.0 / 2, darkness, 8);
    }

    @Test
    public void testTheLegendOfAGrid() {
        SimpleMap map = new SimpleMap("");
        map.addGrid("Depth", GeoGrid.of(new GeoBounds(-1, 10, 1, 12), new double[][] {{1, 2}}), ColorScale.water(0, 2, "m"));
        map.addArea("town", GeoPolygon.circle(new GeoPlace(0, 11), new Length(30, Length.Unit.km)));
        JComponent legend = (JComponent) map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES).getComponent(1);
        assertEquals("town", ((JLabel) legend.getComponent(0)).getText());
        assertEquals("Depth", ((JLabel) legend.getComponent(1)).getText());
        BufferedImage bar = swatch(legend, 2);
        assertTrue(new Color(bar.getRGB(5, 5)).getRed() > new Color(bar.getRGB(180, 5)).getRed() + 80, "from light to dark");
    }

    @Test
    public void testTheMakersOfTheDataAreThanked() {
        SimpleMap map = new SimpleMap("");
        map.addSource("© CBS", "https://www.cbs.nl/a%20page");
        assertThrows(IllegalArgumentException.class, () -> map.addSource("© CBS", "www.cbs.nl"));
        MapPanel panel = map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES);
        List<String> texts = parts(panel, JLabel.class).stream().filter(Component::isVisible).map(JLabel::getText).toList();
        assertTrue(texts.containsAll(List.of("© CBS", "© OpenStreetMap contributors")), texts.toString());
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
        assertThrows(IllegalArgumentException.class,
                () -> map.addBuffer("zone", EAST, new Length(Double.POSITIVE_INFINITY, Length.Unit.m)));
    }

    @Test
    public void testZoneAroundARouteThatStandsStill() {
        // Twice the same place: that part of the zone is only the circle around it
        GeoCorridor waits = GeoCorridor.of(new GeoPlace(0, 10), new GeoPlace(0, 10), new GeoPlace(0, 10.2));
        SimpleMap map = new SimpleMap("");
        map.addBuffer("zone", waits, new Length(2, Length.Unit.km));
        SimpleMap same = new SimpleMap("");
        same.addBuffer("zone", EAST, new Length(2, Length.Unit.km));
        assertTrue(sameImage(image(same), image(map)));
    }

    /** The window is never shown, so it never asks for a tile. */
    @Test
    @DisabledIf("java.awt.GraphicsEnvironment#isHeadless")
    public void testWindowWithTheInformation(@TempDir Path folder) throws Exception {
        SimpleMap map = new SimpleMap("My map");
        map.addCorridor("east", EAST);
        map.addInfo("Length", "22.2 km");
        map.addInfo("Question", "How long?");
        JFrame window = window(map, folder);
        try {
            assertEquals("My map", window.getTitle());
            assertFalse(window.isVisible());
            assertEquals(List.of("Length", "22.2 km", "Question", "How long?"), texts(window.getContentPane()));
            assertEquals(1, parts(window.getContentPane(), MapPanel.class).size());
        } finally {
            SwingUtilities.invokeAndWait(window::dispose);
        }
    }

    @Test
    @DisabledIf("java.awt.GraphicsEnvironment#isHeadless")
    public void testWindowWithoutInformation(@TempDir Path folder) throws Exception {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        JFrame window = window(map, folder);
        try {
            assertEquals(List.of(), texts(window.getContentPane()), "no panel on the right side");
            assertEquals(1, parts(window.getContentPane(), MapPanel.class).size());
        } finally {
            SwingUtilities.invokeAndWait(window::dispose);
        }
    }

    private static JFrame window(SimpleMap map, Path folder) throws Exception {
        AtomicReference<JFrame> window = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> window.set(map.window(new MapboxToken("", ""), folder)));
        return window.get();
    }

    private static List<String> texts(Container container) {
        return parts(container, JTextArea.class).stream().map(JTextArea::getText).toList();
    }

    private static <T> List<T> parts(Container container, Class<T> kind) {
        List<T> parts = new ArrayList<>();
        for (Component part : container.getComponents()) {
            if (kind.isInstance(part)) {
                parts.add(kind.cast(part));
            }
            if (part instanceof Container inner) {
                parts.addAll(parts(inner, kind));
            }
        }
        return parts;
    }

    private static boolean sameImage(BufferedImage one, BufferedImage other) {
        return Arrays.equals(one.getRGB(0, 0, one.getWidth(), one.getHeight(), null, 0, one.getWidth()),
                other.getRGB(0, 0, other.getWidth(), other.getHeight(), null, 0, other.getWidth()));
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
