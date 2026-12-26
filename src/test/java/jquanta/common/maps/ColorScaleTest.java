package jquanta.common.maps;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ColorScaleTest {

    @Test
    public void testFirstAndLastColor() {
        ColorScale scale = ColorScale.of(0, 500, "people");
        assertEquals(new Color(0xFDE725), scale.color(0));
        assertEquals(new Color(0x440154), scale.color(500));
        assertEquals(scale.color(0), scale.color(-3), "outside the scale, it is the first color");
        assertEquals(scale.color(500), scale.color(Double.POSITIVE_INFINITY), "outside the scale, it is the last color");
    }

    /** So it also works in gray, and for people who see fewer colors. */
    @Test
    public void testAHigherNumberIsAlwaysDarker() {
        for (ColorScale scale : List.of(ColorScale.of(0, 100, ""), ColorScale.water(0, 100, ""))) {
            for (int i = 1; i <= 100; i++) {
                assertTrue(luminance(scale.color(i)) < luminance(scale.color(i - 1)), "at " + i);
            }
        }
    }

    /** How light a color is, from 0 to 1: https://www.w3.org/TR/WCAG21/#dfn-relative-luminance. */
    private static double luminance(Color color) {
        return 0.2126 * linear(color.getRed()) + 0.7152 * linear(color.getGreen()) + 0.0722 * linear(color.getBlue());
    }

    private static double linear(int part) {
        double value = part / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    @Test
    public void testTextsInTheLegend() {
        ColorScale scale = ColorScale.of(0, 1500, "people");
        assertEquals("0", scale.lowest(0));
        assertEquals("0 or less", scale.lowest(-1));
        assertEquals("1 500 people", scale.highest(1500));
        assertEquals("1 500 people or more", scale.highest(1501));
        assertEquals("-2.5", ColorScale.of(-2.5, 0.5, "m").lowest(0));
        assertEquals("0.5", ColorScale.of(-2.5, 0.5, "").highest(0));
    }

    @Test
    public void testImpossibleScalesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> ColorScale.of(5, 5, "m"));
        assertThrows(IllegalArgumentException.class, () -> ColorScale.of(5, 1, "m"));
        assertThrows(IllegalArgumentException.class, () -> ColorScale.of(0, Double.NaN, "m"));
        assertThrows(IllegalArgumentException.class, () -> ColorScale.of(0, Double.POSITIVE_INFINITY, "m"));
        assertThrows(IllegalArgumentException.class, () -> ColorScale.of(0, 1, "m").color(Double.NaN));
    }
}
