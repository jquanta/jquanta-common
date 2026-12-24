package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.function.DoubleSupplier;
import javax.swing.*;

public class SimpleAnimationTest {

    private final SimpleAnimation animation = new SimpleAnimation("test");

    @Test
    public void testBetweenTwoPoints() {
        animation.addPoint("a", seconds(1), meters(10));
        animation.addPoint("a", new Duration(3000, Duration.Unit.ms), new Length(0.02, Length.Unit.km));

        Assertions.assertEquals(15, animation.positionAt("a", 2).getY(), 1e-9);
        Assertions.assertEquals(12.5, animation.positionAt("a", 1.5).getY(), 1e-9);
    }

    @Test
    public void testWaitsBeforeTheFirstAndAfterTheLastPoint() {
        animation.addPoint("short", seconds(1), meters(10));
        animation.addPoint("short", seconds(2), meters(5));
        animation.addPoint("long", seconds(0), meters(10));
        animation.addPoint("long", seconds(7), meters(0));

        Assertions.assertEquals(10, animation.positionAt("short", 0).getY(), 1e-9);
        Assertions.assertEquals(5, animation.positionAt("short", 6).getY(), 1e-9);
        Assertions.assertEquals(7, animation.end(), 1e-9);
    }

    @Test
    public void testAMeterIsEquallyLongInBothDirections() {
        animation.addPoint("a", seconds(0), meters(0), meters(0));
        animation.addPoint("a", seconds(1), meters(100), meters(10));

        for (int width : new int[] {300, 1000, 3000}) {
            SimpleAnimation.View view = animation.new View(width, 700);
            Assertions.assertEquals(view.x(5) - view.x(4), view.y(4) - view.y(5), 1e-9);
        }
    }

    @Test
    public void testAFlightThatIsHigherThanWideIsInTheMiddle() {
        animation.addPoint("a", seconds(0), meters(-10), meters(1000));
        animation.addPoint("a", seconds(1), meters(10), meters(0));

        SimpleAnimation.View high = animation.new View(1000, 700);
        Assertions.assertEquals(500, high.x(0), 1e-9);
        Assertions.assertEquals(7, high.metersAtX(high.x(7)), 1e-9);

        // This one fills the window from the left to the right
        animation.addPoint("b", seconds(0), meters(5000), meters(0));
        SimpleAnimation.View wide = animation.new View(1000, 700);
        Assertions.assertEquals(1000, wide.x(-10) + wide.x(5000), 1e-9);
        Assertions.assertTrue(wide.x(-10) < 100, "at the left: " + wide.x(-10));
    }

    @Test
    public void testNoMarksForSomethingThatStandsStill() {
        animation.addPoint("tower", seconds(0), meters(0), meters(50));
        animation.addPoint("tower", seconds(10), meters(0), meters(50));
        animation.addPoint("ball", seconds(0), meters(100), meters(100));
        animation.addPoint("ball", seconds(10), meters(100), meters(0));
        animation.setPicture("tower", seconds(0), new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), meters(1));

