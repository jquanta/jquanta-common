package jquanta.common.examples;

import jquanta.common.charts.SimpleAnimation;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

/**
 * A lander comes down to the Moon. From 1500 m high, the engine slows it down from 40 m/s to 2 m/s, and it goes down the last
 * 20 m slowly. From far away you can't see that last part: zoom in on the ground with the scroll wheel or the + button.
 * Run it to see what SimpleAnimation, its zoom, its pictures and its stars can do. The numbers are an example, not a real
 * landing.
 * <p>
 * The flame shows how hard the engine pushes. While it brakes, it pushes against the speed and against the gravity of the
 * Moon. In the last 20 m the speed stays the same, so it pushes only against gravity: the flame is smaller, but not gone.
 * When the lander stands on the ground, the engine stops.
 */
public class MoonLandingExample {

    public static final double START_HEIGHT = 1500;
    public static final double START_SPEED = 40;
    public static final double SLOW_HEIGHT = 20;
    public static final double SLOW_SPEED = 2;
    /** The gravity of the Moon, in m/s². */
    public static final double MOON_GRAVITY = 1.62;
    public static final Length LANDER_WIDTH = new Length(9, Length.Unit.m);
    /** How long the flame is in the picture, for every m/s² that the engine gives. */
    public static final double FLAME_PER_ACCELERATION = 8;

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static SimpleAnimation create() {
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

        // The engine pushes against gravity, and while it brakes also against the speed
        landing.setPicture("lander", lander((braking + MOON_GRAVITY) * FLAME_PER_ACCELERATION), LANDER_WIDTH);
        landing.setPicture("lander", seconds(brakingSeconds), lander(MOON_GRAVITY * FLAME_PER_ACCELERATION), LANDER_WIDTH);
        landing.setPicture("lander", seconds(brakingSeconds + slowSeconds), lander(0), LANDER_WIDTH);
        landing.setPace(4);
        landing.allowZoom();
        landing.showStars();
        return landing;
    }

    /**
     * A lander, drawn with Java in a square of 100 by 100: a gold body on four legs, a cabin on top, and below it the engine,
     * with a flame of this length. The feet are at the bottom of the picture, so they touch the ground.
     */
    static BufferedImage lander(double flame) {
        BufferedImage image = new BufferedImage(400, 400, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(4, 4);

        // The flame, behind the legs: yellow at the engine, and fading out at the end
        if (flame > 0) {
            Path2D fire = new Path2D.Double();
            fire.moveTo(41, 76);
            fire.curveTo(39, 76 + flame / 2, 46, 76 + flame, 50, 76 + flame);
            fire.curveTo(54, 76 + flame, 61, 76 + flame / 2, 59, 76);
            fire.closePath();
            g.setPaint(new LinearGradientPaint(50, 76, 50, (float) (76 + flame), new float[] {0, 0.5f, 1},
                    new Color[] {new Color(0xFFF6C0), new Color(0xFF9A1F), new Color(255, 60, 0, 0)}));
            g.fill(fire);
        }

        // Two legs on each side, with round feet
        g.setColor(new Color(0x8A8F98));
        g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(24, 62, 9, 96));
        g.draw(new Line2D.Double(76, 62, 91, 96));
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(32, 70, 12, 90));
        g.draw(new Line2D.Double(68, 70, 88, 90));
        g.fill(new Ellipse2D.Double(2, 95, 14, 5));
        g.fill(new Ellipse2D.Double(84, 95, 14, 5));

        // The engine below the body
        g.setColor(new Color(0x50555E));
        g.fill(polygon(45, 68, 55, 68, 60, 77, 40, 77));

        // The body, wrapped in gold foil
        Path2D body = polygon(26, 46, 74, 46, 80, 52, 80, 64, 74, 70, 26, 70, 20, 64, 20, 52);
        g.setColor(new Color(0xD9A520));
        g.fill(body);
        g.setColor(new Color(0x9C7412));
        g.setStroke(new BasicStroke(1));
        g.draw(body);
        g.draw(new Line2D.Double(36, 46, 36, 70));
        g.draw(new Line2D.Double(64, 46, 64, 70));

        // The cabin on top, with a window and an antenna
        Path2D cabin = polygon(34, 46, 32, 30, 40, 18, 60, 18, 68, 30, 66, 46);
        g.setColor(new Color(0xC9CDD3));
        g.fill(cabin);
        g.setColor(new Color(0x7D828A));
        g.draw(cabin);
        g.setColor(new Color(0x2B3440));
        g.fill(polygon(40, 26, 49, 24, 47, 34));
        g.setColor(new Color(0x7D828A));
        g.draw(new Line2D.Double(60, 18, 66, 9));
        g.fill(new Ellipse2D.Double(61, 4, 11, 6));

        g.dispose();
        return image;
    }

    /** A closed shape through these corners: x, y, x, y and so on. */
    private static Path2D polygon(double... corners) {
        Path2D polygon = new Path2D.Double();
        polygon.moveTo(corners[0], corners[1]);
        for (int i = 2; i < corners.length; i += 2) {
            polygon.lineTo(corners[i], corners[i + 1]);
        }
        polygon.closePath();
        return polygon;
    }

    private static Duration seconds(double seconds) {
        return new Duration(seconds, Duration.Unit.s);
    }

    private static Length meters(double meters) {
        return new Length(meters, Length.Unit.m);
    }
}
