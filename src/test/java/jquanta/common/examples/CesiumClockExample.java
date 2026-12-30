package jquanta.common.examples;

import jquanta.common.charts.GridAnimation;
import jquanta.common.charts.Slider;

import java.awt.Color;

/**
 * An atomic clock, and you turn the dial. In every step, 1000 new atoms of cesium fly through microwaves. Move the slider until
 * nearly all of them change level. Then your microwaves have exactly 9,192,631,770 waves per second. So count that many waves,
 * and one second is over. A real clock does the same, but turns the dial itself, all the time. Run it to see how a clock can use
 * atoms, and what GridAnimation can do with chance.
 * <p>
 * The atoms are half a second in the microwaves, about as long as in a real cesium fountain, where lasers toss them up and they
 * fall back. The longer that is, the more precisely you find the right place: try another {@link #SECONDS}. In a real fountain,
 * the atoms go through the microwaves twice, on the way up and on the way down, which makes it even more precise. Here it is
 * once. How a fountain works: www.nist.gov, "Cesium Fountain Atomic Clocks".
 */
public class CesiumClockExample {

    /** How long the atoms are in the microwaves, in seconds. */
    public static final double SECONDS = 0.5;

    private static final int SAME = 0;
    private static final int CHANGED = 1;

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static GridAnimation create() {
        GridAnimation clock = new GridAnimation("A cesium clock: turn the dial until nearly all atoms change", 25, 40);
        Slider dial = clock.addSlider("Your dial, compared to 9,192,631,770 Hz", -5, 5, 3, "Hz");
        GridAnimation.Rule toss = (atoms, row, column) -> atoms.random() < chance(dial.value()) ? CHANGED : SAME;
        clock.setStart(toss);
        clock.setRule(toss);
        clock.setColor(CHANGED, new Color(0xF2A900), "Changed level");
        clock.setColor(SAME, new Color(0x2B4C7E), "Did not change");
        clock.setStepsPerSecond(2);
        return clock;
    }

    /**
     * The chance that an atom changes level, if the microwaves have this many waves per second too many or too few. It is the
     * formula of Rabi. The microwaves are just strong enough to change every atom if the number is exactly right.
     */
    public static double chance(double wavesTooMany) {
        double strength = Math.PI / SECONDS;
        double wrong = 2 * Math.PI * wavesTooMany;
        double together = Math.hypot(strength, wrong);
        return Math.pow(strength / together * Math.sin(together * SECONDS / 2), 2);
    }
}
