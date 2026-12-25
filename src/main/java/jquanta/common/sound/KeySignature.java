package jquanta.common.sound;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// The sharps or flats at the start of every line, such as one sharp for G major and E minor.
///
/// @param fifths the number of sharps, or less than 0 for the number of flats. Every sharp more is a fifth higher on the
///               piano: C, G, D, A, and so on
record KeySignature(int fifths) {

    static final KeySignature NONE = new KeySignature(0);

    private static final int MOST = 7;
    /// The letters in the order in which they get a sharp. Backwards, it is the order of the flats.
    private static final int[] SHARPS = {3, 0, 4, 1, 5, 2, 6};
    /// Where the sharps and flats are with a treble clef, in steps above the lowest line.
    private static final int[] SHARP_STEPS = {8, 5, 9, 6, 3, 7, 4};
    private static final int[] FLAT_STEPS = {4, 7, 3, 6, 2, 5, 1};
    private static final Pattern NAME = Pattern.compile("([A-G])(#|♯|b|♭)?\\s*(m|minor|major)?");

    /// The signature of a key with this name, such as "D", "Bb", "Em" or "E minor".
    static KeySignature of(String name) {
        Matcher matcher = NAME.matcher(name == null ? "" : name.strip());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("I don't know the key \"" + name + "\". Write for example \"D\" or \"Bb\", and "
                    + "\"Em\" for E minor.");
        }
        int letter = "CDEFGAB".indexOf(matcher.group(1));
        boolean minor = matcher.group(3) != null && !matcher.group(3).equals("major");
        int fifths = fifthsFromC(letter, Pitch.accidental(matcher.group(2))) - (minor ? 3 : 0);
        if (Math.abs(fifths) > MOST) {
            throw new IllegalArgumentException("The key " + name + " needs " + Math.abs(fifths) + (fifths > 0 ? " sharps" : " flats")
                    + ", and nobody writes more than " + MOST + ". The same key of the piano has a simpler name.");
        }
        return new KeySignature(fifths);
    }

    /// How many fifths this name is from C, such as 1 for G and -1 for F.
    private static int fifthsFromC(int letter, int accidental) {
        for (int i = 0; i < SHARPS.length; i++) {
            if (SHARPS[i] == letter) {
                return i - 1 + SHARPS.length * accidental;
            }
        }
        throw new IllegalArgumentException("There is no letter " + letter + ".");
    }

    int count() {
        return Math.abs(fifths);
    }

    boolean hasSharps() {
        return fifths > 0;
    }

    /// Where sharp or flat number i is with a treble clef, in steps above the lowest line.
    int step(int i) {
        return hasSharps() ? SHARP_STEPS[i] : FLAT_STEPS[i];
    }

    /// What this key does with a letter: 1 if it has a sharp, -1 if it has a flat, and else 0.
    int accidentalOf(int letter) {
        for (int i = 0; i < count(); i++) {
            if (SHARPS[hasSharps() ? i : MOST - 1 - i] == letter) {
                return Integer.signum(fifths);
            }
        }
        return 0;
    }

    /// Finds the usual name for a key of the piano. Notes of the scale keep their name. The others get the name that you meet
    /// most: in C, those are C♯, E♭, F♯, G♯ and B♭.
    Pitch spell(int midi) {
        for (int distance = fifths - 3; distance <= fifths + 8; distance++) {
            if (Math.floorMod(distance * 7, 12) == Math.floorMod(midi, 12)) {
                int letter = SHARPS[Math.floorMod(distance + 1, MOST)];
                int accidental = Math.floorDiv(distance + 1, MOST);
                int whiteKey = new Pitch(letter, 0, 0).midi();
                return new Pitch(letter, accidental, Math.floorDiv(midi - accidental - whiteKey, 12));
            }
        }
        throw new IllegalStateException("Twelve names, but none for the note " + midi + ".");
    }
}