        BufferedImage image = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), 1000, 700, 10);
        SimpleAnimation.View view = animation.new View(1000, 700);
        Point2D tower = view.pixel(0, animation.positionAt("tower", 0));
        Point2D ball = view.pixel(1, animation.positionAt("ball", 4));
        Assertions.assertFalse(colorful(image, tower), "the see-through tower has no mark around it");
        Assertions.assertTrue(colorful(image, ball), "the ball has a mark every second");
    }

    /// Is there anything near this place that is not white or grey?
    private static boolean colorful(BufferedImage image, Point2D middle) {
        for (int x = (int) middle.getX() - 8; x <= middle.getX() + 8; x++) {
            for (int y = (int) middle.getY() - 8; y <= middle.getY() + 8; y++) {
                Color color = new Color(image.getRGB(x, y));
                if (Math.abs(color.getRed() - color.getBlue()) > 30 || Math.abs(color.getRed() - color.getGreen()) > 30) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    public void testBallsThatOnlyFallAreNextToEachOther() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("b", seconds(0), meters(10));

        SimpleAnimation.View view = animation.new View(1000, 700);
        Point2D position = new Point2D.Double(0, 10);
        Assertions.assertTrue(view.pixel(1, position).getX() - view.pixel(0, position).getX() > 100);
        Assertions.assertEquals(view.pixel(0, position).getY(), view.pixel(1, position).getY(), 1e-9);
    }

    @Test
    public void testDrawsTheBallWhereItIs() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        SimpleAnimation.View view = animation.new View(1000, 700);
        int color = SimpleChart.COLORS[0].getRGB();

        for (double time : new double[] {0, 3.3, 10}) {
            BufferedImage image = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
            animation.draw(image.createGraphics(), 1000, 700, time);
            for (double other : new double[] {0, 3.3, 10}) {
                // Half a ball to the right of the middle, because the old places have a small mark
                Point2D place = view.pixel(0, animation.positionAt("a", other));
                boolean ballIsHere = image.getRGB((int) place.getX() + 8, (int) place.getY()) == color;
                Assertions.assertEquals(time == other, ballIsHere, "at " + time + " s, at the place of " + other + " s");
            }
        }
    }

    @Test
    public void testDrawsOnlyThePathThatTheBallHasGone() {
        animation.addPoint("a", seconds(0), meters(0), meters(10));
        animation.addPoint("a", seconds(10), meters(10), meters(0));
        SimpleAnimation.View view = animation.new View(1000, 700);
        BufferedImage image = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), 1000, 700, 5);

        // Between two marks, and between two lines of the grid
        Point2D gone = view.pixel(0, animation.positionAt("a", 2.5));
        Point2D toGo = view.pixel(0, animation.positionAt("a", 7.5));
        Assertions.assertNotEquals(Color.WHITE.getRGB(), image.getRGB((int) gone.getX(), (int) gone.getY()));
        Assertions.assertEquals(Color.WHITE.getRGB(), image.getRGB((int) toGo.getX(), (int) toGo.getY()));
    }

    @Test
    public void testOnePointAndNoHeight() {
        animation.addPoint("a", seconds(0), meters(0));

        BufferedImage image = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
        Assertions.assertDoesNotThrow(() -> animation.draw(image.createGraphics(), 400, 300, 0));
    }

    @Test
    public void testSidewaysButNeverAwayFromTheStart() {
        // Each distance is 0 m, so there is nothing to put below the animation. This used to make it hang.
        animation.addPoint("a", seconds(0), meters(0), meters(10));
        animation.addPoint("a", seconds(1), meters(0), meters(0));

        BufferedImage image = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
        Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10),
                () -> animation.draw(image.createGraphics(), 400, 300, 0.5));
    }

    @Test
    public void testADivisionByZeroIsRefused() {
        for (double wrong : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            IllegalArgumentException refusal = Assertions.assertThrows(IllegalArgumentException.class,
                    () -> animation.addPoint("a", seconds(0), meters(wrong)));
            Assertions.assertTrue(refusal.getMessage().endsWith("Is there a division by 0 in your program?"),
                    refusal.getMessage());
            Assertions.assertThrows(IllegalArgumentException.class, () -> animation.addPoint("a", seconds(wrong), meters(1)));
            Assertions.assertThrows(IllegalArgumentException.class,
                    () -> animation.addPoint("a", seconds(0), meters(wrong), meters(1)));
        }
        Assertions.assertThrows(IllegalStateException.class, animation::show, "nothing was added");
    }

    @Test
    public void testPace() {
        animation.addPoint("a", seconds(0), meters(100));
        animation.addPoint("a", seconds(30), meters(0));
        long twoSeconds = 2_000_000_000L;

        Assertions.assertEquals(2, animation.secondsAfter(twoSeconds), 1e-9);
        animation.setPace(10);
        Assertions.assertEquals(20, animation.secondsAfter(twoSeconds), 1e-9);
        Assertions.assertEquals(30, animation.secondsAfter(2 * twoSeconds), 1e-9, "it stops at the end");
        animation.setPace(0.1);
        Assertions.assertEquals(0.2, animation.secondsAfter(twoSeconds), 1e-9);

        for (double wrong : new double[] {0, -1, Double.NaN}) {
            Assertions.assertThrows(IllegalArgumentException.class, () -> animation.setPace(wrong));
        }
    }

    @Test
    public void testThePaceIsInThePicture() {
        animation.addPoint("a", seconds(0), meters(100));
        animation.addPoint("a", seconds(30), meters(0));
        BufferedImage normal = picture();
        animation.setPace(2);
        BufferedImage fast = picture();
        animation.setPace(0.5);
        BufferedImage slow = picture();

        Assertions.assertFalse(sameImage(normal, fast));
        Assertions.assertFalse(sameImage(normal, slow));
        Assertions.assertFalse(sameImage(fast, slow));
    }

    @Test
    public void testNiceSteps() {
        Assertions.assertEquals(0.5, SimpleAnimation.niceStep(6.6, 15), 1e-9);
        Assertions.assertEquals(5, SimpleAnimation.niceStep(34.8, 8), 1e-9);
        Assertions.assertEquals(200, SimpleAnimation.niceStep(1000, 8), 1e-9);
        Assertions.assertEquals(0.01, SimpleAnimation.niceStep(0.066, 8), 1e-9);
    }

    @Test
    public void testTimeCannotGoBack() {
        animation.addPoint("a", seconds(2), meters(1));
        animation.addPoint("b", seconds(0), meters(1));

        Assertions.assertThrows(IllegalArgumentException.class, () -> animation.addPoint("a", seconds(1), meters(1)));
    }

    @Test
    public void testSidewaysOrNot() {
        animation.addPoint("a", seconds(0), meters(1));

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> animation.addPoint("b", seconds(0), meters(1), meters(1)));
    }

    @Test
    public void testNothingToShow() {
        Assertions.assertThrows(IllegalStateException.class, animation::show);
    }

    @Test
    public void testPlaysOnceAndStopsAtTheEnd() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        SimpleAnimation.Player player = waitingPlayer();

        player.play();
        player.next(player.start + 4_000_000_000L);
        Assertions.assertEquals(4, player.seconds, 1e-9);
        Assertions.assertTrue(player.timer.isRunning());
        player.next(player.start + 60_000_000_000L);
        Assertions.assertEquals(10, player.seconds, 1e-9);
        Assertions.assertFalse(player.timer.isRunning(), "it stops at the end");
    }

    @Test
    public void testAgainAndClose() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        SimpleAnimation.Player player = waitingPlayer();
        JPanel inside = animation.inside(player);

        Assertions.assertSame(player, inside.getComponent(0));
        JButton again = (JButton) ((JPanel) inside.getComponent(1)).getComponent(0);
        Assertions.assertEquals("Again", again.getText());
        again.doClick(0);
        Assertions.assertTrue(player.timer.isRunning());
        player.removeNotify();
        Assertions.assertFalse(player.timer.isRunning(), "closing the window stops it");
    }

    @Test
    public void testNoZoomUnlessYouAllowIt() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        SimpleAnimation.Player player = waitingPlayer();
        JPanel buttons = (JPanel) animation.inside(player).getComponent(1);

        Assertions.assertEquals(1, buttons.getComponentCount());
        Assertions.assertEquals(0, player.getMouseWheelListeners().length);
    }

    @Test
    public void testZoomButtons() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        animation.allowZoom();
        SimpleAnimation.Player player = waitingPlayer();
        JPanel inside = animation.inside(player);
        JPanel buttons = (JPanel) inside.getComponent(1);

        Assertions.assertSame(player, inside.getComponent(0));
        Assertions.assertEquals("Again", ((JButton) buttons.getComponent(0)).getText());
        Assertions.assertEquals("Reset", ((JButton) buttons.getComponent(3)).getText());
        Assertions.assertEquals(1, player.getMouseWheelListeners().length);

        BufferedImage before = painted(player, 600, 400);
        ((JButton) buttons.getComponent(1)).doClick(0);
        Assertions.assertFalse(sameImage(before, painted(player, 600, 400)), "+ zooms in");
        ((JButton) buttons.getComponent(3)).doClick(0);
        Assertions.assertTrue(sameImage(before, painted(player, 600, 400)), "Reset shows it as it was");
    }

    @Test
    public void testZoomMakesAMeterLongerAndKeepsWhatIsUnderTheMouse() {
        animation.addPoint("a", seconds(0), meters(0), meters(10));
        animation.addPoint("a", seconds(1), meters(100), meters(0));
        SimpleAnimation.View before = animation.new View(1000, 700);
        double meter = before.x(5) - before.x(4);
        double distance = before.metersAtX(300);
        double height = before.metersAtY(200);
        double meters = before.metersAtY(0) - before.metersAtY(700);

        animation.panZoom.zoom(2, new Point2D.Double(300, 200));
        SimpleAnimation.View after = animation.new View(1000, 700);

        Assertions.assertEquals(2 * meter, after.x(5) - after.x(4), 1e-9);
        Assertions.assertEquals(2 * meter, after.y(4) - after.y(5), 1e-9);
        Assertions.assertEquals(distance, after.metersAtX(300), 1e-9);
        Assertions.assertEquals(height, after.metersAtY(200), 1e-9);
        Assertions.assertEquals(meters / 2, after.metersAtY(0) - after.metersAtY(700), 1e-9, "you see half as many meters");
    }

    @Test
    public void testZoomedInFarTheGridStillHasLines() {
        animation.addPoint("a", seconds(0), meters(0), meters(1000));
        animation.addPoint("a", seconds(1), meters(1000), meters(0));
        animation.panZoom.zoom(PanZoom.MOST_ZOOM, new Point2D.Double(300, 200));

        BufferedImage image = new BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB);
        Assertions.assertDoesNotThrow(() -> animation.draw(image.createGraphics(), 600, 400, 0.5));
        long grid = 0;
        // Below the clock and above the names
        for (int y = 70; y < 330; y++) {
            Color color = new Color(image.getRGB(300, y));
            boolean gray = color.getRed() == color.getGreen() && color.getGreen() == color.getBlue() && color.getRed() < 255;
            grid += gray ? 1 : 0;
        }
        Assertions.assertTrue(grid > 0, "lines with heights, also between two lines of the whole picture");
    }

    @Test
    public void testAPictureInsteadOfTheBall() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        animation.setPicture("a", block(Color.RED, 10, 20), new Length(2, Length.Unit.m));
        SimpleAnimation.View view = animation.new View(1000, 700);
        BufferedImage image = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), 1000, 700, 5);

        // A meter is 56 pixels, so the picture is 112 pixels wide and 224 high, with the ball at the middle of its bottom
        Point2D ball = view.pixel(0, animation.positionAt("a", 5));
        int red = Color.RED.getRGB();
        Assertions.assertEquals(112, animation.pictureWidth(view, animation.pictureAt("a", 5)), 1e-9);
        Assertions.assertEquals(red, image.getRGB((int) ball.getX(), (int) ball.getY() - 3));
        Assertions.assertEquals(red, image.getRGB((int) ball.getX() - 53, (int) ball.getY() - 220));
        Assertions.assertEquals(red, image.getRGB((int) ball.getX() + 53, (int) ball.getY() - 3));
        Assertions.assertNotEquals(red, image.getRGB((int) ball.getX() + 60, (int) ball.getY() - 3), "not wider");
        Assertions.assertNotEquals(red, image.getRGB((int) ball.getX(), (int) ball.getY() + 3), "nothing below the ball");
        Assertions.assertNotEquals(SimpleChart.COLORS[0].getRGB(), image.getRGB((int) ball.getX(), (int) ball.getY() - 3),
                "no dot");

        animation.panZoom.zoom(2, new Point2D.Double(500, 350));
        Assertions.assertEquals(224, animation.pictureWidth(view, animation.pictureAt("a", 5)), 1e-9, "it grows when you zoom");
    }

    @Test
    public void testATinyPictureCanStillBeSeen() {
        animation.addPoint("a", seconds(0), new Length(1, Length.Unit.km));
        animation.setPicture("a", block(Color.RED, 10, 10), new Length(1, Length.Unit.cm));
        SimpleAnimation.View view = animation.new View(1000, 700);
        Assertions.assertEquals(SimpleAnimation.LEAST_PICTURE_PIXELS,
                animation.pictureWidth(view, animation.pictureAt("a", 0)), 1e-9);
    }

    @Test
    public void testATallPictureIsAtLeast64PixelsHigh() {
        animation.addPoint("a", seconds(0), new Length(1, Length.Unit.km));
        animation.setPicture("a", block(Color.RED, 10, 80), new Length(1, Length.Unit.cm));
        SimpleAnimation.View view = animation.new View(1000, 700);
        Assertions.assertEquals(8, animation.pictureWidth(view, animation.pictureAt("a", 0)), 1e-9,
                "a rocket is a thin line from far away, and not 512 pixels high");
    }

    @Test
    public void testAFlameBelowTheBall() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        // A rocket of 2 m wide, 3 m high, with a flame of 1 m below it
        BufferedImage rocket = block(Color.RED, 20, 40);
        animation.setPicture("a", seconds(0), rocket, meters(2), meters(1));
        SimpleAnimation.View view = animation.new View(1000, 700);
        BufferedImage image = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), 1000, 700, 5);

        // A meter is 56 pixels, so the picture goes from 56 pixels below the ball to 168 above it
        Point2D ball = view.pixel(0, animation.positionAt("a", 5));
        int red = Color.RED.getRGB();
        Assertions.assertEquals(red, image.getRGB((int) ball.getX(), (int) ball.getY() + 53));
        Assertions.assertNotEquals(red, image.getRGB((int) ball.getX(), (int) ball.getY() + 59));
        Assertions.assertEquals(red, image.getRGB((int) ball.getX(), (int) ball.getY() - 165));
        Assertions.assertNotEquals(red, image.getRGB((int) ball.getX(), (int) ball.getY() - 171));

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> animation.setPicture("a", seconds(1), rocket, meters(2), meters(-1)));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> animation.setPicture("a", seconds(1), rocket, meters(2), meters(Double.NaN)));
    }

    @Test
    public void testKilometersForLongDistances() {
        Assertions.assertEquals("20 km", SimpleAnimation.length(20_000, 5000));
        Assertions.assertEquals("1.5 km", SimpleAnimation.length(1500, 1000));
        Assertions.assertEquals("500 m", SimpleAnimation.length(500, 500));
        Assertions.assertEquals("0.2 m", SimpleAnimation.length(0.2, 0.1));
    }

    @Test
    public void testTheSkyGetsDarkHighUp() {
        Color ground = SimpleAnimation.skyColor(0);
        Color airliner = SimpleAnimation.skyColor(10_000);
        Color space = SimpleAnimation.skyColor(100_000);
        Assertions.assertEquals(255, ground.getAlpha(), "you see no stars by day");
        Assertions.assertEquals(255, airliner.getAlpha());
        Assertions.assertTrue(ground.getBlue() > airliner.getBlue() && airliner.getBlue() > space.getBlue());
        Assertions.assertTrue(ground.getRed() > 150, "light blue near the ground: " + ground);
        Assertions.assertTrue(airliner.getBlue() > airliner.getRed() + 40, "deep blue where planes fly: " + airliner);
        Assertions.assertTrue(space.getAlpha() < 20, "in space you see the stars: " + space);
        Color earth = SimpleAnimation.skyColor(-1);
        Assertions.assertTrue(earth.getRed() > earth.getBlue(), "below the ground, sand and earth: " + earth);
    }

    @Test
    public void testTheSkyBelongsToAHeight() {
        animation.addPoint("rocket", seconds(0), meters(0), meters(100_000));
        animation.addPoint("rocket", seconds(10), meters(10_000), meters(0));
        animation.showSky();
        SimpleAnimation.View view = animation.new View(1000, 700);
        BufferedImage image = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), 1000, 700, 0);
        int ground = (int) view.y(0);
        Color low = new Color(image.getRGB(3, ground - 3));
        Color high = new Color(image.getRGB(3, (int) view.y(90_000)));
        Color below = new Color(image.getRGB(3, ground + 10));
        Assertions.assertTrue(low.getRed() > 150 && low.getBlue() > 200, "light blue just above the ground: " + low);
        Assertions.assertTrue(high.getRed() + high.getGreen() + high.getBlue() < 120, "dark high up: " + high);
        Assertions.assertEquals(SimpleAnimation.skyColor(-1).getRGB(), below.getRGB());

        // Zoomed in on the ground, all of it is light blue, and the stars are gone
        animation.panZoom.zoom(1000, new Point2D.Double(view.x(10_000), ground));
        BufferedImage zoomed = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(zoomed.createGraphics(), 1000, 700, 10);
        Assertions.assertTrue(new Color(zoomed.getRGB(3, 3)).getRed() > 150, "light blue at the top");
    }

    @Test
    public void testTheLastBackgroundWins() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.showSky();
        animation.showStars();
        BufferedImage image = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), 1000, 700, 0);
        Assertions.assertEquals(Starfield.draw(1000, 700).getRGB(1, 1), image.getRGB(1, 1), "only the stars");
    }

    @Test
    public void testAnotherPictureFromATime() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        BufferedImage flying = block(Color.RED, 10, 10);
        BufferedImage landed = block(Color.BLUE, 10, 10);
        animation.setPicture("a", seconds(2), flying, meters(1));
        animation.setPicture("a", seconds(10), landed, meters(1));

        Assertions.assertNull(animation.pictureAt("a", 1.9), "a dot before the first picture");
        Assertions.assertSame(flying, animation.pictureAt("a", 2).image());
        Assertions.assertSame(flying, animation.pictureAt("a", 9.9).image());
        Assertions.assertSame(landed, animation.pictureAt("a", 10).image());

        animation.setPicture("a", block(Color.GREEN, 10, 10), meters(1));
        Assertions.assertNotNull(animation.pictureAt("a", 0), "without a time, from the start");
    }

    @Test
    public void testPictureMistakes() {
        animation.addPoint("a", seconds(0), meters(10));
        IllegalArgumentException missing = Assertions.assertThrows(IllegalArgumentException.class,
                () -> animation.setPicture("a", null, meters(1)));
        Assertions.assertEquals("There is no picture for a. If you read it from a file, is it a PNG, JPEG or GIF file?",
                missing.getMessage());
        Assertions.assertThrows(IllegalArgumentException.class, () -> animation.setPicture("a", block(Color.RED, 1, 1), meters(0)));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> animation.setPicture("a", seconds(Double.NaN), block(Color.RED, 1, 1), meters(1)));

        animation.setPicture("b", block(Color.RED, 1, 1), meters(1));
        IllegalStateException noBall = Assertions.assertThrows(IllegalStateException.class, animation::show);
        Assertions.assertEquals("There is a picture for b, but no ball with that name. Is it the same name as in addPoint?",
                noBall.getMessage());
    }

    /** A picture of one color. */
    private static BufferedImage block(Color color, int width, int height) {
        BufferedImage block = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = block.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, width, height);
        g.dispose();
        return block;
    }

    @Test
    public void testStarsAndMoonGroundOnlyIfYouAskForIt() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        BufferedImage stars = Starfield.draw(1000, 700);
        BufferedImage plain = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(plain.createGraphics(), 1000, 700, 0);
        Assertions.assertEquals(Color.WHITE.getRGB(), plain.getRGB(5, 5), "without showStars(), a white background");
        Assertions.assertTrue(sameAsTheStars(plain, stars, 700) < 0.01);

        animation.showStars();
        BufferedImage starry = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(starry.createGraphics(), 1000, 700, 0);
        int ground = (int) animation.new View(1000, 700).y(0);
        Assertions.assertTrue(sameAsTheStars(starry, stars, ground) > 0.9, "stars above the ground");
        Assertions.assertTrue(sameAsTheStars(starry, stars, 700) < 0.98, "and no stars below it");
        Color below = new Color(starry.getRGB(5, ground + 15));
        Assertions.assertTrue(below.getRed() > 30 && below.getRed() < 90, "grey ground below: " + below);
        Assertions.assertEquals(below.getRed(), below.getGreen(), 8, "grey, not green");

        // The ball is a little lighter, so you see it on the dark sky
        Color ball = animation.ballColor(0);
        Assertions.assertTrue(ball.getRed() + ball.getGreen() + ball.getBlue() > sum(SimpleChart.COLORS[0]));
        Point2D place = animation.new View(1000, 700).pixel(0, animation.positionAt("a", 0));
        Assertions.assertEquals(ball.getRGB(), starry.getRGB((int) place.getX() + 8, (int) place.getY()));

        animation.panZoom.zoom(3, new Point2D.Double(500, 350));
        animation.panZoom.pan(40, -30);
        BufferedImage zoomed = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB);
        animation.draw(zoomed.createGraphics(), 1000, 700, 0);
        int zoomedGround = (int) animation.new View(1000, 700).y(0);
        Assertions.assertTrue(zoomedGround > ground, "the ground moves with the zoom");
        Assertions.assertTrue(sameAsTheStars(zoomed, stars, zoomedGround) > 0.9, "the stars stand still");
        Assertions.assertSame(animation.starfield.image(1000, 700), animation.starfield.image(1000, 700), "drawn only once");
    }

    @Test
    public void testDarkButtonsBelowTheStars() {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        Color usual = ((JPanel) animation.inside(waitingPlayer()).getComponent(1)).getBackground();
        Assertions.assertNotEquals(PlanetaryAnimation.SPACE, usual);

        SimpleAnimation starry = new SimpleAnimation("stars");
        starry.addPoint("a", seconds(0), meters(10));
        starry.showStars();
        SimpleAnimation.Player player = starry.new Player();
        player.timer.setInitialDelay(3_600_000);
        Assertions.assertEquals(PlanetaryAnimation.SPACE, ((JPanel) starry.inside(player).getComponent(1)).getBackground());
    }

    /** Of the pixels above this row where the sky has a star, the part that the picture shows as it is. */
    private static double sameAsTheStars(BufferedImage picture, BufferedImage stars, int rows) {
        int space = PlanetaryAnimation.SPACE.getRGB();
        int lit = 0;
        int same = 0;
        for (int x = 0; x < stars.getWidth(); x++) {
            for (int y = 0; y < Math.min(rows, stars.getHeight()); y++) {
                if (stars.getRGB(x, y) != space) {
                    lit++;
                    same += picture.getRGB(x, y) == stars.getRGB(x, y) ? 1 : 0;
                }
            }
        }
        return (double) same / lit;
    }

    private static int sum(Color color) {
        return color.getRed() + color.getGreen() + color.getBlue();
    }

    @Test
    public void testThePlayerDrawsTheMomentItIsAt() {
        animation.addPoint("a", seconds(0), meters(0), meters(10));
        animation.addPoint("a", seconds(10), meters(10), meters(0));
        animation.setPace(0.5);
        SimpleAnimation.Player player = waitingPlayer();
        player.next(player.start + 6_000_000_000L);
        Assertions.assertEquals(3, player.seconds, 1e-9, "half as fast");

        BufferedImage expected = new BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB);
        animation.draw(expected.createGraphics(), 600, 400, 3);
        Assertions.assertTrue(sameImage(expected, painted(player, 600, 400)));
    }

    @Test
    public void testTheTimerMovesThePlayerOn() throws Exception {
        animation.addPoint("a", seconds(0), meters(10));
        animation.addPoint("a", seconds(10), meters(0));
        SimpleAnimation.Player player = animation.new Player();
        player.play();
        try {
            waitUntilItMoves(() -> player.seconds);
        } finally {
            player.timer.stop();
        }
    }

    /** The timer of a player moves it on, on the Swing thread. That takes only a moment. */
    static void waitUntilItMoves(DoubleSupplier seconds) throws Exception {
        long tooLate = System.currentTimeMillis() + 10_000;
        double[] now = new double[1];
        do {
            Thread.sleep(5);
            SwingUtilities.invokeAndWait(() -> now[0] = seconds.getAsDouble());
        } while (now[0] == 0 && System.currentTimeMillis() < tooLate);
        Assertions.assertTrue(now[0] > 0, "the timer moved it on");
    }

    private BufferedImage picture() {
        BufferedImage image = new BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), 600, 400, 3);
        return image;
    }

    /** A player that doesn't really start before the test is over, so only the test moves it on. */
    private SimpleAnimation.Player waitingPlayer() {
        SimpleAnimation.Player player = animation.new Player();
        player.timer.setInitialDelay(3_600_000);
        return player;
    }

    static BufferedImage painted(JComponent component, int width, int height) {
        component.setSize(width, height);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        component.print(graphics);
        graphics.dispose();
        return image;
    }

    static boolean sameImage(BufferedImage one, BufferedImage other) {
        for (int x = 0; x < one.getWidth(); x++) {
            for (int y = 0; y < one.getHeight(); y++) {
                if (one.getRGB(x, y) != other.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Duration seconds(double seconds) {
        return new Duration(seconds, Duration.Unit.s);
    }

    private static Length meters(double meters) {
        return new Length(meters, Length.Unit.m);
    }
}
