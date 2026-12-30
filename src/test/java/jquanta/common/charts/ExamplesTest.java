package jquanta.common.charts;

import jquanta.common.examples.*;
import org.jfree.chart.plot.XYPlot;
import org.jfree.data.xy.XYDataset;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.djunits.util.Constants.PLANCK;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Plays every example for a while, without a window, so an example can't break without anybody noticing.
 */
public class ExamplesTest {

    /** Plays a scene to this moment, in pictures of 1/60 of a second, like the window does, and draws it. */
    private static void play(Stage.Scene scene, double seconds, double pace) {
        scene.restart();
        for (int picture = 0; picture * pace / 60 <= seconds; picture++) {
            scene.advance(Math.min(scene.end(), picture * pace / 60));
        }
        assertNotNull(StageTest.picture(scene, 1024, 700));
    }

    @Test
    public void testGridExample() {
        GridAnimation measles = GridExample.create();
        GridAnimation.Model model = measles.new Model();
        int changed = 0;
        // Sometimes the first person is better again before anybody else gets ill. Not ten times in a row
        for (int town = 0; town < 10 && changed <= 1; town++) {
            play(model, 6, 1);
            changed = 0;
            for (double[] row : model.now) {
                for (double cell : row) {
                    changed += cell == 1 || cell == 2 ? 1 : 0;
                }
            }
        }
        assertTrue(changed > 1, "the measles spread");
    }

    @Test
    public void testWaveExample() {
        WaveAnimation guitar = WaveExample.create();
        WaveAnimation.Model model = guitar.new Model();
        play(model, 0.2, 0.005);
        assertEquals(List.of(0.0, 0.325, 0.65), model.nodes().stream().map(x -> Math.round(x * 1000) / 1000.0).toList(),
                "the second harmonic has a node in the middle");
    }

    @Test
    public void testParticleExample() {
        ParticleAnimation box = ParticleExample.create();
        ParticleAnimation.Model model = box.new Model();
        play(model, 5 * box.pace(), box.pace());
        assertEquals(300, model.counts()[0] + model.counts()[1] + 2 * model.counts()[2], "every AB is one A and one B");
    }

    @Test
    public void testHistogramExample() {
        HistogramAnimation dice = HistogramExample.create();
        HistogramAnimation.Model model = dice.model();
        play(model, 30, 1);
        assertTrue(model.count > 10_000);
        assertEquals(7, model.mean(), 0.1);
    }

    @Test
    public void testSolarSystemExample() {
        PlanetaryAnimation solarSystem = SolarSystemExample.create();
        double year = 365.26 * 24 * 3600;
        double au = SolarSystemExample.AU * 1000;
        assertEquals(au, solarSystem.positionAt("Earth", year).getX(), 0.001 * au, "around once in a year");
        assertEquals(0, solarSystem.positionAt("Earth", year).getY(), 0.01 * au);
        assertEquals(5.203 * au, solarSystem.positionAt("Jupiter", 0).distance(0, 0), 1e-6 * au);

        // Without zoom, Mercury is close to the Sun; with zoom, far enough away to see it go around
        PlanetaryAnimation.View whole = solarSystem.new View(1200, 800, 0);
        double close = whole.pixel(solarSystem.positionAt("Mercury", 0)).distance(whole.pixel(new Point2D.Double()));
        assertTrue(close < 30, close + " pixels");
        solarSystem.panZoom.zoom(8, new Point2D.Double(600, 400));
        PlanetaryAnimation.View zoomed = solarSystem.new View(1200, 800, 0);
        assertEquals(8 * close, zoomed.pixel(solarSystem.positionAt("Mercury", 0)).distance(zoomed.pixel(new Point2D.Double())),
                1e-6);
    }

    @Test
    public void testMoonLandingExample() {
        SimpleAnimation landing = MoonLandingExample.create();
        double end = landing.end();
        assertEquals(0, landing.positionAt("lander", end).getY(), 1e-9, "it lands");
        assertEquals(MoonLandingExample.SLOW_SPEED, landing.positionAt("lander", end - 1).getY(), 1e-9, "slowly");
        assertEquals(MoonLandingExample.START_HEIGHT, landing.positionAt("lander", 0).getY(), 1e-9);
        assertEquals(MoonLandingExample.SLOW_HEIGHT, landing.positionAt("lander", end - 10).getY(), 1e-6);

        // A big flame while it brakes, a smaller one while it holds its speed, and none on the ground
        int braking = flame(landing.pictureAt("lander", 1).image());
        int holding = flame(landing.pictureAt("lander", end - 1).image());
        int landed = flame(landing.pictureAt("lander", end).image());
        assertTrue(braking > holding, braking + " > " + holding);
        assertTrue(holding > 0);
        assertEquals(0, landed);
        BufferedImage lander = landing.pictureAt("lander", end).image();
        assertNotEquals(0, lander.getRGB(lander.getWidth() * 9 / 100, lander.getHeight() - 2) >>> 24, "the feet touch the ground");
    }

