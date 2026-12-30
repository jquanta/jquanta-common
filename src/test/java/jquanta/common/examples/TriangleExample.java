package jquanta.common.examples;

import jquanta.common.charts.SimpleDrawing;

import java.util.Random;

/**
 * Choose a corner of the triangle with chance, go halfway to it, and draw a dot. Do that 50,000 times. You expect a gray mess, but
 * you get the triangle of Sierpinski: triangles in triangles in triangles. Zoom in to see that it goes on. Run it to see what
 * SimpleDrawing can do.
 */
public class TriangleExample {

    private static final double[][] CORNERS = {{0, 0}, {1, 0}, {0.5, Math.sqrt(3) / 2}};

    public static void main(String[] args) {
        create().show();
    }

    /** The drawing, before it is shown. The tests use it too. */
    public static SimpleDrawing create() {
        SimpleDrawing drawing = new SimpleDrawing("Halfway to a corner, again and again");
        for (int i = 0; i <= 3; i++) {
            drawing.addPoint("The triangle", CORNERS[i % 3][0], CORNERS[i % 3][1]);
        }
        Random random = new Random();
        double x = 0;
        double y = 0;
        for (int i = 0; i < 50_000; i++) {
            double[] corner = CORNERS[random.nextInt(3)];
            x = (x + corner[0]) / 2;
            y = (y + corner[1]) / 2;
            drawing.addDot("Halfway", x, y);
        }
        drawing.allowZoom();
        return drawing;
    }
}
