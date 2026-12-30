package jquanta.common.maps;

import jquanta.common.charts.Slider;
import jquanta.common.examples.MapAnimationExample;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.quantity.Speed;
import org.junit.jupiter.api.Test;
import org.jxmapviewer.cache.LocalCache;

import java.awt.geom.PathIterator;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import javax.swing.JPanel;
import javax.swing.JSlider;

import static org.junit.jupiter.api.Assertions.*;

public class MapAnimationTest {

    private static final int FIRST = SimpleMap.COLORS[0].getRGB();

    /** The tests need no internet: there are no tiles, so there is only what the animation draws. */
    private static final LocalCache NO_TILES = new LocalCache() {
        @Override
        public InputStream get(URL address) throws IOException {
            throw new IOException("No internet");
        }

        @Override
        public void put(URL address, InputStream tile) {
        }
    };

    private static Duration s(double seconds) {
        return Duration.ofSi(seconds);
    }

    private static void assertPlace(double latitude, double longitude, GeoPlace place) {
        assertEquals(latitude, place.latitude(), 1e-9, "latitude of " + place);
        assertEquals(longitude, place.longitude(), 1e-9, "longitude of " + place);
    }

    @Test
    public void testBetweenGoesTheShortWay() {
        GeoPlace east = new GeoPlace(0, 170);
        GeoPlace west = new GeoPlace(10, -170);
        assertPlace(2.5, 175, MapAnimation.between(east, west, 0.25));
        assertPlace(7.5, -175, MapAnimation.between(east, west, 0.75));
        assertPlace(5, 15, MapAnimation.between(new GeoPlace(0, 10), new GeoPlace(10, 20), 0.5));
    }

    @Test
    public void testAPointGoesStraightFromMomentToMoment() {
        MapAnimation map = new MapAnimation("ship");
        map.addPoint("Ship", s(10), new GeoPlace(52, 3));
        map.addPoint("Ship", s(20), new GeoPlace(53, 4));
        map.addPoint("Ship", s(20), new GeoPlace(54, 4));
        map.addPoint("Ship", s(30), new GeoPlace(54, 4));
        MapAnimation.Model model = map.model();
        assertEquals(30, model.end());
        assertPlace(52, 3, model.placeAt("Ship", 0));
        assertPlace(52.5, 3.5, model.placeAt("Ship", 15));
        assertPlace(54, 4, model.placeAt("Ship", 20));
        assertPlace(54, 4, model.placeAt("Ship", 99));
    }

    @Test
    public void testThePathCrossesTheEdgeOfTheMap() {
        MapAnimation map = new MapAnimation("date line");
        map.addPoint("Plane", s(0), new GeoPlace(0, 170));
        map.addPoint("Plane", s(10), new GeoPlace(0, -170));
        Path2D path = map.model().path("Plane", 10);
        assertEquals(Mercator.x(170), path.getBounds2D().getMinX(), 1e-12);
        assertEquals(Mercator.x(190), path.getCurrentPoint().getX(), 1e-12, "not back across the whole map");
    }

    @Test
    public void testAMoverFollowsItsFormulaAndItsSlider() {
        MapAnimation map = new MapAnimation("drift");
        Slider wind = map.addSlider("Wind", 0, 2, 1, "°/h");
        map.addMover("Boat", time -> new GeoPlace(0, wind.value() * time.si / 3600));
        map.setDuration(new Duration(10, Duration.Unit.h));
        MapAnimation.Model model = map.model();
        assertPlace(0, 5, model.placeAt("Boat", 5 * 3600));
        // The slider is in another package, so the test moves it like a user does
        JPanel control = wind.createControl();
        for (java.awt.Component part : control.getComponents()) {
            if (part instanceof JSlider slider) {
                slider.setValue(slider.getMaximum());
            }
        }
        assertEquals(2, wind.value());
        assertPlace(0, 10, model.placeAt("Boat", 5 * 3600));

        MapAnimation nowhere = new MapAnimation("nowhere");
        nowhere.addMover("Lost", time -> null);
        nowhere.setDuration(s(10));
        assertEquals("The mover Lost has no place after 5.00000 s.",
                assertThrows(IllegalArgumentException.class, () -> nowhere.model().placeAt("Lost", 5)).getMessage());
    }

