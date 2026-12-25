package jquanta.common.sound;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// A note as you write it. C♯4 and D♭4 are the same key of the piano, but they are on another place in sheet music.
///
/// @param letter     the letter, counted from C: C is 0 and B is 6
/// @param accidental how many keys to the right: 1 for a sharp, and -1 for a flat
/// @param octave     the octave of the piano. C4 is the C in the middle
record Pitch(int letter, int accidental, int octave) {

    private static final String LETTERS = "CDEFGAB";
    private static final int[] SEMITONES = {0, 2, 4, 5, 7, 9, 11};
    private static final int LETTER_COUNT = 7;
    private static final Pattern NAME = Pattern.compile("([A-Ga-g])(##|♯♯|x|#|♯|bb|♭♭|b|♭)?(-?\\d+)");

    /// The note with this name, such as "C4", "F#4", "F♯4", "Bb3" or "B♭3".
    static Pitch of(String name) {
        Matcher matcher = NAME.matcher(name == null ? "" : name.strip());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("I don't know the note \"" + name + "\". Write a letter from A to G, then # or b "
                    + "if you need it, and then the octave, such as \"C4\", \"F#4\" or \"Bb3\".");
        }
        String sign = matcher.group(2);
        int accidental = accidental(sign);
        int letter = LETTERS.indexOf(Character.toUpperCase(matcher.group(1).charAt(0)));
        Pitch pitch = new Pitch(letter, accidental, Integer.parseInt(matcher.group(3)));
        if (pitch.midi() < 0 || pitch.midi() > SimpleSound.HIGHEST_NOTE) {
            throw new IllegalArgumentException("The note " + name + " is too low or too high to play.");
        }
        return pitch;
    }

    static int accidental(String sign) {
        return switch (sign) {
            case "#", "♯" -> 1;
            case "##", "♯♯", "x" -> 2;
            case "b", "♭" -> -1;
            case "bb", "♭♭" -> -2;
            case null, default -> 0;
        };
    }

    /// The number of this note in a [SimpleSound].
    int midi() {
        return (octave + 1) * 12 + SEMITONES[letter] + accidental;
    }

    /// The number of its white key, without the sharp or the flat. Every next white key is one more.
    int whiteKey() {
        return octave * LETTER_COUNT + letter;
    }

    @Override
    public String toString() {
        String sign = switch (accidental) {
            case -2 -> "♭♭";
            case -1 -> "♭";
            case 1 -> "♯";
            case 2 -> "♯♯";
            default -> "";
        };
        return LETTERS.charAt(letter) + sign + octave;
    }
}
