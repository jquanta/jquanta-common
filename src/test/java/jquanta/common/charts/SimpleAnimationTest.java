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
