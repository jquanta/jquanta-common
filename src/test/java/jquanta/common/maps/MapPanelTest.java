package jquanta.common.maps;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.jxmapviewer.cache.LocalCache;
import org.jxmapviewer.viewer.Tile;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The map with everything on top of it. These tests never draw a map with tiles from the internet, so they need no
 * internet. The tiles are kept in a folder of the test.
 */
public class MapPanelTest {

    private static final MapboxToken NO_TOKEN = new MapboxToken("", "");
    private static final MapboxToken TEST_TOKEN = new MapboxToken("pk.test-token", "the file of the test");
    private static final MapboxToken SECRET_TOKEN = new MapboxToken("sk.test-token", "the file of the test");
    private static final GeoCorridor EAST = GeoCorridor.of(new GeoPlace(0, 10), new GeoPlace(0, 10.2));

    private static final LocalCache NO_TILES = new LocalCache() {
        @Override
        public InputStream get(URL address) throws IOException {
            throw new IOException("No internet");
        }

        @Override
        public void put(URL address, InputStream tile) {
        }
    };

    @TempDir
    Path folder;

    @Test
    public void testWithoutATokenItIsOpenStreetMap() {
        MapPanel panel = started(NO_TOKEN);
        assertEquals(texts(MapSource.OPENSTREETMAP), links(panel));
        assertFalse(logo(panel).isVisible());
        assertFalse(message(panel).isVisible());
    }

    @Test
    public void testWithATokenItIsMapbox() {
        MapPanel panel = started(TEST_TOKEN);
        assertEquals(texts(MapSource.MAPBOX_OUTDOORS), links(panel));
        assertTrue(logo(panel).isVisible());
        assertFalse(message(panel).isVisible());
    }

    @Test
    public void testASecretTokenIsNotUsed() {
        MapPanel panel = started(SECRET_TOKEN);
        assertEquals(texts(MapSource.OPENSTREETMAP), links(panel));
        assertTrue(message(panel).isVisible());
        assertTrue(messageText(panel).contains(SECRET_TOKEN.place()), messageText(panel));
        assertFalse(messageText(panel).contains(SECRET_TOKEN.value()), "a token is a secret");

        panel.hear(TileStore.Answer.TILE, null);
        assertTrue(message(panel).isVisible(), "a tile doesn't take away the message about the token");
    }

    @Test
    public void testARefusedTokenGivesOpenStreetMap() {
        MapPanel panel = started(TEST_TOKEN);
        panel.hear(TileStore.Answer.REFUSED, TEST_TOKEN);
        assertEquals(texts(MapSource.OPENSTREETMAP), links(panel));
        assertFalse(logo(panel).isVisible());
        assertTrue(message(panel).isVisible());
        String text = messageText(panel);
        assertTrue(text.contains(TEST_TOKEN.place()), text);
        assertFalse(text.contains(TEST_TOKEN.value()), "a token is a secret");

        // Tiles that were already on their way can be refused too. That changes nothing.
        panel.hear(TileStore.Answer.REFUSED, TEST_TOKEN);
        assertEquals(texts(MapSource.OPENSTREETMAP), links(panel));
        assertEquals(text, messageText(panel));
    }

    @Test
    public void testMessageWithoutInternet() {
        MapPanel panel = started(NO_TOKEN);
        panel.hear(TileStore.Answer.TILE, null);
        assertFalse(message(panel).isVisible());

        panel.hear(TileStore.Answer.NOTHING, null);
        assertTrue(message(panel).isVisible());
        assertFalse(messageText(panel).isBlank());
        panel.hear(TileStore.Answer.NOTHING, null);
        assertTrue(message(panel).isVisible());

        panel.hear(TileStore.Answer.TILE, null);
        assertFalse(message(panel).isVisible(), "the internet is back");
    }

