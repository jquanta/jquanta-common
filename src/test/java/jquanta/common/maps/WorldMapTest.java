package jquanta.common.maps;

import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.function.Executable;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;

import static org.junit.jupiter.api.Assertions.*;

public class WorldMapTest {

    private static final int FIRST = SimpleMap.COLORS[0].getRGB();
    private static final Length RADIUS = new Length(1000, Length.Unit.km);

    /** The same circle near the pole and at the equator: how many pixels does it get? */
    @Test
    public void testOnlyTheEqualAreaMapKeepsTheSize() {
        GeoPolygon north = GeoPolygon.circle(new GeoPlace(65, 15), RADIUS);
        GeoPolygon equator = GeoPolygon.circle(new GeoPlace(0, 15), RADIUS);
        assertEquals(1, landPixels(north, "Equal area") / landPixels(equator, "Equal area"), 0.03);
        assertTrue(landPixels(north, "Mercator") / landPixels(equator, "Mercator") > 5);
        double whole = 4 * Math.PI * Math.pow(GeoPlace.EARTH_RADIUS.si(), 2);
        // The map is 768 wide, and 2/π times as high
        assertEquals(equator.area().si() / whole, landPixels(equator, "Equal area") / (768 * 768 * 2 / Math.PI), 0.0003);
    }

    private static double landPixels(GeoPolygon land, String projection) {
        WorldMap map = new WorldMap("");
        long empty = darkPixels(map, projection);
        map.setLand(land);
        return darkPixels(map, projection) - empty;
    }

    /** The land, its coast, and the line around the world. */
    private static long darkPixels(WorldMap map, String projection) {
        int[] pixels = map.createImage(800, 800, projection).getRGB(0, 0, 800, 800, null, 0, 800);
        return Arrays.stream(pixels).filter(pixel -> (pixel & 0xFF) < 0xC8).count();
    }

    @Test
    public void testAPlaceIsWhereTheProjectionPutsIt() {
        GeoPlace sydney = new GeoPlace(-33.9, 151.2);
        WorldMap map = new WorldMap("");
        map.addPlace("Sydney", sydney);
        map.addProjection("From Sydney", new MapProjection.AzimuthalEquidistant(sydney));
        assertEquals(FIRST, map.createImage(800, 800, "From Sydney").getRGB(400, 400));
        MapProjection.Point point = new MapProjection.Mercator().toMap(sydney);
        assertEquals(FIRST, map.createImage(800, 800, "Mercator").getRGB(
                (int) (400 + point.x() / (2 * Math.PI) * 768), (int) (400 - point.y() / (2 * Math.PI) * 768)));
    }

    @Test
    public void testARouteAcrossTheEdgeComesInAtTheOtherSide() {
        WorldMap map = new WorldMap("");
        map.addCorridor("Over the Pacific Ocean", GeoCorridor.of(new GeoPlace(0, 150), new GeoPlace(0, -150)));
        BufferedImage image = map.createImage(832, 432, "Equirectangular");
        // 800 pixels wide, from x = 16. So 30 degrees is 67 pixels
        assertEquals(FIRST, image.getRGB(16 + 50, 216));
        assertEquals(FIRST, image.getRGB(816 - 50, 216));
        assertNotEquals(FIRST, image.getRGB(416, 216), "it goes the short way");
        assertNotEquals(FIRST, image.getRGB(8, 216), "nothing is outside the map");
    }

    @Test
    public void testCirclesAreAllEquallyLarge() {
        WorldMap map = new WorldMap("");
        map.addCircles("Circles", new Length(500, Length.Unit.km));
        BufferedImage image = map.createImage(800, 800, "Equal area");
        // One circle at 60 degrees north, and one at the equator. The first one is wide, the second one is high
        assertEquals(nextTo(image, 90, 60), nextTo(image, 90, 0));
        for (Length wrong : List.of(new Length(0, Length.Unit.km), new Length(1501, Length.Unit.km), new Length(Double.NaN, Length.Unit.km))) {
            assertThrows(IllegalArgumentException.class, () -> map.addCircles("Wrong", wrong));
        }
    }

