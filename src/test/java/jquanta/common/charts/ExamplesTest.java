package jquanta.common.charts;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Plays every example for a while, without a window, so an example can't break without anybody noticing.
 */
public class ExamplesTest {

    /** Plays a scene to this moment, in pictures of 1/60 of a second, like the window does, and draws it. */
    private static void play(Stage.Scene scene, double seconds, double pace) {
        scene.restart();
        for (int picture = 0; picture * pace / 60 <= seconds; picture++) {
            scene.advance(Math.min(scene.end(), picture * pace / 60));
        }
        assertNotNull(StageTest.picture(scene, 1024, 700));
    }

    @Test
    public void testGridExample() {
        GridAnimation town = GridExample.create();
        GridAnimation.Model model = town.new Model();
        play(model, 6, 1);
        int changed = 0;
        for (double[] row : model.now) {
            for (double cell : row) {
                changed += cell == 1 || cell == 2 ? 1 : 0;
            }
        }
        assertTrue(changed > 1, "the measles spread");
    }

    @Test
    public void testWaveExample() {
        WaveAnimation guitar = WaveExample.create();
        WaveAnimation.Model model = guitar.new Model();
        play(model, 0.2, 0.005);
        assertEquals(List.of(0.0, 0.325, 0.65), model.nodes().stream().map(x -> Math.round(x * 1000) / 1000.0).toList(),
                "the second harmonic has a node in the middle");
    }

    @Test
    public void testParticleExample() {
        ParticleAnimation box = ParticleExample.create();
        ParticleAnimation.Model model = box.new Model();
        play(model, 5 * box.pace(), box.pace());
        assertEquals(300, model.counts()[0] + model.counts()[1] + 2 * model.counts()[2], "every AB is one A and one B");
    }

    @Test
    public void testHistogramExample() {
        HistogramAnimation dice = HistogramExample.create();
        HistogramAnimation.Model model = dice.model();
        play(model, 30, 1);
        assertTrue(model.count > 10_000);
        assertEquals(7, model.mean(), 0.1);
    }

    @Test
    public void testVectorFieldExample() {
        VectorFieldAnimation growth = VectorFieldExample.create();
        VectorFieldAnimation.Model model = growth.model();
        play(model, 10, 1);
        for (double[] particle : model.particles) {
            assertEquals(10, particle[0], 1e-9);
        }
        assertEquals(1 / (1 + 49 * Math.exp(-10)), model.particles[0][1], 1e-6, "the logistic curve from 0.02");
        assertEquals(1, model.particles[2][1], 1e-3, "too many goes down to the most");
    }
}
