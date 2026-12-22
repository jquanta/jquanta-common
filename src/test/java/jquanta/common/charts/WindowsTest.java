package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.awt.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Opens real windows. This only runs in the build on GitHub, which has a screen of its own that nobody sees, so windows
 * don't pop up on your own screen while you build.
 */
@EnabledIfEnvironmentVariable(named = "CI", matches = "true")
@DisabledIf("java.awt.GraphicsEnvironment#isHeadless")
public class WindowsTest {

    private static final Duration ZERO = Duration.ZERO;
    private static final Duration LATER = new Duration(10, Duration.Unit.s);
    private static final Length ONE = new Length(1, Length.Unit.km);

    @Test
    public void testEveryWindowOpensAndStopsWhenYouCloseIt() throws Exception {
        SimpleChart chart = new SimpleChart("chart");
        chart.addPoint("a", ZERO, ONE);
        chart.show();
        SimpleDrawing drawing = new SimpleDrawing("drawing");
        drawing.addDot("a", 1, 1);
        drawing.show();
        SimpleAnimation simple = new SimpleAnimation("simple");
        simple.addPoint("a", ZERO, ONE);
        simple.addPoint("a", LATER, Length.ZERO);
        simple.show();
        PlanetaryAnimation planets = new PlanetaryAnimation("planets");
        planets.addPoint("a", ZERO, ONE, ONE);
        planets.addPoint("a", LATER, ONE, Length.ZERO);
        planets.show();
        Animation3D space = new Animation3D("space");
        space.addPoint("a", ZERO, Vector3.Col.of(1, 2, 3, Length.Unit.km));
        space.addPoint("a", LATER, Vector3.Col.of(3, 2, 1, Length.Unit.km));
        space.show();
        // Wait until the windows have opened
        SwingUtilities.invokeAndWait(() -> { });

        List<JFrame> windows = Arrays.stream(Frame.getFrames()).filter(Frame::isVisible).map(JFrame.class::cast).toList();
        assertEquals(List.of("chart", "drawing", "planets", "simple", "space"),
                windows.stream().map(Frame::getTitle).sorted().toList());
        List<Timer> timers = new ArrayList<>();
        for (JFrame window : windows) {
            timers.addAll(timersIn(window.getContentPane()));
        }
        assertEquals(3, timers.size(), "one for each animation");
        assertTrue(timers.stream().allMatch(Timer::isRunning), "the animations play");

        SwingUtilities.invokeAndWait(() -> windows.forEach(Window::dispose));
        assertTrue(timers.stream().noneMatch(Timer::isRunning), "and stop when you close them");
    }

    private static List<Timer> timersIn(Container container) {
        List<Timer> timers = new ArrayList<>();
        for (Component component : container.getComponents()) {
            switch (component) {
                case SimpleAnimation.Player player -> timers.add(player.timer);
                case PlanetaryAnimation.Player player -> timers.add(player.timer);
                case Animation3D.Player player -> timers.add(player.timer);
                case Container inner -> timers.addAll(timersIn(inner));
                default -> { }
            }
        }
        return timers;
    }
}
