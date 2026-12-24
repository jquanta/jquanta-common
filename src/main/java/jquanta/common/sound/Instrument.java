package jquanta.common.sound;

/// The instruments that a [SimpleSound] can play on.
public enum Instrument {

    /// A piano. Its notes start loud, and then slowly get softer.
    PIANO("Piano", 0),
    /// A guitar with nylon strings. Its notes get softer faster than those of a piano.
    GUITAR("Guitar", 24),
    /// Many violins, cellos and basses together. Their notes stay equally loud, so you hear clearly how the notes of a
    /// chord sound together.
    STRINGS("Strings", 48);

    private final String text;
    /// Its number in the list of General MIDI, which every synthesizer uses. That list starts at 1, and Java at 0.
    private final int program;

    Instrument(String text, int program) {
        this.text = text;
        this.program = program;
    }

    int program() {
        return program;
    }

    /// Every instrument has its own channel, so that two of them can play at the same time.
    int channel() {
        return ordinal();
    }

    /// Its name, such as "Piano".
    @Override
    public String toString() {
        return text;
    }
}
