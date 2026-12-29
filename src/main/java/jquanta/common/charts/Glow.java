package jquanta.common.charts;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/// A cloud of thousands of points in space, drawn as light: where many points are close together, it is brighter. So you see
/// where something is often, and where it is almost never.
final class Glow {

    /// The light is calculated for blocks of this many pixels. That is faster, and a cloud has no sharp edges anyway.
    private static final int BLOCK = 2;
    /// How bright the brightest part of the cloud is, before it is squeezed between dark and white.
    private static final double BRIGHTEST = 3;
    /// This part of the blocks with light may be brighter than that.
    private static final double GLARE = 0.006;
    private static final double MOST_POINTS = 0.97;

    private final float[] x;
    private final float[] y;
    private final float[] z;
    /// Almost all points are less than this far from the middle, in meters. Only a few are farther away.
    final double radius;

    Glow(double[] x, double[] y, double[] z) {
        this.x = floats(x);
        this.y = floats(y);
        this.z = floats(z);
        double[] distances = new double[x.length];
        for (int i = 0; i < x.length; i++) {
            distances[i] = Math.sqrt(x[i] * x[i] + y[i] * y[i] + z[i] * z[i]);
        }
        Arrays.sort(distances);
        radius = distances[(int) (MOST_POINTS * (distances.length - 1))];
    }

    private static float[] floats(double[] numbers) {
        float[] floats = new float[numbers.length];
        for (int i = 0; i < numbers.length; i++) {
            floats[i] = (float) numbers[i];
        }
        return floats;
    }

    /// Turns a point into the place on the screen, as x and y in pixels, or false if you can't see it.
    interface Eye {
        boolean see(double x, double y, double z, double[] pixel);
    }

    /// Draws the light.
    ///
    /// @param strength 1 is normal, and 0 is invisible
    void draw(Graphics2D g, int width, int height, Eye eye, Color color, double strength) {
        if (strength <= 0) {
            return;
        }
        int columns = width / BLOCK + 2;
        int rows = height / BLOCK + 2;
        float[] light = new float[columns * rows];
        double[] pixel = new double[2];
        for (int i = 0; i < x.length; i++) {
            if (!eye.see(x[i], y[i], z[i], pixel)) {
                continue;
            }
            double column = pixel[0] / BLOCK;
            double row = pixel[1] / BLOCK;
            int left = (int) Math.floor(column);
            int top = (int) Math.floor(row);
            if (left < 0 || top < 0 || left >= columns - 1 || top >= rows - 1) {
                continue;
            }
            // Shared by the four blocks around it, so a point moves smoothly
            float right = (float) (column - left);
            float down = (float) (row - top);
            int at = top * columns + left;
            light[at] += (1 - right) * (1 - down);
            light[at + 1] += right * (1 - down);
            light[at + columns] += (1 - right) * down;
            light[at + columns + 1] += right * down;
        }
        for (int i = 0; i < 3; i++) {
            soften(light, columns, rows);
        }
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(picture(light, columns, rows, color, strength), AffineTransform.getScaleInstance(BLOCK, BLOCK), null);
    }

    private static BufferedImage picture(float[] light, int columns, int rows, Color color, double strength) {
        double most = brightest(light);
        BufferedImage picture = new BufferedImage(columns, rows, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) picture.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < light.length; i++) {
            if (light[i] > 0) {
                double bright = 1 - Math.exp(-BRIGHTEST * light[i] / most);
                // The brightest part is almost white, like a flame
                double white = 0.75 * Math.pow(bright, 4);
                int alpha = (int) (255 * Math.clamp(strength * Math.pow(bright, 0.8), 0, 1));
                pixels[i] = alpha << 24 | whiter(color.getRed(), white) << 16 | whiter(color.getGreen(), white) << 8
                        | whiter(color.getBlue(), white);
            }
        }
        return picture;
    }

    private static int whiter(int color, double part) {
        return (int) (color + part * (255 - color));
    }

    /// The light of the brightest blocks, but without the very few that are brighter still.
    private static double brightest(float[] light) {
        float[] sorted = light.clone();
        Arrays.sort(sorted);
        int dark = 0;
        while (dark < sorted.length && sorted[dark] <= 0) {
            dark++;
        }
        if (dark == sorted.length) {
            return 1;
        }
        return sorted[(int) (sorted.length - 1 - GLARE * (sorted.length - dark))];
    }

    /// Every block gets the average of itself and its neighbors, from left to right and then from top to bottom.
    private static void soften(float[] light, int columns, int rows) {
        float[] copy = light.clone();
        for (int row = 1; row < rows - 1; row++) {
            for (int at = row * columns + 1; at < (row + 1) * columns - 1; at++) {
                copy[at] = (light[at - 1] + 2 * light[at] + light[at + 1]) / 4;
            }
        }
        for (int at = columns; at < light.length - columns; at++) {
            light[at] = (copy[at - columns] + 2 * copy[at] + copy[at + columns]) / 4;
        }
    }
}
