package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import javax.swing.*;

import static org.junit.jupiter.api.Assertions.*;

public class PlanetaryAnimationTest {

    private static final int WIDTH = 1000;
    private static final int HEIGHT = 700;

    private final PlanetaryAnimation animation = new PlanetaryAnimation("test");

    @Test
    public void testBetweenTwoPoints() {
        animation.addPoint("a", hours(1), km(10), km(0));
        animation.addPoint("a", hours(2), km(20), km(-4));
        animation.addPoint("a", hours(6), km(20), km(4));

        assertPosition(10, 0, 0);
        assertPosition(15, -2, 1.5);
        assertPosition(20, 0, 4);
        assertPosition(20, 4, 9);
    }

    @Test
    public void testADivisionByZeroIsRefused() {
        for (double wrong : new double[] {Double.NaN, Double.POSITIVE_INFINITY}) {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> animation.addPoint("a", hours(0), km(wrong), km(1)));
            assertTrue(refusal.getMessage().endsWith("Is there a division by 0 in your program?"), refusal.getMessage());
            assertThrows(IllegalArgumentException.class, () -> animation.addPoint("a", hours(0), km(1), km(wrong)));
            assertThrows(IllegalArgumentException.class, () -> animation.addPoint("a", hours(wrong), km(1), km(1)));
        }
    }

    @Test
    public void testPlayingTime() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("a", hours(40), km(1), km(0));
        long second = 1_000_000_000L;

        assertEquals(20 * 3600, animation.secondsAfter(10 * second), 1e-6, "20 seconds for everything");
        animation.setPlayingTime(new Duration(1, Duration.Unit.min));
        assertEquals(20 * 3600, animation.secondsAfter(30 * second), 1e-6);
        assertEquals(40 * 3600, animation.secondsAfter(90 * second), 1e-6, "it stops at the end");
    }

    @Test
    public void testAKilometerIsEquallyLongInBothDirections() {
        animation.addPoint("a", hours(0), km(-300), km(-5));
        animation.addPoint("a", hours(1), km(800), km(5));

        for (int width : new int[] {300, 1000, 3000}) {
            PlanetaryAnimation.View view = animation.new View(width, HEIGHT, 0);
            assertEquals(view.x(5000) - view.x(4000), view.y(4000) - view.y(5000), 1e-9);
        }
    }

    @Test
    public void testShowsTheWholeWayFromTheStart() {
        throwAway();
        PlanetaryAnimation.View start = animation.new View(WIDTH, HEIGHT, 0);
        PlanetaryAnimation.View end = animation.new View(WIDTH, HEIGHT, animation.end());

        assertTrue(isInside(start, animation.positionAt("fast", animation.end())));
        assertEquals(start.x(0), end.x(0), 1e-9, "the camera stands still");
    }

    @Test
    public void testFollowingNeverLosesABody() {
        throwAway();
        animation.followBodies();

        for (int width : new int[] {300, 1000, 3000}) {
            for (int i = 0; i <= 5000; i++) {
                double seconds = animation.end() * i / 5000;
                PlanetaryAnimation.View view = animation.new View(width, HEIGHT, seconds);
                for (String name : new String[] {"planet", "moon", "fast"}) {
                    Point2D place = view.pixel(animation.positionAt(name, seconds));
                    assertTrue(place.getX() > 0 && place.getX() < width && place.getY() > 0 && place.getY() < HEIGHT,
                            name + " at " + seconds + " s is at " + place + " in a window of " + width);
                }
            }
        }
    }

    @Test
    public void testFollowingZoomsIn() {
        throwAway();
        double everything = animation.new View(WIDTH, HEIGHT, 0).radius("planet");
        animation.followBodies();

        assertTrue(animation.new View(WIDTH, HEIGHT, 0).radius("planet") > 2 * everything);
    }

    @Test
    public void testRealSize() {
        animation.addPoint("planet", hours(0), km(0), km(0));
        animation.addPoint("satellite", hours(0), km(0), km(7000));
        animation.addPoint("satellite", hours(1), km(0), km(-7000));
        PlanetaryAnimation.View dots = animation.new View(WIDTH, HEIGHT, 0);
        assertEquals(dots.radius("satellite"), dots.radius("planet"));

        animation.setRadius("planet", km(6371));
        PlanetaryAnimation.View view = animation.new View(WIDTH, HEIGHT, 0);
        assertEquals(view.x(6_371_000) - view.x(0), view.radius("planet"), 1e-9);
        assertTrue(view.y(7_000_000) < view.y(0) - view.radius("planet"), "the satellite is outside the planet");
    }

    @Test
    public void testALargePlanetFitsInTheWindow() {
        animation.addPoint("planet", hours(0), km(0), km(0));
        animation.setRadius("planet", km(6371));

        PlanetaryAnimation.View view = animation.new View(WIDTH, HEIGHT, 0);
        assertTrue(view.radius("planet") < HEIGHT / 2.0);
    }

    @Test
    public void testAxesOnlyIfYouWant() {
        throwAway();
        int[] without = pixels();
        assertArrayEquals(without, pixels(), "two pictures of the same moment are the same");

        animation.showAxes();
        assertFalse(Arrays.equals(without, pixels()));
    }

    @Test
    public void testTail() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("a", hours(100), km(100), km(0));
        int[] wholeWay = pixels();
        assertFalse(isDark(wholeWay, 20), "you see the whole way");

        animation.setTail(hours(10));
        int[] lastPart = pixels();
        assertTrue(isDark(lastPart, 20), "you only see the last part");
        assertFalse(isDark(lastPart, 48));
    }

    @Test
    public void testSqueezedDistances() {
        animation.squeezeDistances();
        animation.addPoint("Sun", hours(0), km(0), km(0));
        animation.addPoint("near", hours(0), km(100), km(0));
        animation.addPoint("far", hours(0), km(0), km(-400));

        Point2D sun = animation.placeAt("Sun", 0);
        Point2D near = animation.placeAt("near", 0);
        Point2D far = animation.placeAt("far", 0);
        assertEquals(2, far.distance(sun) / near.distance(sun), 1e-9, "4 times as far looks 2 times as far");
        assertEquals(0, near.getY(), 1e-9, "the direction stays the same");
        assertEquals(0, far.getX(), 1e-9);
    }

    @Test
    public void testSqueezedDistancesHaveNoRealSizes() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("b", hours(0), km(1000), km(0));
        animation.setRadius("a", km(500));
        double real = animation.new View(WIDTH, HEIGHT, 0).radius("a");
        animation.squeezeDistances();

        assertTrue(animation.new View(WIDTH, HEIGHT, 0).radius("a") < real / 5);
    }

    @Test
    public void testAxesNeedRealDistances() {
        animation.squeezeDistances();
        assertThrows(IllegalStateException.class, () -> animation.showAxes());

        PlanetaryAnimation other = new PlanetaryAnimation("test");
        other.showAxes();
        assertThrows(IllegalStateException.class, () -> other.squeezeDistances());
    }

    @Test
    public void testRepeat() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("a", hours(40), km(1), km(0));
        animation.repeat();

        assertEquals(20 * 3600, animation.secondsAfter(10_000_000_000L), 1e-6);
        assertEquals(10 * 3600, animation.secondsAfter(45_000_000_000L), 1e-6, "in the third time");
    }

    @Test
    public void testDate() {
        animation.setStartDate(LocalDate.of(2027, 12, 31));
        double day = 24 * 3600;

        assertEquals("31 December 2027", animation.dateText(0.9 * day, day));
        assertEquals("1 January 2028", animation.dateText(day, day));
        assertEquals("30 December 2027", animation.dateText(-0.1 * day, day));
        assertEquals("January 2028", animation.dateText(day, 40 * day), "too quick to read the day");
        assertEquals("2028", animation.dateText(day, 400 * day));
    }

    @Test
    public void testTailBeforeTheStart() {
        animation.addPoint("a", hours(-5), km(-5), km(3));
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("a", hours(5), km(5), km(3));

        assertPosition(0, 0, 0);
        assertEquals(0, animation.secondsAfter(0), 1e-9, "it starts at time 0");
        int[] wholeWay = pixelsAt(0);
        animation.setTail("a", hours(1));
        assertFalse(Arrays.equals(wholeWay, pixelsAt(0)), "the part before the start is visible");
    }

    @Test
    public void testOwnTail() {
        throwAway();
        double late = 0.9 * animation.end();
        int[] wholeWay = pixelsAt(late);
        animation.setTail("moon", hours(10));
        int[] shortMoon = pixelsAt(late);
        assertFalse(Arrays.equals(wholeWay, shortMoon));

        animation.setTail("fast", hours(10));
        int[] bothShort = pixelsAt(late);
        assertFalse(Arrays.equals(shortMoon, bothShort), "the other one still had its whole way");

        animation.setTail(hours(100));
        assertArrayEquals(bothShort, pixelsAt(late), "the own tail is more important");
    }

    @Test
    public void testColor() {
        for (boolean before : new boolean[] {true, false}) {
            PlanetaryAnimation sun = new PlanetaryAnimation("test");
            if (before) {
                sun.setColor("Sun", Color.RED);
            }
            sun.addPoint("Sun", hours(0), km(0), km(0));
            if (!before) {
                sun.setColor("Sun", Color.RED);
            }
            BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
            sun.draw(image.createGraphics(), WIDTH, HEIGHT, 0);
            Color middle = new Color(image.getRGB(WIDTH / 2, HEIGHT / 2));
            assertTrue(middle.getRed() > 200 && middle.getRed() > middle.getBlue() + 50, "it is " + middle);
        }
    }

    @Test
    public void testUnitsOfTheClock() {
        assertEquals(PlanetaryAnimation.Clock.SECONDS, PlanetaryAnimation.Clock.bestFor(100));
        assertEquals(PlanetaryAnimation.Clock.MINUTES, PlanetaryAnimation.Clock.bestFor(92 * 60));
        assertEquals(PlanetaryAnimation.Clock.HOURS, PlanetaryAnimation.Clock.bestFor(24 * 3600));
        assertEquals(PlanetaryAnimation.Clock.DAYS, PlanetaryAnimation.Clock.bestFor(365 * 86_400));
        assertEquals(PlanetaryAnimation.Clock.YEARS, PlanetaryAnimation.Clock.bestFor(1e9));
        assertTrue(PlanetaryAnimation.Clock.MINUTES.text(92.4 * 60).startsWith("92.4 "));
    }

    @Test
    public void testUnitsOfTheScale() {
        double toTheSun = 149_597_870_700.0;

        assertScale(PlanetaryAnimation.Distance.METER, "200 ", 200);
        assertScale(PlanetaryAnimation.Distance.KILOMETER, "5,000 ", 5e6);
        assertScale(PlanetaryAnimation.Distance.MILLION_KILOMETERS, "2 ", 2e9);
        assertScale(PlanetaryAnimation.Distance.EARTH_TO_SUN, "0.5 ", 0.5 * toTheSun);
        assertEquals(PlanetaryAnimation.Distance.EARTH_TO_SUN, PlanetaryAnimation.Distance.bestFor(toTheSun));
    }

    @Test
    public void testEverythingInOnePlace() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("b", hours(0), km(0), km(0));
        animation.addPoint("c", hours(0), km(0), km(0));
        animation.showAxes();
        animation.followBodies();

        assertDoesNotThrow(this::pixels);
    }

    @Test
    public void testTimeCannotGoBack() {
        animation.addPoint("a", hours(2), km(1), km(1));
        animation.addPoint("b", hours(0), km(1), km(1));

        assertThrows(IllegalArgumentException.class, () -> animation.addPoint("a", hours(1), km(1), km(1)));
    }

    @Test
    public void testNothingOrLess() {
        for (double wrong : new double[] {0, -1, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> animation.setPlayingTime(hours(wrong)));
            assertThrows(IllegalArgumentException.class, () -> animation.setTail(hours(wrong)));
            assertThrows(IllegalArgumentException.class, () -> animation.setTail("a", hours(wrong)));
            assertThrows(IllegalArgumentException.class, () -> animation.setRadius("a", km(wrong)));
        }
        assertThrows(IllegalStateException.class, animation::show);
    }

    @Test
    public void testPlaysOnceOrAgainAndAgain() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("a", hours(40), km(1), km(0));
        animation.setPlayingTime(new Duration(20, Duration.Unit.s));
        PlanetaryAnimation.Player player = waitingPlayer();

        player.play();
        player.next(player.start + 5_000_000_000L);
        assertEquals(10 * 3600, player.seconds, 1e-6);
        player.next(player.start + 60_000_000_000L);
        assertFalse(player.timer.isRunning(), "it stops at the end");

        animation.repeat();
        player.play();
        player.next(player.start + 40_000_000_000L);
        assertTrue(player.timer.isRunning(), "and doesn't stop if it repeats");
        player.removeNotify();
        assertFalse(player.timer.isRunning(), "until you close the window");
    }

    @Test
    public void testAgainAndWhatThePlayerShows() {
        throwAway();
        PlanetaryAnimation.Player player = waitingPlayer();
        JPanel inside = animation.inside(player);

        JButton again = (JButton) ((JPanel) inside.getComponent(1)).getComponent(0);
        assertEquals("Again", again.getText());
        again.doClick(0);
        assertTrue(player.timer.isRunning());
        player.next(player.start + 10_000_000_000L);
        player.timer.stop();

        BufferedImage expected = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(expected.createGraphics(), WIDTH, HEIGHT, player.seconds);
        assertTrue(SimpleAnimationTest.sameImage(expected, SimpleAnimationTest.painted(player, WIDTH, HEIGHT)));
    }

    @Test
    public void testZoomUnlessYouTurnItOff() {
        throwAway();
        PlanetaryAnimation.Player player = waitingPlayer();
        JPanel buttons = (JPanel) animation.inside(player).getComponent(1);
        assertEquals(List.of("Again", "+", "\u2212", "Reset"),
                Arrays.stream(buttons.getComponents()).map(button -> ((JButton) button).getText()).toList());
        assertEquals(1, player.getMouseWheelListeners().length);

        PlanetaryAnimation fixed = new PlanetaryAnimation("no zoom");
        fixed.addPoint("a", hours(0), km(0), km(0));
        fixed.noZoom();
        PlanetaryAnimation.Player other = fixed.new Player();
        JPanel fewer = (JPanel) fixed.inside(other).getComponent(1);
        assertEquals(1, fewer.getComponentCount());
        assertEquals(0, other.getMouseWheelListeners().length);
    }

    @Test
    public void testYourZoomComesOnTopOfTheCamera() {
        throwAway();
        double seconds = animation.end() / 3;
        PlanetaryAnimation.View camera = animation.new View(WIDTH, HEIGHT, seconds);
        double kilometer = camera.x(1000) - camera.x(0);
        Point2D mouse = new Point2D.Double(300, 200);
        Point2D underTheMouse = new Point2D.Double(
                (mouse.getX() - camera.x(0)) / kilometer * 1000, (camera.y(0) - mouse.getY()) / kilometer * 1000);

        animation.panZoom.zoom(4, mouse);
        PlanetaryAnimation.View zoomed = animation.new View(WIDTH, HEIGHT, seconds);
        assertEquals(4 * kilometer, zoomed.x(1000) - zoomed.x(0), 1e-9);
        assertEquals(mouse.getX(), zoomed.x(underTheMouse.getX()), 1e-6, "what was under the mouse stays there");
        assertEquals(mouse.getY(), zoomed.y(underTheMouse.getY()), 1e-6);
        // Without zoom, the planet of 5 km is smaller than a dot
        assertEquals(PlanetaryAnimation.DOT_RADIUS, camera.radius("planet"), 1e-9);
        assertEquals(4 * 5 * kilometer, zoomed.radius("planet"), 1e-9, "real sizes grow along");

        animation.panZoom.pan(50, -20);
        PlanetaryAnimation.View moved = animation.new View(WIDTH, HEIGHT, seconds);
        assertEquals(zoomed.x(0) + 50, moved.x(0), 1e-9);
        assertEquals(zoomed.y(0) - 20, moved.y(0), 1e-9);

        animation.panZoom.reset();
        PlanetaryAnimation.View back = animation.new View(WIDTH, HEIGHT, seconds);
        assertEquals(camera.x(1234), back.x(1234), 1e-9);
        assertEquals(camera.y(-567), back.y(-567), 1e-9);
    }

    @Test
    public void testTheScaleShowsTheZoomedDistance() {
        throwAway();
        PlanetaryAnimation.View camera = animation.new View(WIDTH, HEIGHT, 0);
        double pixelsPerMeter = camera.x(1) - camera.x(0);
        animation.panZoom.zoom(3, new Point2D.Double(WIDTH / 2.0, HEIGHT / 2.0));
        BufferedImage zoomed = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(zoomed.createGraphics(), WIDTH, HEIGHT, 0);

        assertArrayEquals(scaleIn(scale(3 * pixelsPerMeter)), scaleIn(zoomed), "the scale for the zoomed meters");
        assertFalse(Arrays.equals(scaleIn(scale(pixelsPerMeter)), scaleIn(zoomed)));
    }

    private static BufferedImage scale(double pixelsPerMeter) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        PlanetaryAnimation.drawSky(g, WIDTH, HEIGHT);
        PlanetaryAnimation.drawScale(g, WIDTH, HEIGHT, pixelsPerMeter);
        return image;
    }

    /** Which pixels in the bottom left corner have the color of the scale. */
    private static boolean[] scaleIn(BufferedImage image) {
        int top = HEIGHT - PlanetaryAnimation.MARGIN - 40;
        int[] corner = image.getRGB(PlanetaryAnimation.MARGIN - 4, top, 400, 40, null, 0, 400);
        boolean[] soft = new boolean[corner.length];
        for (int i = 0; i < corner.length; i++) {
            soft[i] = corner[i] == PlanetaryAnimation.SOFT_TEXT.getRGB();
        }
        return soft;
    }

    @Test
    public void testSqueezedAndZoomedStillSaysNotReal() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("b", hours(0), km(1000), km(0));
        animation.squeezeDistances();
        animation.panZoom.zoom(5, new Point2D.Double(100, 100));
        assertTrue(softTextBottomLeft() > 20, "The distances are not real");
    }

    @Test
    public void testSqueezedDistancesSayTheyAreNotReal() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("b", hours(0), km(1000), km(0));
        assertEquals(0, softTextBottomLeft());
        animation.squeezeDistances();
        assertTrue(softTextBottomLeft() > 20, "The distances are not real");
    }

    @Test
    public void testTheTimerMovesThePlayerOn() throws Exception {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.addPoint("a", hours(40), km(1), km(0));
        PlanetaryAnimation.Player player = animation.new Player();
        player.play();
        try {
            SimpleAnimationTest.waitUntilItMoves(() -> player.seconds);
        } finally {
            player.timer.stop();
        }
    }

    @Test
    public void testRepeatingSomethingThatStandsStill() {
        animation.addPoint("a", hours(0), km(0), km(0));
        animation.repeat();
        PlanetaryAnimation.Player player = waitingPlayer();
        player.play();
        player.next(player.start + 5_000_000_000L);
        assertEquals(0, player.seconds);
        assertTrue(player.timer.isRunning(), "it repeats");
        player.timer.stop();
    }

    @Test
    public void testTheDateIsInThePicture() {
        throwAway();
        int[] clock = pixels();
        animation.setStartDate(LocalDate.of(2027, 12, 31));
        assertFalse(Arrays.equals(clock, pixels()));
    }

    @Test
    public void testANameGoesToTheLeftIfThereIsNoRoomOnTheRight() {
        String name = "A name that is long";
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Point2D place = new Point2D.Double(WIDTH - 20, HEIGHT / 2.0);
        PlanetaryAnimation.drawNames(image.createGraphics(), WIDTH, List.of(
                new PlanetaryAnimation.Spot(name, Color.WHITE, place, PlanetaryAnimation.DOT_RADIUS)));
        assertEquals(0, lightPixels(image, WIDTH - 20, WIDTH), "nothing on the right");
        assertTrue(lightPixels(image, 0, WIDTH - 20) > 20, "the name is on the left");
    }

    @Test
    public void testOneTimeTheDistanceToTheSun() {
        double toTheSun = 149_597_870_700.0;
        String one = PlanetaryAnimation.Distance.EARTH_TO_SUN.text(toTheSun);
        String two = PlanetaryAnimation.Distance.EARTH_TO_SUN.text(2 * toTheSun);
        assertTrue(two.startsWith("2 "), two);
        assertFalse(Character.isDigit(one.charAt(0)), "not with the number 1: " + one);
    }

    /** How many pixels between these columns are light, such as the letters of a name. */
    private static long lightPixels(BufferedImage image, int from, int to) {
        long light = 0;
        for (int x = from; x < to; x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                light += (image.getRGB(x, y) & 0xFF) > 100 ? 1 : 0;
            }
        }
        return light;
    }

    /** How many pixels in the bottom left corner have the color of the soft text, where the squeezed note is. */
    private long softTextBottomLeft() {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), WIDTH, HEIGHT, 0);
        int[] corner = image.getRGB(PlanetaryAnimation.MARGIN, HEIGHT - PlanetaryAnimation.MARGIN - 14, 180, 14, null, 0, 180);
        return Arrays.stream(corner).filter(pixel -> pixel == PlanetaryAnimation.SOFT_TEXT.getRGB()).count();
    }

    /** A player that doesn't really start before the test is over, so only the test moves it on. */
    @Test
    public void testAStarrySkyOnlyIfYouAskForIt() {
        throwAway();
        BufferedImage stars = PlanetaryAnimation.drawStarfield(WIDTH, HEIGHT);
        BufferedImage plain = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(plain.createGraphics(), WIDTH, HEIGHT, 0);
        assertTrue(sameAsTheStars(plain, stars) < 0.3, "without showStars(), only a few faint stars");

        animation.showStars();
        BufferedImage starry = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(starry.createGraphics(), WIDTH, HEIGHT, 0);
        assertTrue(sameAsTheStars(starry, stars) > 0.9, "all stars, except behind the bodies and the text");

        animation.panZoom.zoom(3, new Point2D.Double(300, 200));
        animation.panZoom.pan(40, 30);
        BufferedImage zoomed = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(zoomed.createGraphics(), WIDTH, HEIGHT, 0);
        assertTrue(sameAsTheStars(zoomed, stars) > 0.9, "the stars are far away, so they stand still");

        assertSame(animation.starfield(WIDTH, HEIGHT), animation.starfield(WIDTH, HEIGHT), "drawn only once");
        assertEquals(1200, animation.starfield(1200, HEIGHT).getWidth(), "and again for another size");
    }

    @Test
    public void testTheStarsAreBrightAndFaintAndColored() {
        BufferedImage stars = PlanetaryAnimation.drawStarfield(WIDTH, HEIGHT);
        BufferedImage few = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        PlanetaryAnimation.drawSky(few.createGraphics(), WIDTH, HEIGHT);
        int space = PlanetaryAnimation.SPACE.getRGB();
        int lit = 0;
        int fewLit = 0;
        int bright = 0;
        int blue = 0;
        int red = 0;
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                Color color = new Color(stars.getRGB(x, y));
                lit += stars.getRGB(x, y) != space ? 1 : 0;
                fewLit += few.getRGB(x, y) != space ? 1 : 0;
                bright += color.getGreen() > 200 ? 1 : 0;
                blue += color.getBlue() > 150 && color.getBlue() > color.getRed() + 40 ? 1 : 0;
                red += color.getRed() > 150 && color.getRed() > color.getBlue() + 40 ? 1 : 0;
            }
        }
        assertTrue(lit > 5 * fewLit, lit + " pixels with stars, and " + fewLit + " without showStars()");
        assertTrue(bright > 0, "a few bright stars");
        assertTrue(blue > 0, "blue stars");
        assertTrue(red > 0, "orange and red stars");
        assertArrayEquals(stars.getRGB(0, 0, WIDTH, HEIGHT, null, 0, WIDTH),
                PlanetaryAnimation.drawStarfield(WIDTH, HEIGHT).getRGB(0, 0, WIDTH, HEIGHT, null, 0, WIDTH), "the same every time");
    }

    /** Of the pixels where the sky has a star, the part that the picture shows as it is. */
    private static double sameAsTheStars(BufferedImage picture, BufferedImage stars) {
        int space = PlanetaryAnimation.SPACE.getRGB();
        int lit = 0;
        int same = 0;
        for (int x = 0; x < stars.getWidth(); x++) {
            for (int y = 0; y < stars.getHeight(); y++) {
                if (stars.getRGB(x, y) != space) {
                    lit++;
                    same += picture.getRGB(x, y) == stars.getRGB(x, y) ? 1 : 0;
                }
            }
        }
        return (double) same / lit;
    }

    private PlanetaryAnimation.Player waitingPlayer() {
        PlanetaryAnimation.Player player = animation.new Player();
        player.timer.setInitialDelay(3_600_000);
        return player;
    }

    /** A planet, a moon that goes around it, and something that suddenly flies away. */
    private void throwAway() {
        animation.addPoint("planet", hours(0), km(0), km(0));
        animation.setRadius("planet", km(5));
        for (int i = 0; i <= 1000; i++) {
            double angle = i / 10.0;
            animation.addPoint("moon", hours(i), km(20 * Math.cos(angle)), km(20 * Math.sin(angle)));
            animation.addPoint("fast", hours(i), km(i < 600 ? 10 : 10 + 3 * (i - 600)), km(0));
        }
    }

    private void assertPosition(double x, double y, double hour) {
        assertEquals(x * 1000, animation.positionAt("a", hour * 3600).getX(), 1e-6);
        assertEquals(y * 1000, animation.positionAt("a", hour * 3600).getY(), 1e-6);
    }

    /** The picture halfway. */
    private int[] pixels() {
        return pixelsAt(animation.end() / 2);
    }

    private int[] pixelsAt(double seconds) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), WIDTH, HEIGHT, seconds);
        return image.getRGB(0, 0, WIDTH, HEIGHT, null, 0, WIDTH);
    }

    /** If there is no line at this number of kilometers from the start. */
    private boolean isDark(int[] pixels, double kilometers) {
        PlanetaryAnimation.View view = animation.new View(WIDTH, HEIGHT, animation.end() / 2);
        int pixel = pixels[(int) view.y(0) * WIDTH + (int) view.x(kilometers * 1000)];
        return (pixel >> 16 & 0xFF) + (pixel >> 8 & 0xFF) + (pixel & 0xFF) < 70;
    }

    private static boolean isInside(PlanetaryAnimation.View view, Point2D position) {
        Point2D place = view.pixel(position);
        return place.getX() > 0 && place.getX() < WIDTH && place.getY() > 0 && place.getY() < HEIGHT;
    }

    private static void assertScale(PlanetaryAnimation.Distance unit, String number, double meters) {
        assertEquals(unit, PlanetaryAnimation.Distance.bestFor(meters));
        assertTrue(unit.text(meters).startsWith(number), unit.text(meters));
    }

    private static Duration hours(double hours) {
        return new Duration(hours, Duration.Unit.h);
    }

    private static Length km(double kilometers) {
        return new Length(kilometers, Length.Unit.km);
    }
}