    private static int nextTo(BufferedImage image, double longitude, double latitude) {
        MapProjection.Point point = new MapProjection.EqualArea().toMap(new GeoPlace(latitude, longitude));
        double pixels = 768 / new MapProjection.EqualArea().width();
        // Next to the lines of latitude and longitude
        return image.getRGB((int) (400 + point.x() * pixels) + 4, (int) (400 - point.y() * pixels) + 4);
    }

    @Test
    public void testAButtonForEveryProjection() {
        WorldMap map = new WorldMap("");
        map.addProjection("From the North Pole", new MapProjection.AzimuthalEquidistant(new GeoPlace(90, 0)));
        assertThrows(IllegalArgumentException.class, () -> map.addProjection("Mercator", new MapProjection.EqualArea()));
        WorldPanel panel = map.panel();
        List<JToggleButton> buttons = Arrays.stream(panel.buttons.getComponents()).map(JToggleButton.class::cast).toList();
        assertEquals(List.of("Mercator", "Equal area", "Equirectangular", "From the North Pole"),
                buttons.stream().map(JToggleButton::getText).toList());
        assertTrue(buttons.getFirst().isSelected());

        panel.map.setSize(800, 600);
        assertEquals(1, ratio(panel), 1e-9);
        buttons.get(2).doClick(0);
        assertEquals(2, ratio(panel), 1e-9);
        assertFalse(buttons.getFirst().isSelected());
    }

    @Test
    public void testStartWithAnotherProjection() {
        WorldMap map = new WorldMap("");
        map.startWith("Equirectangular");
        WorldPanel panel = map.panel();
        panel.map.setSize(800, 600);
        assertEquals(2, ratio(panel), 1e-9);
        assertTrue(((JToggleButton) panel.buttons.getComponent(2)).isSelected());
        String message = assertThrows(IllegalArgumentException.class, () -> map.startWith("Peters")).getMessage();
        assertEquals("There is no button with the name \"Peters\". There are: Mercator, Equal area, Equirectangular", message);
    }

    /** The box of Iceland fills the window, on every map, also when it is not in the middle of the Earth. */
    @Test
    public void testTheViewIsAsLargeAsPossible() {
        GeoBounds iceland = new GeoBounds(63, -25, 67, -13);
        WorldMap map = new WorldMap("");
        map.addProjection("Round", new MapProjection.AzimuthalEqualArea(new GeoPlace(65, -19)));
        map.addArea("Ice", GeoPolygon.of(new GeoPlace(63, -25), new GeoPlace(67, -25), new GeoPlace(67, -13), new GeoPlace(63, -13)), Color.BLUE);
        map.setView(iceland);
        for (String projection : List.of("Mercator", "Equal area", "Equirectangular", "Round")) {
            BufferedImage image = map.createImage(600, 600, projection);
            int left = 600;
            int right = 0;
            int top = 600;
            int bottom = 0;
            for (int x = 0; x < 600; x++) {
                for (int y = 0; y < 600; y++) {
                    if (new Color(image.getRGB(x, y)).getRed() < 100) {
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                        top = Math.min(top, y);
                        bottom = Math.max(bottom, y);
                    }
                }
            }
            assertEquals(16, Math.min(left, top), 2, projection);
            assertEquals(584, Math.max(right, bottom), 2, projection);
            assertEquals(300, (left + right) / 2.0, 2, projection);
            assertEquals(300, (top + bottom) / 2.0, 2, projection);
        }
    }

    @Test
    public void testManyAreasWithOneLineInTheLegend() {
        WorldMap map = new WorldMap("");
        for (int i = 0; i < 5; i++) {
            map.addArea(i < 3 ? "Yes" : "No", GeoPolygon.circle(new GeoPlace(0, 30 * i), RADIUS), i < 3 ? Color.GREEN : Color.ORANGE);
        }
        List<MapView.Layer> layers = map.panel().map.layers;
        assertEquals(5, layers.size());
        assertEquals(List.of("No", "Yes"), Arrays.stream(MapPanel.legend(layers).getComponents())
                .map(part -> ((JLabel) part).getText()).toList());
        BufferedImage image = map.createImage(832, 432, "Equirectangular");
        Color yes = new Color(image.getRGB(416 + 6, 216 + 6));
        assertTrue(yes.getGreen() > yes.getRed() + 100, yes.toString());
    }

