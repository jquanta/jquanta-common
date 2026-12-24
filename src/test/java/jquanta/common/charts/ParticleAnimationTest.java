package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.quantity.Mass;
import org.djunits.quantity.Speed;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

public class ParticleAnimationTest {

    private static Length m(double meters) {
        return Length.ofSi(meters);
    }

    private static Speed mps(double speed) {
        return Speed.ofSi(speed);
    }

    private static ParticleAnimation.Model started(ParticleAnimation animation) {
        ParticleAnimation.Model model = animation.new Model();
        model.restart();
        return model;
    }

    @Test
    public void testAGasKeepsItsEnergy() {
        ParticleAnimation animation = new ParticleAnimation("gas", m(1), m(1));
        animation.setKind("light", Mass.ofSi(1), m(0.02));
        animation.setKind("heavy", Mass.ofSi(5), m(0.04));
        animation.addParticles("light", 100, mps(0.5));
        animation.addParticles("heavy", 20, mps(0.1));
        animation.setSeed(1);
        ParticleAnimation.Model model = started(animation);
        assertEquals(120, model.count);
        double energy = model.energy();
        assertEquals(100 * 0.5 * 0.25 + 20 * 2.5 * 0.01, energy, 1e-9);
        for (int i = 1; i <= 100; i++) {
            model.advance(i * 0.1);
        }
        assertEquals(10, model.seconds, 1e-9);
        assertEquals(energy, model.energy(), 1e-9 * energy);
        for (int i = 0; i < model.count; i++) {
            double r = model.radius(i);
            assertTrue(model.x[i] >= r - 1e-12 && model.x[i] <= 1 - r + 1e-12, "inside the box");
            assertTrue(model.y[i] >= r - 1e-12 && model.y[i] <= 1 - r + 1e-12, "inside the box");
        }
    }

    @Test
    public void testAHeadOnBumpKeepsTheMomentum() {
        ParticleAnimation animation = new ParticleAnimation("bump", m(4), m(1));
        animation.setKind("light", Mass.ofSi(1), m(0.1));
        animation.setKind("heavy", Mass.ofSi(3), m(0.1));
        animation.addParticle("light", m(1), m(0.5), mps(1), mps(0));
        animation.addParticle("heavy", m(2), m(0.5), mps(-1), mps(0));
        ParticleAnimation.Model model = started(animation);
        model.advance(0.6);
        // m1 v1 + m2 v2 = 1 - 3 = -2 before, and after an elastic bump: v1 = -2, v2 = 0
        assertEquals(-2, model.vx[0], 1e-9);
        assertEquals(0, model.vx[1], 1e-9);
        assertEquals(0, model.vy[0], 1e-9);
        assertEquals(-2, model.mass(0) * model.vx[0] + model.mass(1) * model.vx[1], 1e-9);
    }

    @Test
    public void testAParticleBouncesOffAWallAndGoesThroughASlit() {
        ParticleAnimation animation = new ParticleAnimation("walls", m(2), m(1));
        animation.addWall(m(1), m(0), m(1), m(0.45));
        animation.addWall(m(1), m(0.55), m(1), m(1));
        animation.addParticle("stopped", m(0.5), m(0.2), mps(1), mps(0));
        animation.addParticle("through", m(0.5), m(0.5), mps(1), mps(0));
        ParticleAnimation.Model model = started(animation);
        model.advance(0.8);
        assertTrue(model.x[0] < 1, "the wall sends it back");
        assertEquals(-1, model.vx[0], 1e-12);
        assertEquals(1.3, model.x[1], 1e-9, "the slit lets it through");
        assertEquals(1, model.vx[1], 1e-12);
    }

    @Test
    public void testParticlesReactAndKeepTheirMomentum() {
        ParticleAnimation animation = new ParticleAnimation("reaction", m(4), m(1));
        animation.setKind("A", Mass.ofSi(1), m(0.1));
        animation.setKind("B", Mass.ofSi(2), m(0.1));
        animation.addParticle("A", m(1), m(0.5), mps(1), mps(0.5));
        animation.addParticle("B", m(2), m(0.5), mps(-1), mps(0.5));
        animation.addReaction("A", "B", "AB", 1);
        ParticleAnimation.Model model = started(animation);
        assertArrayEquals(new int[] {1, 1, 0}, model.counts());
        model.advance(0.45);
        assertArrayEquals(new int[] {0, 0, 1}, model.counts());
        assertEquals(3, model.mass(0), "A and B together");
        assertEquals(Math.hypot(0.1, 0.1), model.radius(0), 1e-12);
        // momentum: 1 · 1 + 2 · -1 = -1, and 1 · 0.5 + 2 · 0.5 = 1.5
        assertEquals(-1.0 / 3, model.vx[0], 1e-12);
        assertEquals(0.5, model.vy[0], 1e-12);
        assertTrue(model.history.size() >= 2);
        assertArrayEquals(new double[] {0, 1, 1, 0}, model.history.getFirst());
    }

