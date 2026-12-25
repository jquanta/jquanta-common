package jquanta.common.sound;

import java.util.stream.Collectors;
import java.util.stream.Stream;

/// How loud notes sound, from very soft to very loud. Musicians write it with one or two letters below the staff. They come
/// from Italian: *p* is piano, soft, *f* is forte, loud, and *m* is mezzo, which means half.
///
/// ```
/// sound.setLoudness(Loudness.SOFT);
/// ```
///
/// Without a choice, music is [#MEDIUM_LOUD].
public enum Loudness {

    /// Pianissimo, *pp*.
    VERY_SOFT("pp", 33, MusicFont.VERY_SOFT),
    /// Piano, *p*.
    SOFT("p", 49, MusicFont.SOFT),
    /// Mezzo piano, *mp*.
    MEDIUM_SOFT("mp", 64, MusicFont.MEDIUM_SOFT),
    /// Mezzo forte, *mf*.
    MEDIUM_LOUD("mf", 80, MusicFont.MEDIUM_LOUD),
    /// Forte, *f*.
    LOUD("f", 96, MusicFont.LOUD),
    /// Fortissimo, *ff*.
    VERY_LOUD("ff", 112, MusicFont.VERY_LOUD);

    private final String sign;
    private final int number;
    private final int glyph;

    Loudness(String sign, int number, int glyph) {
        this.sign = sign;
        this.number = number;
        this.glyph = glyph;
    }

    /// The letters in sheet music, such as "pp".
    public String sign() {
        return sign;
    }

    /// How hard the keys of a piano are pressed, from 1 to 127. These are the numbers of MIDI, which every electronic
    /// instrument uses.
    public int number() {
        return number;
    }

    /// The loudness with these letters.
    ///
    /// @param sign the letters in sheet music, such as "pp"
    /// @throws IllegalArgumentException if there is no such loudness
    public static Loudness of(String sign) {
        return Stream.of(values()).filter(loudness -> loudness.sign.equals(sign)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("There is no loudness \"" + sign + "\". Choose one of "
                        + Stream.of(values()).map(Loudness::sign).collect(Collectors.joining(", ")) + "."));
    }

    /// The number of the sign in the music font.
    int glyph() {
        return glyph;
    }
}