    @Test
    public void testARingIsEverywhereAtTheSameDistance() {
        GeoPlace center = new GeoPlace(40, 20);
        double meters = 1_500_000;
        PathIterator corners = Shapes.ring(center, meters).getPathIterator(null);
        double[] point = new double[6];
        int count = 0;
        while (!corners.isDone()) {
            corners.currentSegment(point);
            double longitude = point[0] * 360 - 180;
            double latitude = Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * point[1]))));
            assertEquals(meters, center.distanceTo(new GeoPlace(latitude, Math.IEEEremainder(longitude, 360))).si, 1);
            count++;
            corners.next();
        }
        assertTrue(count >= 72);
        assertFalse(Shapes.aroundPole(center, meters));
        assertTrue(Shapes.aroundPole(new GeoPlace(80, 0), 2_000_000), "18 degrees from a place 10 degrees from the pole");
        assertTrue(Shapes.aroundPole(new GeoPlace(-80, 0), 2_000_000));
    }

    @Test
    public void testShowsTheDotAtItsPlace() {
        MapAnimation map = new MapAnimation("dot");
        map.addPoint("Ship", s(0), new GeoPlace(0, 10));
        map.addPoint("Ship", s(100), new GeoPlace(0, 10.2));
        int empty = map.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES, 0).getRGB(400, 300);
        assertNotEquals(FIRST, empty, "at the start, the ship is at the left end");
        assertEquals(FIRST, map.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES, 50).getRGB(400, 300),
                "half way, it is in the middle");
    }

    @Test
    public void testARingGrowsFromItsStart() {
        MapAnimation map = new MapAnimation("earthquake");
        map.addRing("Wave", new GeoPlace(0, 10), s(10), Speed.ofSi(100));
        map.setDuration(s(110));
        BufferedImage before = map.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES, 10);
        BufferedImage after = map.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES, 60);
        assertNotEquals(before.getRGB(400, 300), after.getRGB(400, 300), "the ring is filled");
        BufferedImage end = map.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES, 110);
        assertEquals(2, edge(end) / (double) edge(after), 0.05, "10 km at the end, and 5 km half way");

        MapAnimation world = new MapAnimation("world");
        world.addRing("Fast", new GeoPlace(30, 10), s(0), Speed.ofSi(1e7));
        world.setDuration(s(100));
        // Half the Earth around is as far as it goes, and then it goes around the other pole
        assertNotNull(world.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES, 100));
    }

    /** How many pixels the edge of the ring is above the middle of the picture. */
    private static int edge(BufferedImage image) {
        for (int up = 1; up < 300; up++) {
            if (image.getRGB(400, 300 - up) == FIRST) {
                return up;
            }
        }
        return fail("no ring");
    }

    @Test
    public void testThePlayerFollowsTheClock() {
        MapAnimation map = new MapAnimation("player");
        map.addPoint("Ship", s(0), new GeoPlace(0, 10));
        map.addPoint("Ship", s(100), new GeoPlace(0, 10.2));
        map.setPlayingTime(s(10));
        MapAnimation.Model model = map.model();
        MapPanel panel = map.panel(800, 600, MapSource.OPENSTREETMAP, NO_TILES, 0);
        MapAnimation.Player player = map.new Player(model, panel);
        player.controls();
        player.start = 0;
        player.next(2_000_000_000L);
        assertEquals(20, model.seconds, 1e-9, "100 s in 10 s, so 10 times as fast");
        assertEquals("20.00 s", player.clock.getText());
        player.next(60_000_000_000L);
        assertEquals(100, model.seconds);
        assertFalse(player.timer.isRunning());
    }

    @Test
    public void testTheClockHasAUnitThatFits() {
        assertEquals("12.50 s", MapAnimation.Player.clock(12.5));
        assertEquals("4 min 05 s", MapAnimation.Player.clock(245));
        assertEquals("3 h 20 min", MapAnimation.Player.clock(12_000));
        assertEquals("12.5 days", MapAnimation.Player.clock(12.5 * 86400));
    }

    @Test
    public void testRefusesWrongInput() {
        MapAnimation map = new MapAnimation("");
        assertEquals("There is nothing that moves yet. First add points, a mover or a ring.",
                assertThrows(IllegalStateException.class, map::show).getMessage());
        map.addRing("Wave", new GeoPlace(0, 0), s(0), Speed.ofSi(1000));
        assertEquals("A mover or a ring can go on forever. Tell the map how long it plays, with setDuration.",
                assertThrows(IllegalStateException.class, map::model).getMessage());

        map.addPoint("Ship", s(10), new GeoPlace(0, 0));
        assertEquals("The time of Ship goes back from 10.0000 s to 5.00000 s. Does another thing have the same name?",
                assertThrows(IllegalArgumentException.class, () -> map.addPoint("Ship", s(5), new GeoPlace(0, 0)))
                        .getMessage());
        assertThrows(IllegalArgumentException.class, () -> map.addMover("Ship", time -> new GeoPlace(0, 0)));
        map.addMover("Boat", time -> new GeoPlace(0, 0));
        assertThrows(IllegalArgumentException.class, () -> map.addPoint("Boat", s(0), new GeoPlace(0, 0)));
        assertThrows(IllegalArgumentException.class, () -> map.addPoint("Ship", s(1 / 0.0), new GeoPlace(0, 0)));
        assertThrows(IllegalArgumentException.class, () -> map.addRing("Bad", new GeoPlace(0, 0), s(0), Speed.ofSi(0)));
        assertThrows(IllegalArgumentException.class, () -> map.addBuffer("Zone",
                GeoCorridor.of(new GeoPlace(0, 0), new GeoPlace(0, 1)), Length.ofSi(0)));
        assertThrows(IllegalArgumentException.class, () -> map.setDuration(s(0)));
        assertThrows(IllegalArgumentException.class, () -> map.setPlayingTime(s(-1)));
    }

    @Test
    public void testTheExampleDraws() {
        MapAnimation map = MapAnimationExample.create();
        assertEquals(120, map.model().end());
        BufferedImage image = map.createImage(800, 600, MapSource.OPENSTREETMAP, NO_TILES, 60);
        assertNotEquals(image.getRGB(5, 595), image.getRGB(400, 300), "the waves are in the middle");
    }
}
