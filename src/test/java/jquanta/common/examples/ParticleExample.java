package jquanta.common.examples;

import jquanta.common.charts.ParticleAnimation;
import jquanta.common.charts.Slider;
import org.djunits.quantity.Length;
import org.djunits.quantity.Speed;

/**
 * A and B are on both sides of a wall, and can only meet through a slit. When they bump into each other, they can become
 * AB. Move the slider for another chance. Run it to see what ParticleAnimation can do. The numbers are examples.
 */
public class ParticleExample {

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static ParticleAnimation create() {
        ParticleAnimation box = new ParticleAnimation("A + B becomes AB", Length.ofSi(1), Length.ofSi(0.6));
        Slider chance = box.addSlider("Chance to react", 0, 1, 0.3, "");
        box.addWall(Length.ofSi(0.5), Length.ofSi(0), Length.ofSi(0.5), Length.ofSi(0.26));
        box.addWall(Length.ofSi(0.5), Length.ofSi(0.34), Length.ofSi(0.5), Length.ofSi(0.6));
        box.addParticles("A", 150, Speed.ofSi(0.3), Length.ofSi(0), Length.ofSi(0.48));
        box.addParticles("B", 150, Speed.ofSi(0.3), Length.ofSi(0.52), Length.ofSi(1));
        box.addReaction("A", "B", "AB", chance);
        return box;
    }
}
