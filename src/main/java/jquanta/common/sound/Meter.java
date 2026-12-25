package jquanta.common.sound;

/// How the music is counted, such as 4/4 or 6/8.
///
/// @param top    how many there are in a bar
/// @param bottom what you count: 4 for quarter notes, and 8 for eighth notes
record Meter(int top, int bottom) {

    static final Meter FOUR_FOUR = new Meter(4, 4);

    Meter {
        if (top < 1 || top > 32) {
            throw new IllegalArgumentException("A bar has between 1 and 32 counts, not " + top + ".");
        }
        if (bottom != 2 && bottom != 4 && bottom != 8 && bottom != 16) {
            throw new IllegalArgumentException("You can count notes of 1/2, 1/4, 1/8 or 1/16, not 1/" + bottom + ".");
        }
    }

    int bar() {
        return top * count();
    }

    private int count() {
        return NoteValue.WHOLE / bottom;
    }

    /// In 3/8, 6/8, 9/8 and 12/8, you feel one beat for every three counts.
    boolean isCompound() {
        return bottom >= 8 && top % 3 == 0;
    }

    /// The ticks of one beat, as you feel it.
    int beat() {
        return isCompound() ? 3 * count() : Math.min(bar(), Math.max(count(), NoteValue.QUARTER));
    }

    /// Eighth notes share a beam within this time, such as half a bar of 4/4.
    int beamOfEighths() {
        if (isCompound()) {
            return beat();
        }
        return bar() % (2 * NoteValue.QUARTER) == 0 ? 2 * NoteValue.QUARTER : bar() == 3 * NoteValue.QUARTER ? bar() : beat();
    }

    /// Shorter notes share a beam within this time.
    int beam() {
        return isCompound() ? beat() : Math.min(bar(), NoteValue.QUARTER);
    }

    int restsUpTo() {
        return isCompound() ? count() : bar() % (2 * NoteValue.QUARTER) == 0 ? NoteValue.WHOLE : NoteValue.QUARTER;
    }
}
