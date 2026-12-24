package jquanta.common.charts;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/// A sky full of stars, for [PlanetaryAnimation#showStars()] and [SimpleAnimation#showStars()]: many faint stars and a few
/// bright ones, white, blue, yellow and red ones, and the band of the Milky Way. The stars are so far away that they stand
/// still, also when you zoom in or move the picture.
final class Starfield {

    /// One star for every so many pixels, so a larger window has more stars and not larger gaps.
    private static final int PIXELS_PER_STAR = 1000;
    /// And one speck of the Milky Way for every so many pixels.
    private static final int PIXELS_PER_SPECK = 60;
    /// Most stars are white or a little yellow; a few are blue, orange or red, as on a dark night.
    private static final Color[] STAR_COLORS = {new Color(0xF8F7FF), new Color(0xF8F7FF), new Color(0xFFF4EA),
            new Color(0xFFF4EA), new Color(0xCAD7FF), new Color(0x9BB0FF), new Color(0xFFD2A1), new Color(0xFFB070)};

    /// The sky of the last picture, so it is drawn only once, and again only if the window gets another size.
    private BufferedImage image;

    /// The sky full of stars for a window of this size, the same as for the last picture if the size is the same.
    BufferedImage image(int width, int height) {
        if (image == null || image.getWidth() != width || image.getHeight() != height) {
            image = draw(Math.max(1, width), Math.max(1, height));
        }
        return image;
    }

    /// The same stars every time: a faint band of the Milky Way from the bottom left to the top right, and stars, more of
    /// them in the band.
    static BufferedImage draw(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(PlanetaryAnimation.SPACE);
        g.fillRect(0, 0, width, height);
        Random random = new Random(1969);
        Band band = new Band(width, height);
        // The Milky Way: so many stars so far away that you only see a soft light
        for (int i = 0; i < width * height / PIXELS_PER_SPECK; i++) {
            Point2D speck = band.somewhere(random);
            g.setColor(new Color(190, 200, 255, 12 + random.nextInt(30)));
            g.fill(new Rectangle2D.Double(speck.getX(), speck.getY(), 1.2, 1.2));
        }
        for (int i = 0; i < width * height / PIXELS_PER_STAR; i++) {
            Point2D star = random.nextDouble() < 0.4 ? band.somewhere(random)
                    : new Point2D.Double(random.nextDouble() * width, random.nextDouble() * height);
            // Most stars are faint, and only a few are bright
            double brightness = Math.pow(random.nextDouble(), 4);
            Color color = STAR_COLORS[random.nextInt(STAR_COLORS.length)];
            double size = 0.7 + 2.2 * brightness;
            // Only the brightest stars shine a little, and less than the bodies, so you don't take them for planets or balls
            if (brightness > 0.93) {
                float glow = (float) (2.5 * size);
                g.setPaint(new RadialGradientPaint(star, glow, new float[] {0, 1}, new Color[] {
                        new Color(color.getRed(), color.getGreen(), color.getBlue(), 55),
                        new Color(color.getRed(), color.getGreen(), color.getBlue(), 0)}));
                g.fill(new Ellipse2D.Double(star.getX() - glow, star.getY() - glow, 2 * glow, 2 * glow));
            }
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (70 + 185 * brightness)));
            g.fill(new Ellipse2D.Double(star.getX() - size / 2, star.getY() - size / 2, size, size));
        }
        g.dispose();
        return image;
    }

    /// The band of the Milky Way, slanting across the window.
    private record Band(double middleX, double middleY, double length, double thickness) {

        private static final double ANGLE = Math.toRadians(-28);

        Band(int width, int height) {
            this(width / 2.0, height / 2.0, Math.hypot(width, height), 0.08 * Math.hypot(width, height));
        }

        /// A place in the band: anywhere along it, and mostly near its middle line.
        Point2D somewhere(Random random) {
            double along = (random.nextDouble() - 0.5) * length;
            double across = random.nextGaussian() * thickness;
            return new Point2D.Double(middleX + along * Math.cos(ANGLE) - across * Math.sin(ANGLE),
                    middleY + along * Math.sin(ANGLE) + across * Math.cos(ANGLE));
        }
    }
}
