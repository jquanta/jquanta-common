package jquanta.common.examples;

import jquanta.common.charts.Slider;
import jquanta.common.charts.WaveAnimation;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;

/**
 * A guitar string: two waves that go back and forth make a standing wave, with places that never move. Move the slider
 * for another harmonic. Run it to see what WaveAnimation can do. The numbers are examples.
 */
public class WaveExample {

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static WaveAnimation create() {
        double string = 0.65;
        double lowest = 110;
        double speed = 2 * string * lowest;
        double height = 0.002;

        WaveAnimation guitar = new WaveAnimation("A guitar string", Length.ZERO, Length.ofSi(string));
        Slider harmonic = guitar.addSlider("Harmonic", 1, 5, 2, "");
        guitar.addWave("To the right", (x, t) -> {
            double k = Math.round(harmonic.value()) * Math.PI / string;
            return Length.ofSi(height * Math.sin(k * (x.si - speed * t.si)));
        });
        guitar.addWave("To the left", (x, t) -> {
            double k = Math.round(harmonic.value()) * Math.PI / string;
            return Length.ofSi(height * Math.sin(k * (x.si + speed * t.si)));
        });
        guitar.showSum("The string");
        guitar.showNodes();
        guitar.setHeight(Length.ofSi(2.5 * height));
        guitar.setPace(0.005);
        guitar.setDuration(new Duration(0.2, Duration.Unit.s));
        return guitar;
    }
}
