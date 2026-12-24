package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;

/**
 * A lander comes down to the Moon. From 1500 m high, the engine slows it down from 40 m/s to 2 m/s, and it goes down the last
 * 20 m slowly. From far away you can't see that last part: zoom in on the ground with the scroll wheel or the + button.
 * Run it to see what SimpleAnimation and its zoom can do. The numbers are an example, not a real landing.
 */
public class MoonLandingExample {

    static final double START_HEIGHT = 1500;
    static final double START_SPEED = 40;
    static final double SLOW_HEIGHT = 20;
    static final double SLOW_SPEED = 2;

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    static SimpleAnimation create() {
        // The engine slows it down evenly: v² = v0² - 2 a h, so a = (v0² - v²) / 2h
        double braking = (START_SPEED * START_SPEED - SLOW_SPEED * SLOW_SPEED) / (2 * (START_HEIGHT - SLOW_HEIGHT));
        double brakingSeconds = (START_SPEED - SLOW_SPEED) / braking;
        double slowSeconds = SLOW_HEIGHT / SLOW_SPEED;

        SimpleAnimation landing = new SimpleAnimation("A landing on the Moon");
        for (double t = 0; t < brakingSeconds; t += 0.5) {
            landing.addPoint("lander", seconds(t), meters(START_HEIGHT - START_SPEED * t + braking * t * t / 2));
        }
        for (double t = 0; t <= slowSeconds; t += 0.5) {
            landing.addPoint("lander", seconds(brakingSeconds + t), meters(SLOW_HEIGHT - SLOW_SPEED * t));
        }
        landing.setPace(4);
        landing.allowZoom();
        return landing;
    }

    private static Duration seconds(double seconds) {
        return new Duration(seconds, Duration.Unit.s);
    }

    private static Length meters(double meters) {
        return new Length(meters, Length.Unit.m);
    }
}
