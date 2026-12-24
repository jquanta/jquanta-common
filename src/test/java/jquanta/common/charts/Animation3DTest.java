package jquanta.common.charts;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.*;

import static org.junit.jupiter.api.Assertions.*;

public class Animation3DTest {

    private static final int WIDTH = 1000;
    private static final int HEIGHT = 700;
    private static final Color RED = new Color(0xFF0000);
    private static final Color GREEN = new Color(0x00FF00);

    private final Animation3D animation = new Animation3D("test");

    @Test
    public void testADivisionByZeroIsRefused() {
        Duration now = new Duration(0, Duration.Unit.s);
        for (double wrong : new double[] {Double.NaN, Double.NEGATIVE_INFINITY}) {
            for (Vector3.Col<Length> place : List.of(Vector3.Col.of(wrong, 0, 0, Length.Unit.m),
                    Vector3.Col.of(0, wrong, 0, Length.Unit.m), Vector3.Col.of(0, 0, wrong, Length.Unit.m))) {
                IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                        () -> animation.addPoint("a", now, place));
                assertTrue(refusal.getMessage().endsWith("Is there a division by 0 in your program?"), refusal.getMessage());
            }
            assertThrows(IllegalArgumentException.class, () -> animation.addPoint("a",
                    new Duration(wrong, Duration.Unit.s), Vector3.Col.of(0, 0, 0, Length.Unit.m)));
        }
    }

    @Test
    public void testBetweenTwoPoints() {
        animation.addPoint("a", seconds(1), km(10, 0, 2));
        animation.addPoint("a", seconds(3), km(20, -4, 4));

        assertEquals(new Animation3D.Place(10_000, 0, 2000), animation.positionAt("a", 0));
        assertEquals(new Animation3D.Place(15_000, -2000, 3000), animation.positionAt("a", 2));
        assertEquals(new Animation3D.Place(20_000, -4000, 4000), animation.positionAt("a", 9));
    }

    @Test
    public void testDirections() {
        cube();
        animation.turnCamera(degrees(0));

        // In front of the x-axis: y goes to the right, z goes up, and x comes towards you
        animation.lookFrom(degrees(0), degrees(0));
        assertTrue(pixel(0, 1, 0).getX() > pixel(0, 0, 0).getX());
        assertTrue(pixel(0, 0, 1).getY() < pixel(0, 0, 0).getY());
        assertTrue(near(1, 0, 0) > near(0, 0, 0));

        // A quarter around: now y comes towards you, and x goes to the left
        animation.lookFrom(degrees(90), degrees(0));
        assertTrue(near(0, 1, 0) > near(0, 0, 0));
        assertTrue(pixel(1, 0, 0).getX() < pixel(0, 0, 0).getX());

        // From above, z comes towards you
        animation.lookFrom(degrees(0), degrees(90));
        assertTrue(near(0, 0, 1) > near(0, 0, 0));
        assertEquals(0, pixel(0, 0, 1).distance(pixel(0, 0, 0)), 1e-9);
    }

    @Test
    public void testFarAwayIsSmaller() {
        cube();
        animation.turnCamera(degrees(0));
        animation.lookFrom(degrees(0), degrees(0));

        assertTrue(pixel(1, 0, 0).distance(pixel(1, 1, 0)) > pixel(0, 0, 0).distance(pixel(0, 1, 0)));
        assertTrue(pixel(0, 0, 0).distance(pixel(0, 1, 0)) > pixel(-1, 0, 0).distance(pixel(-1, 1, 0)));
    }

    @Test
    public void testEverythingIsAlwaysOnTheScreen() {
        cube();
        animation.setRadius("a", new Length(0.5, Length.Unit.km));

        for (int width : new int[] {300, 1000, 3000}) {
            for (int above = -90; above <= 90; above += 15) {
                for (int around = 0; around < 360; around += 15) {
                    animation.lookFrom(degrees(around), degrees(above));
                    Animation3D.View view = animation.new View(width, HEIGHT, 0);
                    for (int corner = 0; corner < 8; corner++) {
                        Animation3D.Dot dot = view.dot(corner(corner));
                        double radius = view.radius("a", dot);
                        assertTrue(dot.pixel().getX() >= radius && dot.pixel().getX() <= width - radius
                                && dot.pixel().getY() >= radius && dot.pixel().getY() <= HEIGHT - radius, dot + " " + radius);
                    }
                }
            }
        }
    }

    @Test
    public void testWhatIsInFrontHidesTheRest() {
        animation.addPoint("front", Duration.ZERO, km(10, 0, 0));
        animation.addPoint("back", Duration.ZERO, km(-10, 0, 0));
        animation.setRadius("front", new Length(3, Length.Unit.km));
        animation.setRadius("back", new Length(2, Length.Unit.km));
        animation.setColor("front", RED);
        animation.setColor("back", GREEN);

        animation.lookFrom(degrees(0), degrees(0));
        assertTrue(isMostly(RED));
        assertTrue(animation.new View(WIDTH, HEIGHT, 0).isHidden("back", 0));
        assertFalse(animation.new View(WIDTH, HEIGHT, 0).isHidden("front", 0));

        animation.lookFrom(degrees(180), degrees(0));
        assertTrue(isMostly(GREEN));
    }

    @Test
    public void testAnOldTailIsNotADarkLineInFrontOfABody() {
        animation.addPoint("planet", Duration.ZERO, km(0, 0, 0));
        animation.setRadius("planet", new Length(5, Length.Unit.km));
        animation.setColor("planet", Color.WHITE);
        animation.lookFrom(degrees(0), degrees(0));
        animation.turnCamera(degrees(0));
        // It goes by in front of the planet, and is far away at the end
        animation.addPoint("moon", seconds(0), km(6, -1, 0));
        animation.addPoint("moon", seconds(2), km(6, 1, 0));
        animation.addPoint("moon", seconds(100), km(6, 9, 0));
        animation.setColor("moon", Color.WHITE);
        Point2D crossing = pixel(6, 0, 0);

        animation.setTail(seconds(1));
        Color without = colorAt(crossing, 100);
        animation.setTail(seconds(100));
        assertTrue(colorAt(crossing, 100).getRed() >= without.getRed(), "a white line doesn't make it darker");
    }

    @Test
    public void testTheCameraGoesAround() {
        cube();
        animation.addPoint("a", seconds(10), km(1, 1, 1));
        animation.lookFrom(degrees(0), degrees(0));
        animation.turnCamera(degrees(90));
        Animation3D.Place place = new Animation3D.Place(1000, 0, 0);

        Animation3D.Dot start = animation.new View(WIDTH, HEIGHT, 0).dot(place);
        Animation3D.Dot end = animation.new View(WIDTH, HEIGHT, 10).dot(place);
        assertEquals(1000, start.near(), 1e-9);
        assertEquals(0, end.near(), 1e-9);
    }

    @Test
    public void testDragging() {
        cube();
        animation.turnCamera(degrees(0));
        animation.lookFrom(degrees(0), degrees(0));
        double before = pixel(1, 0, 0).getX();
        animation.drag(50, 0);
        assertTrue(pixel(1, 0, 0).getX() > before, "what is in front goes along with the mouse");

        double high = pixel(1, 0, 0).getY();
        animation.drag(0, 50);
        assertTrue(pixel(1, 0, 0).getY() > high);
        animation.drag(0, 100_000);
        assertEquals(0, pixel(0, 0, 1).distance(pixel(0, 0, 0)), 1e-9, "not further than straight above");
    }

    @Test
    public void testTheMapIsTheRightWayAround() {
        BufferedImage map = Animation3D.earthMap();
        // The desert in Libya, and the ocean at the same latitude to the west of Africa: so the map is not mirrored
        assertTrue(isLand(map, 27, 20));
        assertFalse(isLand(map, 27, -20));
        // Kansas, and the Pacific Ocean just as far to the south: so the map is not upside down
        assertTrue(isLand(map, 39, -98));
        assertFalse(isLand(map, -39, -98));
    }

    @Test
    public void testYouSeeThePlaceOnTheMapThatIsInFront() {
        animation.addPoint("Earth", Duration.ZERO, km(0, 0, 0));
        animation.setRadius("Earth", new Length(6371, Length.Unit.km));
        animation.setMap("Earth", Animation3D.earthMap());
        animation.turnCamera(degrees(0));
        // A bit below the middle, where the name isn't
        Point2D inFront = new Point2D.Double(WIDTH / 2.0, HEIGHT / 2.0 + 40);

        animation.lookFrom(degrees(20), degrees(27));
        assertTrue(isLand(colorAt(inFront, 0)), "Libya is in front");
        animation.lookFrom(degrees(-20), degrees(27));
        assertFalse(isLand(colorAt(inFront, 0)), "the ocean is in front");

        // The Earth turns to the east. A quarter of a day later, Libya has gone a quarter of a round further
        animation.addPoint("Earth", new Duration(6, Duration.Unit.h), km(0, 0, 0));
        animation.setDayLength("Earth", new Duration(24, Duration.Unit.h));
        animation.lookFrom(degrees(110), degrees(27));
        assertTrue(isLand(colorAt(inFront, 6 * 3600)), "Libya is in front again");
        animation.lookFrom(degrees(-70), degrees(27));
        assertFalse(isLand(colorAt(inFront, 6 * 3600)), "and not on the other side");
    }

    private static boolean isLand(BufferedImage map, double latitude, double longitude) {
        return isLand(new Color(Animation3D.mapColor(map, Math.toRadians(latitude), Math.toRadians(longitude))));
    }

    /** The sea is blue, and land is green, brown or yellow. */
    private static boolean isLand(Color color) {
        return color.getRed() > color.getBlue();
    }

    @Test
    public void testZoomAndMove() {
        cube();
        animation.turnCamera(degrees(0));
        double apart = pixel(0, 1, 0).distance(pixel(0, 0, 0));
        Point2D middle = pixel(0, 0, 0);

        animation.zoom(2);
        assertEquals(2 * apart, pixel(0, 1, 0).distance(pixel(0, 0, 0)), 1e-9, "twice as large");
        assertEquals(0, pixel(0, 0, 0).distance(middle), 1e-9, "the middle stays in the middle");

        animation.pan(30, -20);
        assertEquals(middle.getX() + 30, pixel(0, 0, 0).getX(), 1e-9);
        assertEquals(middle.getY() - 20, pixel(0, 0, 0).getY(), 1e-9);
        animation.zoom(0.5);
        assertEquals(middle.getX() + 15, pixel(0, 0, 0).getX(), 1e-9, "what is in the middle of the window stays there");

        animation.zoom(1e-9);
        assertTrue(pixel(0, 1, 0).distance(pixel(0, 0, 0)) > 0.1 * apart, "not endlessly small");
    }

    @Test
    public void testMistakes() {
        assertThrows(IllegalStateException.class, animation::show);
        assertThrows(IllegalArgumentException.class, () -> animation.setMap("a", new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB)));
        assertThrows(IllegalArgumentException.class, () -> animation.setDayLength("a", Duration.ZERO));
        animation.addPoint("a", seconds(2), km(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> animation.addPoint("a", seconds(1), km(0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> animation.setRadius("a", Length.ZERO));
        assertThrows(IllegalArgumentException.class, () -> animation.setTail(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> animation.setPlayingTime(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> animation.addLine(List.of(km(0, 0, 0))));
    }

    @Test
    public void testPlayer() {
        animation.addPoint("a", seconds(0), km(0, 0, 0));
        animation.addPoint("a", seconds(100), km(1, 0, 0));
        animation.setPlayingTime(seconds(10));
        Animation3D.Player player = waitingPlayer();
        JPanel inside = animation.inside(player);

        JButton again = (JButton) ((JPanel) inside.getComponent(1)).getComponent(0);
        assertEquals("Again", again.getText());
        again.doClick(0);
        player.next(player.start + 4_000_000_000L);
        assertEquals(40, player.seconds, 1e-9);
        assertTrue(player.timer.isRunning());
        player.next(player.start + 20_000_000_000L);
        assertEquals(100, player.seconds, 1e-9);
        assertFalse(player.timer.isRunning(), "it stops at the end");
        again.doClick(0);
        player.removeNotify();
        assertFalse(player.timer.isRunning(), "closing the window stops it");

        BufferedImage expected = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(expected.createGraphics(), WIDTH, HEIGHT, 100);
        assertTrue(SimpleAnimationTest.sameImage(expected, SimpleAnimationTest.painted(player, WIDTH, HEIGHT)));
    }

    @Test
    public void testZoomKeysAndButtons() {
        cube();
        animation.turnCamera(degrees(0));
        Animation3D.Player player = waitingPlayer();
        JPanel buttons = (JPanel) animation.inside(player).getComponent(1);
        assertEquals(List.of("Again", "+", "\u2212", "Reset"),
                java.util.Arrays.stream(buttons.getComponents()).map(button -> ((JButton) button).getText()).toList());
        animation.drag(40, 0);
        double apart = pixel(0, 1, 0).distance(pixel(0, 0, 0));
        Point2D middle = pixel(0, 0, 0);
        Point2D turned = pixel(1, 0, 0);

        ((JButton) buttons.getComponent(1)).doClick(0);
        assertEquals(PanZoom.ZOOM_PER_KEY * apart, pixel(0, 1, 0).distance(pixel(0, 0, 0)), 1e-9);
        PanZoomTest.press(player, KeyStroke.getKeyStroke('-'));
        assertEquals(apart, pixel(0, 1, 0).distance(pixel(0, 0, 0)), 1e-9);
        PanZoomTest.press(player, KeyStroke.getKeyStroke("LEFT"));
        assertEquals(middle.getX() + PanZoom.PIXELS_PER_KEY, pixel(0, 0, 0).getX(), 1e-9);
        animation.zoom(3);
        animation.pan(10, 5);

        ((JButton) buttons.getComponent(3)).doClick(0);
        assertEquals(0, pixel(0, 0, 0).distance(middle), 1e-9, "Reset puts it back in the middle");
        assertEquals(apart, pixel(0, 1, 0).distance(pixel(0, 0, 0)), 1e-9);
        assertEquals(0, pixel(1, 0, 0).distance(turned), 1e-9, "but it stays turned the way you turned it");
    }

    @Test
    public void testTheMouse() {
        cube();
        animation.turnCamera(degrees(0));
        animation.lookFrom(degrees(0), degrees(0));
        Animation3D.Player player = waitingPlayer();

        // Dragging turns the picture, just like drag()
        double before = pixel(1, 0, 0).getX();
        mouse(player, MouseEvent.MOUSE_PRESSED, 100, 100, 0);
        mouse(player, MouseEvent.MOUSE_DRAGGED, 150, 100, InputEvent.BUTTON1_DOWN_MASK);
        assertTrue(pixel(1, 0, 0).getX() > before, "what is in front goes along with the mouse");

        // With shift, or with the right button, it moves the picture
        Point2D middle = pixel(0, 0, 0);
        mouse(player, MouseEvent.MOUSE_DRAGGED, 180, 80, InputEvent.BUTTON1_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
        assertEquals(middle.getX() + 30, pixel(0, 0, 0).getX(), 1e-9);
        assertEquals(middle.getY() - 20, pixel(0, 0, 0).getY(), 1e-9);
        mouse(player, MouseEvent.MOUSE_DRAGGED, 190, 80, InputEvent.BUTTON3_DOWN_MASK);
        assertEquals(middle.getX() + 40, pixel(0, 0, 0).getX(), 1e-9);

        // The wheel away from you zooms in
        double apart = pixel(0, 1, 0).distance(pixel(0, 0, 0));
        player.dispatchEvent(new MouseWheelEvent(player, MouseEvent.MOUSE_WHEEL, 0, 0, 500, 350, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -1));
        assertTrue(pixel(0, 1, 0).distance(pixel(0, 0, 0)) > apart);
    }

    @Test
    public void testLines() {
        cube();
        animation.turnCamera(degrees(0));
        animation.lookFrom(degrees(0), degrees(0));
        Point2D middle = pixel(0, 0, 0);
        Color without = colorAt(middle, 0);

        animation.addLine(List.of(km(0, -1, 0), km(0, 1, 0)));
        assertNotEquals(without, colorAt(middle, 0), "a line through the middle");
        animation.addLine(List.of(km(0, 0, -1), km(0, 0, 1)), RED);
        Color red = colorAt(pixel(0, 0, 0.5), 0);
        assertTrue(red.getRed() > 2 * red.getGreen() && red.getRed() > 2 * red.getBlue(), "a line in your own color: " + red);
    }

    @Test
    public void testTheTimerMovesThePlayerOn() throws Exception {
        animation.addPoint("a", seconds(0), km(0, 0, 0));
        animation.addPoint("a", seconds(100), km(1, 0, 0));
        Animation3D.Player player = animation.new Player();
        player.play();
        try {
            SimpleAnimationTest.waitUntilItMoves(() -> player.seconds);
        } finally {
            player.timer.stop();
        }
    }

    @Test
    public void testNoMapOnADot() {
        animation.addPoint("Earth", Duration.ZERO, km(0, 0, 0));
        animation.addPoint("Moon", Duration.ZERO, km(384_400, 0, 0));
        Point2D earth = pixel(0, 0, 0);
        Color without = colorAt(earth, 0);
        animation.setMap("Earth", Animation3D.earthMap());
        assertEquals(without, colorAt(earth, 0), "without a radius, the Earth is too small for its map");
    }

    @Test
    public void testOneBodyInOnePlace() {
        animation.addPoint("a", Duration.ZERO, km(5, 5, 5));
        assertEquals(new Point2D.Double(WIDTH / 2.0, HEIGHT / 2.0), pixel(5, 5, 5), "in the middle");
        assertNotEquals(colorAt(new Point2D.Double(10, 10), 0), colorAt(pixel(5, 5, 5), 0));
    }

    /** A player that doesn't really start before the test is over, so only the test moves it on. */
    private Animation3D.Player waitingPlayer() {
        Animation3D.Player player = animation.new Player();
        player.timer.setInitialDelay(3_600_000);
        player.setSize(WIDTH, HEIGHT);
        return player;
    }

    private static void mouse(Component component, int what, int x, int y, int buttonsAndKeys) {
        component.dispatchEvent(new MouseEvent(component, what, 0, buttonsAndKeys, x, y, 1, false));
    }

    /** One body that visits the 8 corners of a cube, all at the same time. */
    private void cube() {
        for (int corner = 0; corner < 8; corner++) {
            Animation3D.Place place = corner(corner);
            animation.addPoint("a", Duration.ZERO, Vector3.Col.of(place.x(), place.y(), place.z(), Length.Unit.m));
        }
    }

    private static Animation3D.Place corner(int number) {
        return new Animation3D.Place((number & 1) * 2000 - 1000, (number & 2) * 1000 - 1000, (number & 4) * 500 - 1000);
    }

    private Point2D pixel(double x, double y, double z) {
        return animation.new View(WIDTH, HEIGHT, 0).dot(new Animation3D.Place(1000 * x, 1000 * y, 1000 * z)).pixel();
    }

    private double near(double x, double y, double z) {
        return animation.new View(WIDTH, HEIGHT, 0).dot(new Animation3D.Place(1000 * x, 1000 * y, 1000 * z)).near();
    }

    private boolean isMostly(Color color) {
        Color seen = colorAt(new Point2D.Double(WIDTH / 2.0, HEIGHT / 2.0), 0);
        return color.equals(RED) ? seen.getRed() > seen.getGreen() + 50 : seen.getGreen() > seen.getRed() + 50;
    }

    private Color colorAt(Point2D pixel, double seconds) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        animation.draw(image.createGraphics(), WIDTH, HEIGHT, seconds);
        return new Color(image.getRGB((int) pixel.getX(), (int) pixel.getY()));
    }

    private static Duration seconds(double seconds) {
        return new Duration(seconds, Duration.Unit.s);
    }

    private static Vector3.Col<Length> km(double x, double y, double z) {
        return Vector3.Col.of(x, y, z, Length.Unit.km);
    }

    private static Angle degrees(double degrees) {
        return new Angle(degrees, Angle.Unit.deg);
    }
}
