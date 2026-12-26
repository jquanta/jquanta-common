package jquanta.common.maps;

import java.awt.*;
import java.util.List;
import java.util.Locale;

/// Gives every number a color, from light for a low number to dark for a high number. For a [GeoGrid] on a map.
///
/// ```
/// ColorScale depth = ColorScale.water(0, 6, "m");
/// Color color = depth.color(2.5);
/// ```
///
/// A higher number is always darker. So the map is also right for people who are color-blind, and when you print it in gray.
/// Numbers outside the scale get the first or the last color.
public final class ColorScale {

    /// Viridis, by Nathaniel J. Smith, Stefan van der Walt and Eric Firing, from light to dark. They gave it away (CC0):
    /// https://github.com/BIDS/colormap. These are nine of its 256 colors.
    private static final List<Color> VIRIDIS = List.of(
            new Color(0xFDE725), new Color(0xAADC32), new Color(0x5CC863), new Color(0x27AD81), new Color(0x21918C),
            new Color(0x2C728E), new Color(0x3B528B), new Color(0x472D7B), new Color(0x440154));
    private static final List<Color> WATER = List.of(new Color(0xCFE8F7), new Color(0x3F8FCF), new Color(0x0B2A66));

    private static final int STEPS = 256;

    private final double from;
    private final double to;
    private final String unit;
    /// All colors, from the lowest number to the highest one. A map needs a color for millions of pixels.
    private final int[] table = new int[STEPS];

    private ColorScale(double from, double to, String unit, List<Color> colors) {
        if (!(from < to && Double.isFinite(to - from))) {
            throw new IllegalArgumentException("A scale goes from a low to a high number, not from " + from + " to " + to);
        }
        this.from = from;
        this.to = to;
        this.unit = unit;
        for (int i = 0; i < STEPS; i++) {
            double place = i * (colors.size() - 1.0) / (STEPS - 1);
            int before = Math.min((int) place, colors.size() - 2);
            table[i] = mix(colors.get(before), colors.get(before + 1), place - before).getRGB();
        }
    }

    /// A scale from yellow, through green and blue, to purple. It is good for everything that you count or measure.
    ///
    /// @param from the number with the lightest color
    /// @param to   the number with the darkest color
    /// @param unit what the numbers are, such as "m" or "people". It is in the legend
    public static ColorScale of(double from, double to, String unit) {
        return new ColorScale(from, to, unit, VIRIDIS);
    }

    /// A scale from light blue to dark blue, for the depth of water.
    ///
    /// @param from the number with the lightest color
    /// @param to   the number with the darkest color
    /// @param unit what the numbers are, such as "m". It is in the legend
    public static ColorScale water(double from, double to, String unit) {
        return new ColorScale(from, to, unit, WATER);
    }

    /// The color of this number.
    ///
    /// @throws IllegalArgumentException if it is not a number (NaN)
    public Color color(double value) {
        if (Double.isNaN(value)) {
            throw new IllegalArgumentException("There is no color for something that is not a number");
        }
        return new Color(rgb(value));
    }

    /// The color at a part of the scale, from 0 to 1.
    Color colorAt(double part) {
        return color(from + part * (to - from));
    }

    int rgb(double value) {
        return table[(int) Math.rint(Math.clamp((value - from) / (to - from), 0, 1) * (STEPS - 1))];
    }

    /// The text at the light side of the legend, for a grid with this lowest number.
    String lowest(double lowest) {
        return number(from) + (lowest < from ? " or less" : "");
    }

    /// The text at the dark side of the legend, for a grid with this highest number.
    String highest(double highest) {
        return (number(to) + " " + unit).strip() + (highest > to ? " or more" : "");
    }

    private static String number(double value) {
        return value == Math.rint(value) && Math.abs(value) < 1e15
                ? String.format(Locale.ROOT, "%,d", (long) value).replace(',', ' ') : Double.toString(value);
    }

    private static Color mix(Color a, Color b, double part) {
        return new Color(mix(a.getRed(), b.getRed(), part), mix(a.getGreen(), b.getGreen(), part), mix(a.getBlue(), b.getBlue(), part));
    }

    private static int mix(int a, int b, double part) {
        return (int) Math.rint(a + (b - a) * part);
    }
}
