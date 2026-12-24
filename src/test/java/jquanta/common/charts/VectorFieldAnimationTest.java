package jquanta.common.charts;

import jquanta.common.charts.VectorFieldAnimation.Arrow;
import org.djunits.quantity.Duration;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

public class VectorFieldAnimationTest {

    private static VectorFieldAnimation.Model started(VectorFieldAnimation animation) {
        VectorFieldAnimation.Model model = animation.model();
        model.restart();
        return model;
    }

    @Test
    public void testAParticleFollowsTheArrows() {
        VectorFieldAnimation animation = new VectorFieldAnimation("straight", 0, 10, -1, 1);
        animation.setField((x, y) -> new Arrow(1, 0));
        animation.addParticle("a", 1, 0.5);
        VectorFieldAnimation.Model model = started(animation);
        model.advance(2.5);
        assertEquals(3.5, model.particles[0][0], 1e-9);
        assertEquals(0.5, model.particles[0][1], 1e-12);
        assertEquals(2.5, model.seconds, 1e-9);
        assertEquals(2, model.trails.getFirst().size(), "the start and this picture");
    }

    @Test
    public void testFollowsASlopeFieldAccurately() {
        VectorFieldAnimation animation = new VectorFieldAnimation("growth", 0, 10, 0, 1.5);
        animation.setField((x, y) -> new Arrow(1, y * (1 - y)));
        animation.addParticle("small", 0, 0.1);
        VectorFieldAnimation.Model model = started(animation);
        for (int i = 1; i <= 300; i++) {
            model.advance(i / 60.0);
        }
        // The logistic curve: y = 1 / (1 + 9 e^-t)
        assertEquals(5, model.particles[0][0], 1e-9);
        assertEquals(1 / (1 + 9 * Math.exp(-5)), model.particles[0][1], 1e-9);
    }

    @Test
    public void testARotationKeepsItsCircle() {
        VectorFieldAnimation animation = new VectorFieldAnimation("circle", -2, 2, -2, 2);
        animation.setField((x, y) -> new Arrow(-y, x));
        animation.addParticle("round", 1, 0);
        VectorFieldAnimation.Model model = started(animation);
        model.advance(Math.PI);
        assertEquals(-1, model.particles[0][0], 1e-9);
        assertEquals(0, model.particles[0][1], 1e-9);
    }

    @Test
    public void testAnAccelerationChangesTheSpeed() {
        VectorFieldAnimation animation = new VectorFieldAnimation("throw", 0, 10, 0, 10);
        animation.setField((x, y) -> new Arrow(0, -9.81));
        animation.fieldIsAcceleration();
        animation.addParticle("ball", 0, 5, 2, 3);
        VectorFieldAnimation.Model model = started(animation);
        model.advance(1);
        double[] ball = model.particles[0];
        assertEquals(2, ball[0], 1e-9);
        assertEquals(5 + 3 - 9.81 / 2, ball[1], 1e-9);
        assertEquals(2, ball[2], 1e-12);
        assertEquals(3 - 9.81, ball[3], 1e-9);
    }

    @Test
    public void testAParticleStopsWhereTheFieldEndsOrFarAway() {
        VectorFieldAnimation animation = new VectorFieldAnimation("stops", -1, 1, -1, 1);
        // The square root of a negative number is NaN, so the field ends at x = 0
        animation.setField((x, y) -> new Arrow(x > 0.5 ? 1000 : -1, 0 * Math.sqrt(x)));
        animation.addParticle("left", 0.4, 0);
        animation.addParticle("right", 0.6, 0);
        VectorFieldAnimation.Model model = started(animation);
        for (int i = 1; i <= 100; i++) {
            model.advance(i / 50.0);
        }
        assertTrue(model.stopped[0]);
        assertTrue(model.particles[0][0] >= 0 && model.particles[0][0] < 0.01, "stopped at the end of the field");
        assertTrue(model.stopped[1]);
        assertTrue(model.particles[1][0] <= 21, "stopped 10 times the width away");
    }

    @Test
    public void testDrawsTheArrowsAndTheParticles() {
        VectorFieldAnimation animation = new VectorFieldAnimation("picture", -2, 2, -2, 2);
        animation.setField((x, y) -> new Arrow(-y, x));
        animation.setAxes("x (m)", "y (m)");
        animation.setArrows(10);
        animation.addParticle("round", 1, 0);
        animation.setPace(2);
        animation.setDuration(new Duration(4, Duration.Unit.s));
        VectorFieldAnimation.Model model = started(animation);
        model.advance(1);
        BufferedImage picture = StageTest.picture(model, 900, 700);
        assertTrue(StageTest.contains(picture, Stage.color(1)), "the particle");
        assertEquals(4, model.end());
    }

    @Test
    public void testRefusesWrongInput() {
        assertThrows(IllegalArgumentException.class, () -> new VectorFieldAnimation("", 1, 0, 0, 1));
        VectorFieldAnimation animation = new VectorFieldAnimation("", 0, 1, 0, 1);
        assertEquals("There is nothing to show yet. First give the animation a field.",
                assertThrows(IllegalStateException.class, animation::show).getMessage());
        animation.setField((x, y) -> new Arrow(1, 1));
        animation.addParticle("fast", 0, 0, 1, 0);
        assertEquals("A particle follows the arrows, so a start speed does nothing. Leave it out, or use "
                + "fieldIsAcceleration().", assertThrows(IllegalStateException.class, animation::model).getMessage());
        assertEquals("The particle bad can't start with NaN. Is there a division by 0 in your program?",
                assertThrows(IllegalArgumentException.class, () -> animation.addParticle("bad", 0.0 / 0, 0)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> animation.setArrows(1));
        assertThrows(IllegalArgumentException.class, () -> animation.setPace(0));
        assertThrows(IllegalArgumentException.class, () -> animation.setDuration(Duration.ZERO));
    }
}
