package jquanta.common.sound;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/// The signs of sheet music, such as clefs and note heads, from the font Bravura. Its license is in Bravura-license.txt.
///
/// The numbers of the signs are those of SMuFL, a standard for music fonts. In that standard, a sign has the right size if
/// the size of the font is 4 times the distance between two lines of the staff. That distance is the unit here.
final class MusicFont {

    static final int BRACE = 0xE000;
    static final int DIGIT_0 = 0xE080;
    static final int WHOLE_HEAD = 0xE0A2;
    static final int HALF_HEAD = 0xE0A3;
    static final int BLACK_HEAD = 0xE0A4;
    static final int DOT = 0xE1E7;
    static final int FLAG_UP = 0xE240;
    static final int FLAG_DOWN = 0xE241;
    static final int FLAT = 0xE260;
    static final int NATURAL = 0xE261;
    static final int SHARP = 0xE262;
    static final int DOUBLE_SHARP = 0xE263;
    static final int DOUBLE_FLAT = 0xE264;
    static final int WHOLE_REST = 0xE4E3;
    static final int TRIPLET_3 = 0xE883;
    static final int SOFT = 0xE520;
    static final int LOUD = 0xE522;
    static final int VERY_SOFT = 0xE52B;
    static final int MEDIUM_SOFT = 0xE52C;
    static final int MEDIUM_LOUD = 0xE52D;
    static final int VERY_LOUD = 0xE52F;
    static final int HOLD_ABOVE = 0xE4C0;
    static final int HOLD_BELOW = 0xE4C1;
    /// A quarter note in the text above the music.
    static final int TEMPO_NOTE = 0xECA5;

    /// Large, so that the outlines are exact. After that, they become smaller.
    private static final float SIZE = 400;
    private static final Font FONT = read();
    private static final Map<Integer, Shape> SHAPES = new ConcurrentHashMap<>();

    private MusicFont() {
    }

    private static Font read() {
        try (InputStream file = MusicFont.class.getResourceAsStream("Bravura.otf")) {
            return Font.createFont(Font.TRUETYPE_FONT, file).deriveFont(SIZE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (FontFormatException e) {
            throw new IllegalStateException("The music font is broken", e);
        }
    }

    /// The outline of a sign, with its own zero point at 0, 0. Down is more, as on the screen.
    static Shape shape(int glyph) {
        return SHAPES.computeIfAbsent(glyph, code -> AffineTransform.getScaleInstance(4 / SIZE, 4 / SIZE).createTransformedShape(
                FONT.createGlyphVector(new FontRenderContext(null, true, true), Character.toString(code)).getOutline()));
    }

    static Shape shape(int glyph, double x, double y) {
        return AffineTransform.getTranslateInstance(x, y).createTransformedShape(shape(glyph));
    }

    static double width(int glyph) {
        return shape(glyph).getBounds2D().getMaxX();
    }

    static int accidental(int accidental) {
        return switch (accidental) {
            case -2 -> DOUBLE_FLAT;
            case -1 -> FLAT;
            case 1 -> SHARP;
            case 2 -> DOUBLE_SHARP;
            default -> NATURAL;
        };
    }
}