    @Test
    public void testAReactionFollowsItsSlider() {
        ParticleAnimation animation = new ParticleAnimation("chance", m(4), m(1));
        Slider chance = animation.addSlider("Chance", 0, 1, 0, "");
        animation.addParticle("A", m(1), m(0.5), mps(1), mps(0));
        animation.addParticle("B", m(2), m(0.5), mps(-1), mps(0));
        animation.addReaction("A", "B", "AB", chance);
        ParticleAnimation.Model model = started(animation);
        model.advance(1);
        assertArrayEquals(new int[] {1, 1, 0}, model.counts(), "they bounce");
        chance.set(1);
        model.restart();
        model.advance(1);
        assertArrayEquals(new int[] {0, 0, 1}, model.counts(), "they react");
    }

    @Test
    public void testTheSeedRepeatsARun() {
        ParticleAnimation animation = new ParticleAnimation("seed", m(1), m(1));
        animation.addParticles("gas", 50, mps(0.2), m(0), m(0.5));
        animation.setSeed(7);
        ParticleAnimation.Model one = started(animation);
        ParticleAnimation.Model other = started(animation);
        for (int i = 0; i < one.count; i++) {
            assertTrue(one.x[i] <= 0.5, "in the left half");
        }
        one.advance(3);
        other.advance(3);
        assertArrayEquals(one.x, other.x);
        assertArrayEquals(one.vy, other.vy);
    }

    @Test
    public void testThePaceShowsTheCrossingInFourSeconds() {
        ParticleAnimation animation = new ParticleAnimation("pace", m(2), m(1));
        animation.addParticles("gas", 10, mps(500));
        assertEquals(2.0 / 500 / 4, animation.pace(), 1e-15);
        animation.setPace(1);
        assertEquals(1, animation.pace());
    }

    @Test
    public void testDrawsTheBoxAndTheChart() {
        ParticleAnimation animation = new ParticleAnimation("picture", m(1), m(0.5));
        animation.addParticles("A", 30, mps(0.3));
        animation.addParticles("B", 30, mps(0.3));
        animation.addReaction("A", "B", "AB", 0.5);
        animation.addWall(m(0.5), m(0), m(0.5), m(0.2));
        animation.setSeed(3);
        animation.setDuration(new Duration(2, Duration.Unit.s));
        ParticleAnimation.Model model = started(animation);
        for (int i = 1; i <= 20; i++) {
            model.advance(i * 0.1);
        }
        BufferedImage picture = StageTest.picture(model, 1000, 700);
        assertTrue(StageTest.contains(picture, Stage.color(0)), "A");
        assertTrue(StageTest.contains(picture, Stage.color(1)), "B");
        assertTrue(StageTest.contains(picture, new Color(0x444444)), "the walls");
        assertEquals(2, model.end());
    }

    @Test
    public void testRefusesWrongInput() {
        assertThrows(IllegalArgumentException.class, () -> new ParticleAnimation("", m(0), m(1)));
        ParticleAnimation animation = new ParticleAnimation("", m(1), m(1));
        assertEquals("There is nothing to show yet. First add particles to the box.",
                assertThrows(IllegalStateException.class, animation::show).getMessage());
        assertThrows(IllegalArgumentException.class, () -> animation.setKind("a", Mass.ofSi(0), m(0.1)));
        assertThrows(IllegalArgumentException.class, () -> animation.setKind("a", Mass.ofSi(1), m(0.5)));
        assertThrows(IllegalArgumentException.class, () -> animation.addParticles("a", -1, mps(1)));
        assertThrows(IllegalArgumentException.class, () -> animation.addParticles("a", 1, mps(1), m(0.5), m(2)));
        assertThrows(IllegalArgumentException.class, () -> animation.addParticle("a", m(2), m(0), mps(0), mps(0)));
        assertEquals("The particles a can't have a speed of Infinity m/s. Is there a division by 0 in your program?",
                assertThrows(IllegalArgumentException.class,
                        () -> animation.addParticle("a", m(0), m(0), mps(0), mps(1 / 0.0))).getMessage());
        assertThrows(IllegalArgumentException.class, () -> animation.addWall(m(0), m(0), m(Double.NaN), m(1)));
        assertThrows(IllegalArgumentException.class, () -> animation.addReaction("a", "b", "ab", 1.5));
        assertThrows(IllegalArgumentException.class, () -> animation.setPace(-1));
        assertThrows(IllegalArgumentException.class, () -> animation.setDuration(Duration.ZERO));
    }
}
