package jquanta.common.charts;

import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

import static org.junit.jupiter.api.Assertions.*;

public class StageTest {

    /** A scene that only remembers what the stage asked. */
    private static class Counter implements Stage.Scene {

        int restarts;
        double seconds = -1;
        double end = 10;
        RuntimeException problem;

        @Override
        public void restart() {
            restarts++;
        }

        @Override
        public void advance(double moment) {
            if (problem != null) {
                throw problem;
            }
            seconds = moment;
        }

        @Override
        public double end() {
            return end;
        }

        @Override
        public void draw(Graphics2D g, int width, int height) {
            Stage.begin(g, width, height);
            g.setColor(Color.BLUE);
            g.fillRect(0, 0, 10, 10);
        }
    }

    private final Counter scene = new Counter();

    @Test
    public void testPlaysAtItsPaceAndStopsAtTheEnd() {
        Stage stage = waitingStage(scene, 2);
        stage.play();
        assertEquals(1, scene.restarts);
        assertEquals(0, scene.seconds);

        stage.next(stage.start + 3_000_000_000L);
        assertEquals(6, stage.seconds, 1e-9, "twice as fast");
        assertEquals(6, scene.seconds, 1e-9);
        assertTrue(stage.timer.isRunning());
        stage.next(stage.start + 60_000_000_000L);
        assertEquals(10, stage.seconds, 1e-9);
        assertFalse(stage.timer.isRunning(), "it stops at the end");
    }

    @Test
    public void testPauseAndGoOn() {
        Stage stage = waitingStage(scene, 1);
        stage.play();
        stage.next(stage.start + 4_000_000_000L);
        stage.pauseOrGoOn();
        assertFalse(stage.timer.isRunning());
        assertEquals("Go on", stage.pause.getText());

        stage.pauseOrGoOn();
        assertTrue(stage.timer.isRunning());
        assertEquals("Pause", stage.pause.getText());
        stage.next(stage.start + 1_000_000_000L);
        assertEquals(5, stage.seconds, 1e-9, "it goes on where it was");
        stage.timer.stop();
    }

    @Test
    public void testAnAnimationWithoutEndGoesOn() {
        scene.end = Double.POSITIVE_INFINITY;
        Stage stage = waitingStage(scene, 1);
        stage.play();
        stage.next(stage.start + 3_600_000_000_000L);
        assertEquals(3600, stage.seconds, 1e-6);
        assertTrue(stage.timer.isRunning());
        stage.removeNotify();
        assertFalse(stage.timer.isRunning(), "closing the window stops it");
    }

    @Test
    public void testAProblemInYourProgramStopsItAndIsShown() {
        Stage stage = waitingStage(scene, 1);
        stage.play();
        scene.problem = new IllegalArgumentException("Is there a division by 0 in your program?");
        stage.next(stage.start + 1_000_000_000L);
        assertFalse(stage.timer.isRunning());
        assertEquals("Is there a division by 0 in your program?", stage.problem);
        BufferedImage image = SimpleAnimationTest.painted(stage, 600, 400);
        boolean red = false;
        for (int x = 0; x < 600 && !red; x++) {
            red = image.getRGB(x, 200 - 28) == new Color(0xB00020).getRGB();
        }
        assertTrue(red, "a red box with the message");

        stage.pauseOrGoOn();
        assertFalse(stage.timer.isRunning(), "it doesn't go on after a problem");
        scene.problem = null;
        stage.play();
        assertNull(stage.problem, "Again starts without the problem");
        stage.timer.stop();
    }

