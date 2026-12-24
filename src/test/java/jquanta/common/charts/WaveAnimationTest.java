package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class WaveAnimationTest {

    private static final Length ZERO = Length.ofSi(0);
    private static final Length ONE = Length.ofSi(1);

    /** A wave of 1 cm high and 1 m long, that goes 1 m per second in this direction: 1 to the right, -1 to the left. */
    private static WaveAnimation.Wave travelling(int direction) {
        return (x, t) -> Length.ofSi(0.01 * Math.sin(2 * Math.PI * (x.si - direction * t.si)));
    }

    @Test
    public void testWavesAddUp() {
        WaveAnimation animation = new WaveAnimation("sum", ZERO, ONE);
        animation.addWave("right", travelling(1));
        animation.addWave("left", travelling(-1));
        animation.showSum("together");
        WaveAnimation.Model model = animation.new Model();
        model.restart();
        model.advance(0.1);

        int quarter = (WaveAnimation.PLACES - 1) / 4;
        assertEquals(0.25, model.places[quarter], 1e-12);
        double right = 0.01 * Math.sin(2 * Math.PI * (0.25 - 0.1));
        double left = 0.01 * Math.sin(2 * Math.PI * (0.25 + 0.1));
        assertEquals(right, model.heights[0][quarter], 1e-12);
        assertEquals(left, model.heights[1][quarter], 1e-12);
        assertEquals(right + left, model.sum[quarter], 1e-12);
        assertEquals(0.1, model.seconds, 1e-12);
    }

    @Test
    public void testTwoWavesInOppositeDirectionsMakeNodes() {
        WaveAnimation animation = new WaveAnimation("nodes", ZERO, ONE);
        animation.addWave("right", travelling(1));
        animation.addWave("left", travelling(-1));
        animation.showNodes();
        WaveAnimation.Model model = animation.new Model();
        model.restart();
        model.advance(0);
        assertEquals(List.of(), model.nodes(), "not after one picture");
        for (int i = 1; i <= 40; i++) {
            model.advance(i * 0.0173);
        }
        // sin(a - b) + sin(a + b) = 2 sin(a) cos(b), so it stands still where sin(2 pi x) = 0
        List<Double> nodes = model.nodes();
        assertEquals(3, nodes.size(), nodes.toString());
        assertEquals(0, nodes.get(0), 1e-9);
        assertEquals(0.5, nodes.get(1), 1e-9);
        assertEquals(1, nodes.get(2), 1e-9);
    }

    @Test
    public void testASliderChangeForgetsTheNodes() {
        WaveAnimation animation = new WaveAnimation("change", ZERO, ONE);
        Slider length = animation.addSlider("Wave length", 0.2, 2, 1, "m");
        animation.addWave("standing", (x, t) -> Length.ofSi(Math.sin(Math.PI * x.si / length.value())
                * Math.cos(t.si)));
        animation.showNodes();
        WaveAnimation.Model model = animation.new Model();
        model.restart();
        for (int i = 0; i <= 40; i++) {
            model.advance(i * 0.1);
        }
        assertEquals(2, model.nodes().size(), "at 0 and 1 m");
        length.set(0.5);
        model.advance(4.1);
        assertEquals(List.of(), model.nodes(), "it looks again after a change");
        for (int i = 42; i <= 80; i++) {
            model.advance(i * 0.1);
        }
        assertEquals(3, model.nodes().size(), "at 0, 0.5 and 1 m");
    }

    @Test
    public void testTheWindowGrowsWithTheHighestWave() {
        WaveAnimation animation = new WaveAnimation("growing", ZERO, ONE);
        animation.addWave("growing", (x, t) -> Length.ofSi(t.si * Math.sin(Math.PI * x.si)));
        WaveAnimation.Model model = animation.new Model();
        model.restart();
        model.advance(2);
        assertEquals(2, model.height, 1e-3);
        model.advance(3);
        assertEquals(3, model.height, 1e-3);

        WaveAnimation fixed = new WaveAnimation("fixed", ZERO, ONE);
        fixed.addWave("growing", (x, t) -> Length.ofSi(t.si));
        fixed.setHeight(Length.ofSi(0.5));
        WaveAnimation.Model fixedModel = fixed.new Model();
        fixedModel.restart();
        fixedModel.advance(3);
        assertEquals(0.5, fixedModel.height);
    }

    @Test
    public void testDrawsTheWavesAndTheSum() {
        WaveAnimation animation = new WaveAnimation("picture", ZERO, ONE);
        animation.addWave("right", travelling(1));
        animation.addWave("left", travelling(-1));
        animation.showSum("together");
        animation.showNodes();
        WaveAnimation.Model model = animation.new Model();
        model.restart();
        for (int i = 0; i <= 40; i++) {
            model.advance(i * 0.0173);
        }
        BufferedImage picture = StageTest.picture(model, 900, 600);
        assertTrue(StageTest.contains(picture, new Color(0x222222)), "the sum");
        assertTrue(StageTest.contains(picture, new Color(0xD62728)), "the nodes");
    }

    @Test
    public void testPlaysAtItsPace() {
        WaveAnimation animation = new WaveAnimation("pace", ZERO, ONE);
        animation.addWave("right", travelling(1));
        animation.setPace(0.01);
        animation.setDuration(new Duration(0.05, Duration.Unit.s));
        WaveAnimation.Model model = animation.new Model();
        Stage stage = StageTest.waitingStage(model, 0.01);
        stage.play();
        stage.next(stage.start + 2_000_000_000L);
        assertEquals(0.02, model.seconds, 1e-12);
        stage.next(stage.start + 20_000_000_000L);
        assertEquals(0.05, model.seconds, 1e-12);
        assertFalse(stage.timer.isRunning());
    }

    @Test
    public void testADivisionByZeroIsExplained() {
        WaveAnimation animation = new WaveAnimation("zero", ZERO, ONE);
        animation.addWave("bad", (x, t) -> Length.ofSi(1 / x.si));
        WaveAnimation.Model model = animation.new Model();
        model.restart();
        assertEquals("The wave bad is Infinity at 0 m after 0 s. Is there a division by 0 in your program?",
                assertThrows(IllegalArgumentException.class, () -> model.advance(0)).getMessage());
    }

    @Test
    public void testRefusesWrongInput() {
        assertThrows(IllegalArgumentException.class, () -> new WaveAnimation("", ONE, ZERO));
        WaveAnimation animation = new WaveAnimation("", ZERO, ONE);
        assertEquals("There is nothing to show yet. First add a wave to the animation.",
                assertThrows(IllegalStateException.class, animation::show).getMessage());
        animation.addWave("a", travelling(1));
        assertEquals("There is a wave with the name a already.",
                assertThrows(IllegalArgumentException.class, () -> animation.addWave("a", travelling(1))).getMessage());
        assertThrows(IllegalArgumentException.class, () -> animation.setPace(0));
        assertThrows(IllegalArgumentException.class, () -> animation.setDuration(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> animation.setHeight(Length.ofSi(-1)));
    }
}
