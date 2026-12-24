package jquanta.common.charts;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.quantity.Mass;
import org.djunits.quantity.Speed;
import org.djunits.vecmat.d3.Vector3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.function.Executable;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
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

    @Test
    public void testNothingChangesAfterShow() throws Exception {
        Vector3.Col<Length> here = Vector3.Col.of(1, 2, 3, Length.Unit.km);
        Angle angle = new Angle(10, Angle.Unit.deg);
        SimpleDrawing drawing = new SimpleDrawing("drawing after");
        drawing.addDot("a", 1, 1);
        drawing.show();
        SimpleAnimation simple = new SimpleAnimation("simple after");
        simple.addPoint("a", ZERO, ONE);
        simple.show();
        PlanetaryAnimation planets = new PlanetaryAnimation("planets after");
        planets.addPoint("a", ZERO, ONE, ONE);
        planets.show();
        Animation3D space = new Animation3D("space after");
        space.addPoint("a", ZERO, here);
        space.show();
        try {
            refused("drawing", () -> drawing.addDot("b", 2, 2), () -> drawing.addPoint("b", 2, 2));
            refused("animation", () -> simple.addPoint("a", LATER, ONE), () -> simple.addPoint("b", LATER, ONE, ONE),
                    () -> simple.setPace(2));
            refused("animation", () -> planets.addPoint("a", LATER, ONE, ONE), () -> planets.setColor("a", Color.RED),
                    () -> planets.setRadius("a", ONE), () -> planets.setPlayingTime(LATER), () -> planets.setTail(LATER),
                    () -> planets.setTail("a", LATER), planets::showAxes, planets::squeezeDistances,
                    () -> planets.setStartDate(LocalDate.of(2026, 1, 1)), planets::repeat, planets::followBodies);
            refused("animation", () -> space.addPoint("a", LATER, here), () -> space.addLine(List.of(here, here)),
                    () -> space.addLine(List.of(here, here), Color.RED),
                    () -> space.setMap("a", new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB)),
                    () -> space.setDayLength("a", LATER), () -> space.setColor("a", Color.RED),
                    () -> space.setRadius("a", ONE), () -> space.setPlayingTime(LATER), () -> space.setTail(LATER),
                    () -> space.lookFrom(angle, angle), () -> space.turnCamera(angle));
        } finally {
            SwingUtilities.invokeAndWait(() -> { });
            SwingUtilities.invokeAndWait(() -> Arrays.stream(Frame.getFrames())
                    .filter(frame -> frame.getTitle().endsWith(" after")).forEach(Window::dispose));
        }
    }

    @Test
    public void testTheNewAnimationsOpenAndStopWhenYouCloseThem() throws Exception {
        GridAnimation grid = new GridAnimation("grid new", 10, 10);
        grid.setRule((cells, row, column) -> 1 - cells.get(row, column));
        grid.addSlider("Chance", 0, 1, 0.5, "");
        grid.show();
        WaveAnimation wave = new WaveAnimation("wave new", Length.ZERO, ONE);
        wave.addWave("a", (x, t) -> new Length(Math.sin(x.si + t.si), Length.Unit.m));
        wave.show();
        ParticleAnimation particles = new ParticleAnimation("particles new", ONE, ONE);
        particles.addParticles("a", 10, Speed.ofSi(100));
        particles.show();
        HistogramAnimation histogram = new HistogramAnimation("histogram new");
        histogram.setWholeNumbers(1, 6);
        histogram.setExperiment(() -> 3);
        histogram.show();
        VectorFieldAnimation field = new VectorFieldAnimation("field new", 0, 1, 0, 1);
        field.setField((x, y) -> new VectorFieldAnimation.Arrow(1, 0));
        field.addParticle("a", 0, 0.5);
        field.show();
        List<JFrame> windows = new ArrayList<>();
        try {
            SwingUtilities.invokeAndWait(() -> { });
            windows.addAll(Arrays.stream(Frame.getFrames()).filter(Frame::isVisible)
                    .filter(frame -> frame.getTitle().endsWith(" new")).map(JFrame.class::cast).toList());
            assertEquals(List.of("field new", "grid new", "histogram new", "particles new", "wave new"),
                    windows.stream().map(Frame::getTitle).sorted().toList());
            List<Timer> timers = new ArrayList<>();
            for (JFrame window : windows) {
                timers.addAll(timersIn(window.getContentPane()));
            }
            assertEquals(5, timers.size(), "one for each animation");
            assertTrue(timers.stream().allMatch(Timer::isRunning), "the animations play");

            refused("animation", () -> grid.set(0, 0, 1), () -> grid.setStepsPerSecond(2),
                    () -> grid.addSlider("b", 0, 1, 0, ""));
            refused("animation", () -> wave.addWave("b", (x, t) -> x), wave::showNodes, () -> wave.setPace(2));
            refused("animation", () -> particles.addParticles("b", 1, Speed.ofSi(1)),
                    () -> particles.setKind("a", Mass.ofSi(1), new Length(1, Length.Unit.m)), () -> particles.setSeed(1));
            refused("animation", () -> histogram.add(1), histogram::showCounts, () -> histogram.setBins(0, 1, 2));
            refused("animation", () -> field.addParticle("b", 0, 0), field::fieldIsAcceleration, () -> field.setArrows(5));

            SwingUtilities.invokeAndWait(() -> windows.forEach(Window::dispose));
            assertTrue(timers.stream().noneMatch(Timer::isRunning), "and stop when you close them");
        } finally {
            SwingUtilities.invokeAndWait(() -> Arrays.stream(Frame.getFrames())
                    .filter(frame -> frame.getTitle().endsWith(" new")).forEach(Window::dispose));
        }
    }

    private static void refused(String what, Executable... changes) {
        for (Executable change : changes) {
            IllegalStateException refusal = assertThrows(IllegalStateException.class, change);
            assertEquals("This " + what + " is shown already, so it can't change anymore. Add everything before show().",
                    refusal.getMessage());
        }
    }

    private static List<Timer> timersIn(Container container) {
        List<Timer> timers = new ArrayList<>();
        for (Component component : container.getComponents()) {
            switch (component) {
                case SimpleAnimation.Player player -> timers.add(player.timer);
                case PlanetaryAnimation.Player player -> timers.add(player.timer);
                case Animation3D.Player player -> timers.add(player.timer);
                case Stage stage -> timers.add(stage.timer);
                case Container inner -> timers.addAll(timersIn(inner));
                default -> { }
            }
        }
        return timers;
    }
}
