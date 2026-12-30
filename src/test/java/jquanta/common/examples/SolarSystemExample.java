package jquanta.common.examples;

import jquanta.common.charts.PlanetaryAnimation;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;

import java.awt.*;

/**
 * The Sun and the planets from Mercury to Jupiter, at their real distances. Jupiter is so far away that the inner planets
 * are close to the Sun: zoom in with the scroll wheel or the + button to see them go around. Run it to see what
 * PlanetaryAnimation, its zoom and its stars can do. The real orbits are a little oval; here they are circles.
 */
public class SolarSystemExample {

    /** The distance from the Earth to the Sun, in kilometers. */
    public static final double AU = 149_597_870.7;
    public static final double HOURS_PER_DAY = 24;

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static PlanetaryAnimation create() {
        PlanetaryAnimation solarSystem = new PlanetaryAnimation("The inner planets and Jupiter");
        solarSystem.addPoint("Sun", hours(0), km(0), km(0));
        solarSystem.setRadius("Sun", km(696_000));
        solarSystem.setColor("Sun", new Color(0xFFD54F));

        // Name, distance to the Sun in AU, and the days for one time around
        planet(solarSystem, "Mercury", 0.387, 87.97);
        planet(solarSystem, "Venus", 0.723, 224.70);
        planet(solarSystem, "Earth", 1.000, 365.26);
        planet(solarSystem, "Mars", 1.524, 686.98);
        planet(solarSystem, "Jupiter", 5.203, 4332.6);

        solarSystem.setTail(hours(200 * HOURS_PER_DAY));
        solarSystem.setPlayingTime(new Duration(1, Duration.Unit.min));
        solarSystem.repeat();
        solarSystem.showStars();
        return solarSystem;
    }

    /** One point a day, for as long as Jupiter needs to go around once. */
    private static void planet(PlanetaryAnimation solarSystem, String name, double distance, double days) {
        for (int day = 0; day <= 4333; day++) {
            double angle = 2 * Math.PI * day / days;
            solarSystem.addPoint(name, hours(day * HOURS_PER_DAY), km(distance * AU * Math.cos(angle)),
                    km(distance * AU * Math.sin(angle)));
        }
    }

    private static Duration hours(double hours) {
        return new Duration(hours, Duration.Unit.h);
    }

    private static Length km(double kilometers) {
        return new Length(kilometers, Length.Unit.km);
    }
}
