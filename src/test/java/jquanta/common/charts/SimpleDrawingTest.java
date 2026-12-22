package jquanta.common.charts;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

public class SimpleDrawingTest {

    private static final int FIRST = SimpleDrawing.COLORS[0].getRGB();
    private static final int SECOND = SimpleDrawing.COLORS[1].getRGB();

    @Test
    public void testRightIsRightAndUpIsUp() {
        SimpleDrawing drawing = new SimpleDrawing("");
        drawing.addDot("bottom left", 0, 0);
        drawing.addDot("top right", 10, 10);

        BufferedImage image = drawing.createImage(500, 500);
        assertEquals(FIRST, image.getRGB(50, 450));
        assertEquals(SECOND, image.getRGB(450, 50));
    }

    @Test
    public void testSameScaleInBothDirections() {
        SimpleDrawing drawing = new SimpleDrawing("");
        // A square, in a window that is much wider than high
        for (double[] corner : new double[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}, {0, 0}}) {
            drawing.addPoint("square", corner[0], corner[1]);
        }

        BufferedImage image = drawing.createImage(1000, 500);
        assertEquals(FIRST, image.getRGB(300, 250));
        assertEquals(FIRST, image.getRGB(700, 250));
        assertEquals(FIRST, image.getRGB(500, 50));
        assertEquals(FIRST, image.getRGB(500, 450));
        assertNotEquals(FIRST, image.getRGB(500, 250));
    }

    @Test
    public void testEmptyOrOnePoint() {
        SimpleDrawing drawing = new SimpleDrawing("");
        assertNotNull(drawing.createImage(200, 200));
        drawing.addDot("one", 7, 7);
        assertEquals(FIRST, drawing.createImage(200, 200).getRGB(100, 100));
    }

    @Test
    public void testTheWindowShowsTheDrawingAsLargeAsTheWindow() {
        SimpleDrawing drawing = new SimpleDrawing("");
        drawing.addDot("bottom left", 0, 0);
        drawing.addDot("top right", 10, 10);

        for (int[] size : new int[][] {{500, 500}, {900, 300}}) {
            BufferedImage window = SimpleAnimationTest.painted(drawing.inside(), size[0], size[1]);
            assertTrue(SimpleAnimationTest.sameImage(drawing.createImage(size[0], size[1]), window));
        }
    }

    @Test
    public void testImpossiblePointIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new SimpleDrawing("").addPoint("line", Double.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> new SimpleDrawing("").addDot("dot", 1, Double.POSITIVE_INFINITY));
    }
}
