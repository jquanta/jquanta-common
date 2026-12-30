package jquanta.common.examples;

import jquanta.common.charts.Animation3D;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;

/**
 * A space station goes around the Earth, 420 km high, while the Earth turns below it. Why does it come over another country every
 * time? Drag the picture to look from another side. Run it to see what Animation3D can do. The height and the angle with the
 * equator are about those of the International Space Station; its real orbit is a tiny bit oval, and turns slowly.
 */
public class SatelliteExample {

    public static final double EARTH_RADIUS = 6.371e6;
    public static final double HEIGHT = 420e3;
    /** The angle between the orbit and the equator, in degrees. */
    public static final double TILT = 51.6;
    /** The gravitational constant times the mass of the Earth, in m³/s². */
    public static final double EARTH_GRAVITY = 3.986004e14;

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static Animation3D create() {
        Animation3D animation = new Animation3D("A space station around the Earth");
        animation.addPoint("Earth", Duration.ZERO, Vector3.Col.of(meters(0), meters(0), meters(0)));
        animation.setRadius("Earth", meters(EARTH_RADIUS));
        animation.setMap("Earth", Animation3D.earthMap());
        animation.setDayLength("Earth", new Duration(23.934, Duration.Unit.h));

        double distance = EARTH_RADIUS + HEIGHT;
        double tilt = Math.toRadians(TILT);
        double round = roundInSeconds();
        for (int step = 0; step <= 4 * 180; step++) {
            double angle = 2 * Math.PI * step / 180;
            animation.addPoint("Space station", Duration.ofSi(round * step / 180), Vector3.Col.of(
                    meters(distance * Math.cos(angle)),
                    meters(distance * Math.sin(angle) * Math.cos(tilt)),
                    meters(distance * Math.sin(angle) * Math.sin(tilt))));
        }
        animation.setTail(Duration.ofSi(0.6 * round));
        animation.setPlayingTime(new Duration(40, Duration.Unit.s));
        return animation;
    }

    /** How long it takes to go around once, with the law of Kepler. */
    public static double roundInSeconds() {
        return 2 * Math.PI * Math.sqrt(Math.pow(EARTH_RADIUS + HEIGHT, 3) / EARTH_GRAVITY);
    }

    private static Length meters(double meters) {
        return Length.ofSi(meters);
    }
}