    /** Also in a small window, every button and every line of the legend is there, and the map gets the rest. */
    @Test
    public void testEverythingFitsInASmallWindow() {
        WorldMap map = new WorldMap("");
        map.addProjection("From Amsterdam", new MapProjection.AzimuthalEquidistant(new GeoPlace(52.31, 4.76)));
        for (String name : List.of("The shortest way", "With one compass course", "Equally large on the real Earth", "Amsterdam")) {
            map.addPlace(name, new GeoPlace(0, 0));
        }
        map.addSource("Made with Natural Earth", "https://www.naturalearthdata.com");
        map.addSource("Also with the data of somebody with a long name", "https://jquanta.dev");
        WorldPanel panel = map.panel();
        for (int width : new int[] {1000, 440, 300, 1000}) {
            panel.setSize(width, 500);
            layOut(panel);
            for (Component row : panel.getComponents()) {
                assertTrue(panel.getBounds().contains(row.getBounds()), width + ": " + row.getBounds());
                for (Component part : ((Container) row).getComponents()) {
                    assertTrue(part.getX() >= 0 && part.getX() + part.getWidth() <= row.getWidth()
                            && part.getY() >= 0 && part.getY() + part.getHeight() <= row.getHeight(), width + ": " + part);
                    assertTrue(part.getWidth() >= part.getPreferredSize().width, width + ": " + part);
                }
            }
            assertTrue(panel.map.getHeight() > 200, width + ": the map is " + panel.map.getHeight() + " high");
            assertEquals(panel.buttons.getHeight(), panel.map.getY());
            assertEquals(panel.map.getY() + panel.map.getHeight(), panel.legend.getY());
        }
        int oneLine = panel.buttons.getHeight();
        panel.setSize(300, 500);
        layOut(panel);
        assertTrue(panel.buttons.getHeight() > oneLine, "the buttons need more lines");
    }

    private static void layOut(Container container) {
        container.doLayout();
        for (Component part : container.getComponents()) {
            if (part instanceof Container inside) {
                layOut(inside);
            }
        }
    }

    private static double ratio(WorldPanel panel) {
        return panel.map.toScreen().getScaleX() / panel.map.toScreen().getScaleY();
    }

    @Test
    public void testASourceNeedsAnAddress() {
        WorldMap map = new WorldMap("");
        map.addSource("Made with Natural Earth", "https://www.naturalearthdata.com");
        assertThrows(IllegalArgumentException.class, () -> map.addSource("Natural Earth", "naturalearthdata.com"));
        assertThrows(IllegalArgumentException.class, () -> map.addSource(" ", "https://www.naturalearthdata.com"));
    }

    /** The window is never shown. But once it is made, the map can't change anymore. */
    @Test
    @DisabledIf("java.awt.GraphicsEnvironment#isHeadless")
    public void testWindow() throws Exception {
        WorldMap map = new WorldMap("My world");
        map.addInfo("Distance", "7720 km");
        AtomicReference<JFrame> window = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> window.set(map.window()));
        try {
            assertEquals("My world", window.get().getTitle());
            List<Component> parts = List.of(window.get().getContentPane().getComponents());
            assertEquals(2, parts.size(), "the map, and the panel with the information");
            assertInstanceOf(WorldPanel.class, parts.getFirst());
        } finally {
            SwingUtilities.invokeAndWait(window.get()::dispose);
        }
        GeoPlace place = new GeoPlace(0, 0);
        for (Executable change : List.<Executable>of(() -> map.addPlace("", place), () -> map.addInfo("", ""),
                () -> map.addArea("", GeoPolygon.circle(place, RADIUS)), () -> map.setLand(GeoPolygon.circle(place, RADIUS)),
                () -> map.addArea("", GeoPolygon.circle(place, RADIUS), Color.RED), () -> map.startWith("Mercator"),
                () -> map.setView(new GeoBounds(0, 0, 1, 1)),
                () -> map.addSource("a", "https://a"), () -> map.addProjection("", new MapProjection.Mercator()),
                () -> map.addCorridor("", GeoCorridor.of(place, new GeoPlace(1, 1))))) {
            assertThrows(IllegalStateException.class, change);
        }
    }
}