    @Test
    public void testTheWindowHasButtonsAndSliders() {
        Stage stage = waitingStage(scene, 1);
        List<Slider> sliders = List.of(new Slider("a", 0, 1, 0.5, ""), new Slider("b", 0, 10, 2, "Hz"));
        JPanel inside = stage.inside(sliders);
        assertSame(stage, inside.getComponent(0));
        JPanel bottom = (JPanel) inside.getComponent(1);
        assertEquals(4, bottom.getComponentCount());
        JButton again = (JButton) bottom.getComponent(0);
        assertEquals("Again", again.getText());
        assertSame(stage.pause, bottom.getComponent(1));
        again.doClick(0);
        assertEquals(1, scene.restarts);
        assertTrue(stage.timer.isRunning());
        stage.timer.stop();
        assertEquals(Color.BLUE.getRGB(), SimpleAnimationTest.painted(stage, 100, 100).getRGB(5, 5));
    }

    @Test
    public void testTheClockFitsTheTime() {
        assertEquals("0 s", Stage.clock(0));
        assertEquals("2.0 fs", Stage.clock(2e-15));
        assertEquals("3.0 ps", Stage.clock(3e-12));
        assertEquals("4.5 ns", Stage.clock(4.5e-9));
        assertEquals("12.0 µs", Stage.clock(12e-6));
        assertEquals("250.0 ms", Stage.clock(0.25));
        assertEquals("12.50 s", Stage.clock(12.5));
        assertEquals("4 min 05 s", Stage.clock(245));
        assertEquals("3 h 20 min", Stage.clock(3 * 3600 + 20 * 60));
        assertEquals("12.5 days", Stage.clock(12.5 * 86400));
        assertEquals("4.0 years", Stage.clock(4 * 365.25 * 86400));
    }

    @Test
    public void testPaceAndNumbers() {
        assertEquals("real time", Stage.pace(1));
        assertEquals("10 times as fast", Stage.pace(10));
        assertEquals("200 times as slow", Stage.pace(0.005));
        assertEquals("0.25", Stage.number(0.25));
        assertEquals("440", Stage.number(440));
        assertEquals("6.67E-11", Stage.number(6.674e-11));
        assertEquals("1.23E+7", Stage.number(12_345_678));
    }

    @Test
    public void testLengthsGetAUnitThatFits() {
        assertEquals("65 cm", Stage.LengthScale.of(0.65).text(0.65));
        assertEquals("0.5 m", Stage.LengthScale.of(2).text(0.5));
        assertEquals("120 km", Stage.LengthScale.of(500e3).text(120e3));
        assertEquals("2 mm", Stage.LengthScale.of(0.005).text(0.002));
        assertEquals("500 nm", Stage.LengthScale.of(700e-9).text(500e-9));
        assertEquals("3 µm", Stage.LengthScale.of(5e-6).text(3e-6));
        assertEquals("50 pm", Stage.LengthScale.of(1e-10).text(5e-11));
    }

    @Test
    public void testColorsGoAround() {
        assertEquals(SimpleChart.COLORS[0], Stage.color(0));
        assertEquals(SimpleChart.COLORS[1], Stage.color(SimpleChart.COLORS.length + 1));
        assertEquals(new Color(1, 2, 3, 40), Stage.withAlpha(new Color(1, 2, 3), 40));
    }

    /** A stage that doesn't really start before the test is over, so only the test moves it on. */
    static Stage waitingStage(Stage.Scene scene, double pace) {
        Stage stage = new Stage(scene, pace);
        stage.timer.setInitialDelay(3_600_000);
        return stage;
    }

    /** True if this color is somewhere in the picture. */
    static boolean contains(BufferedImage image, Color color) {
        return count(image, color) > 0;
    }

    /** How many pixels of the picture have this color. */
    static int count(BufferedImage image, Color color) {
        int count = 0;
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                if (image.getRGB(x, y) == color.getRGB()) {
                    count++;
                }
            }
        }
        return count;
    }

    /** A picture of one moment of a scene. */
    static BufferedImage picture(Stage.Scene scene, int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        scene.draw(g, width, height);
        g.dispose();
        return image;
    }

    /** All texts of the labels in a panel and the panels inside it. */
    static List<String> labels(Container container) {
        List<String> texts = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (component instanceof JLabel label) {
                texts.add(label.getText());
            } else if (component instanceof Container inner) {
                texts.addAll(labels(inner));
            }
        }
        return texts;
    }
}
