package jquanta.common.sound;

/// The sign at the start of a staff. It tells which notes the five lines are.
public enum Clef {

    /// For high notes, such as those of a violin or the right hand on a piano. The curl is around the line of the G above the
    /// C in the middle of the piano.
    TREBLE(30, 2, 0xE050, 0),
    /// For the viola, which is lower than a violin and higher than a cello. The middle of the sign is on the line of the C in
    /// the middle of the piano.
    ALTO(24, 4, 0xE05C, -1),
    /// For low notes, such as those of a cello or the left hand on a piano. The two dots are around the line of the F below
    /// the C in the middle of the piano.
    BASS(18, 6, 0xE062, -2);

    /// The number of the white key on the lowest line. See [Pitch#whiteKey()].
    private final int lowestLine;
    /// Where the sign is, in steps above the lowest line. From a line to the space above it is one step.
    private final int step;
    private final int glyph;
    /// How many steps the sharps and flats of the key are higher than with a treble clef.
    private final int keyShift;

    Clef(int lowestLine, int step, int glyph, int keyShift) {
        this.lowestLine = lowestLine;
        this.step = step;
        this.glyph = glyph;
        this.keyShift = keyShift;
    }

    int step() {
        return step;
    }

    int glyph() {
        return glyph;
    }

    int keyShift() {
        return keyShift;
    }

    /// Where this note is, in steps above the lowest line. Below that line, it is less than 0.
    int stepOf(Pitch pitch) {
        return pitch.whiteKey() - lowestLine;
    }
}
