package jquanta.common.examples;

import jquanta.common.charts.Slider;
import jquanta.common.charts.VectorFieldAnimation;
import org.djunits.quantity.Duration;

/**
 * Logistic growth: a population grows fast when it is small, and stops at the most that its world can feed (1). The
 * arrows are the slope field, and every dot follows one solution. Move the slider for another growth rate. Run it to see
 * what VectorFieldAnimation can do.
 */
public class VectorFieldExample {

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static VectorFieldAnimation create() {
        VectorFieldAnimation growth = new VectorFieldAnimation("Logistic growth", 0, 10, 0, 1.5);
        Slider rate = growth.addSlider("Growth rate", 0, 2, 1, "per year");
        growth.setField((x, y) -> new VectorFieldAnimation.Arrow(1, rate.value() * y * (1 - y)));
        growth.setAxes("time (years)", "population (part of the most)");
        growth.addParticle("Small start", 0, 0.02);
        growth.addParticle("Half", 0, 0.5);
        growth.addParticle("Too many", 0, 1.45);
        growth.setDuration(new Duration(10, Duration.Unit.s));
        return growth;
    }
}