    /** How many pixels of the flame there are, between the legs below the engine. */
    private static int flame(BufferedImage lander) {
        int pixels = 0;
        for (int y = lander.getHeight() * 78 / 100; y < lander.getHeight(); y++) {
            for (int x = lander.getWidth() * 40 / 100; x < lander.getWidth() * 60 / 100; x++) {
                pixels += (lander.getRGB(x, y) >>> 24) > 20 ? 1 : 0;
            }
        }
        return pixels;
    }

    @Test
    public void testTeaChartExample() {
        XYPlot plot = TeaChartExample.create().createChart().getXYPlot();
        XYDataset lines = plot.getDataset();
        int minute = 0;
        while (lines.getYValue(0, minute) > TeaChartExample.DRINKABLE) {
            minute++;
        }
        // 20 + 70 e^(-t/20) = 60, so t = 20 ln(70/40) = 11.2 minutes
        assertEquals(12, minute);
        assertEquals(TeaChartExample.DRINKABLE, lines.getYValue(1, 50), 1e-9);
    }

    @Test
    public void testVectorFieldExample() {
        VectorFieldAnimation growth = VectorFieldExample.create();
        VectorFieldAnimation.Model model = growth.model();
        play(model, 10, 1);
        for (double[] particle : model.particles) {
            assertEquals(10, particle[0], 1e-9);
        }
        assertEquals(1 / (1 + 49 * Math.exp(-10)), model.particles[0][1], 1e-6, "the logistic curve from 0.02");
        assertEquals(1, model.particles[2][1], 1e-3, "too many goes down to the most");
    }

    @Test
    public void testSnowflakeExample() {
        AtomAnimation.Flight flight = SnowflakeExample.create().flight();
        flight.advance(15);
        assertNotNull(StageTest.picture(flight, 1024, 700));
    }

    @Test
    public void testElectronExample() {
        LevelAnimation.Play play = ElectronExample.create().play();
        play.advance(play.round());
        assertEquals(List.of("656 nm", "486 nm", "434 nm"), play.photons().stream().map(LevelAnimation.Jump::light).toList());
        assertNotNull(StageTest.picture(play, 1024, 700));
    }

    @Test
    public void testCesiumAtomExample() {
        LevelAnimation.Play play = CesiumAtomExample.create().play();
        assertEquals("-38.0 µeV", play.energyText(-PLANCK.si * CesiumAtomExample.WAVES_PER_SECOND));
        assertEquals("0.0 µeV", play.energyText(0));
        play.advance(play.round() + 1);
        assertEquals(List.of(), play.photons(), "it only catches photons");
        assertNotNull(StageTest.picture(play, 1024, 700));
    }

    @Test
    public void testCesiumClockExample() {
        assertEquals(1, CesiumClockExample.chance(0), 1e-12, "the right frequency changes every atom");
        assertEquals(CesiumClockExample.chance(-2), CesiumClockExample.chance(2), 1e-12);
        for (double wrong = 1.5; wrong <= 5; wrong += 0.01) {
            assertTrue(CesiumClockExample.chance(wrong) < 0.13, "few atoms change at " + wrong + " Hz too many");
        }
        GridAnimation.Model model = CesiumClockExample.create().new Model();
        play(model, 2, 1);
        double changed = Arrays.stream(model.now).flatMapToDouble(Arrays::stream).sum();
        assertEquals(1000 * CesiumClockExample.chance(3), changed, 60, "the dial starts at the wrong place");
    }

    @Test
    public void testSatelliteExample() {
        assertEquals(92.8, SatelliteExample.roundInSeconds() / 60, 0.2, "about 93 minutes, like the real one");
        assertNotNull(SatelliteExample.create());
    }

    @Test
    public void testTriangleExample() {
        BufferedImage drawing = TriangleExample.create().createImage(600, 600);
        // The middle of the triangle stays empty
        assertEquals(Color.WHITE.getRGB(), drawing.getRGB(300, 330));
    }

    /** Every example is in the table of the README, so you can find it. */
    @Test
    public void testReadmeNamesEveryExample() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        try (Stream<Path> files = Files.list(Path.of("src/test/java/jquanta/common/examples"))) {
            List<String> missing = files.map(file -> file.getFileName().toString().replace(".java", ""))
                    .filter(name -> name.endsWith("Example") && !readme.contains("| `" + name + "` |")).toList();
            assertEquals(List.of(), missing);
        }
    }
}