    @Test
    public void testATileFromTheDiskTakesAwayTheMessage() throws Exception {
        for (MapboxToken token : List.of(NO_TOKEN, TEST_TOKEN)) {
            // The tile is already on the disk, and can be used for a while, so it doesn't come from the internet
            MapSource source = token.exists() ? MapSource.MAPBOX_OUTDOORS : MapSource.OPENSTREETMAP;
            URL address = URI.create(source.info().getTileUrl(0, 0, MapSource.FARTHEST)).toURL();
            Path file = folder.resolve(address.getHost() + address.getPath());
            Files.createDirectories(file.getParent());
            Files.write(file, picture());
            Files.setLastModifiedTime(file, FileTime.from(Instant.now().plusSeconds(3600)));

            MapPanel panel = started(token);
            panel.hear(TileStore.Answer.NOTHING, null);
            assertTrue(message(panel).isVisible());
            assertEquals(address.toString(), panel.map.getTileFactory().getInfo().getTileUrl(0, 0, MapSource.FARTHEST));

            Tile tile = panel.map.getTileFactory().getTile(0, 0, MapSource.FARTHEST);
            long tooLate = System.currentTimeMillis() + 10_000;
            while (!tile.isLoaded() && System.currentTimeMillis() < tooLate) {
                Thread.sleep(5);
            }
            assertTrue(tile.isLoaded());
            // The answer of the tile is on the Swing thread before the tile itself
            SwingUtilities.invokeAndWait(() -> { });
            assertFalse(message(panel).isVisible(), "with " + token);
        }
    }

    @Test
    public void testButtons() {
        MapPanel panel = withoutInternet();
        MapView map = panel.map;
        int zoom = map.getZoom();
        List<JButton> buttons = buttons(panel);
        assertEquals(3, buttons.size());

        buttons.get(0).doClick(0);
        assertEquals(zoom - 1, map.getZoom(), "closer");
        buttons.get(1).doClick(0);
        buttons.get(1).doClick(0);
        assertEquals(zoom + 1, map.getZoom(), "farther away");
        buttons.get(2).doClick(0);
        assertEquals(zoom, map.getZoom(), "everything again");
    }

    @Test
    public void testKeys() {
        MapPanel panel = withoutInternet();
        MapView map = panel.map;
        int zoom = map.getZoom();
        double x = map.getCenter().getX();
        double y = map.getCenter().getY();

        press(panel, KeyStroke.getKeyStroke('+'));
        assertEquals(zoom - 1, map.getZoom());
        press(panel, KeyStroke.getKeyStroke('='));
        assertEquals(zoom - 2, map.getZoom(), "the same key as +, without shift");
        press(panel, KeyStroke.getKeyStroke('-'));
        assertEquals(zoom - 1, map.getZoom());
        press(panel, KeyStroke.getKeyStroke('0'));
        assertEquals(zoom, map.getZoom());

        press(panel, KeyStroke.getKeyStroke("RIGHT"));
        assertEquals(x + 200, map.getCenter().getX(), 1e-6, "a quarter of the window");
        press(panel, KeyStroke.getKeyStroke("LEFT"));
        assertEquals(x, map.getCenter().getX(), 1e-6);
        press(panel, KeyStroke.getKeyStroke("DOWN"));
        assertEquals(y + 150, map.getCenter().getY(), 1e-6);
        press(panel, KeyStroke.getKeyStroke("UP"));
        assertEquals(y, map.getCenter().getY(), 1e-6);
    }

    /** A map that was started as in a real window, but that is never drawn, so it never asks for a tile. */
    private MapPanel started(MapboxToken token) {
        MapPanel panel = new MapPanel(List.of(), folder);
        panel.setSize(800, 600);
        panel.start(token);
        return panel;
    }

    private static MapPanel withoutInternet() {
        SimpleMap map = new SimpleMap("");
        map.addCorridor("east", EAST);
        return map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES);
    }

    private static void press(MapPanel panel, KeyStroke key) {
        Object name = panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(key);
        panel.getActionMap().get(name).actionPerformed(null);
    }

    // The parts lie on the panel in this order: the message, the legend, the buttons, the links, the logo, and the map

    private static JComponent message(MapPanel panel) {
        return (JComponent) panel.getComponent(0);
    }

    private static String messageText(MapPanel panel) {
        return ((JLabel) message(panel).getComponent(0)).getText();
    }

    private static List<JButton> buttons(MapPanel panel) {
        return Arrays.stream(((JComponent) panel.getComponent(2)).getComponents()).map(JButton.class::cast).toList();
    }

    private static List<String> links(MapPanel panel) {
        Component[] links = ((JComponent) panel.getComponent(3)).getComponents();
        return Arrays.stream(links).map(link -> ((JLabel) link).getText()).toList();
    }

    private static JComponent logo(MapPanel panel) {
        return (JComponent) panel.getComponent(4);
    }

    private static List<String> texts(MapSource source) {
        return source.links().stream().map(MapSource.Link::text).toList();
    }

    private static byte[] picture() throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", png);
        return png.toByteArray();
    }
}
