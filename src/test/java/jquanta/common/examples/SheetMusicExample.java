package jquanta.common.examples;

import jquanta.common.sound.Clef;
import jquanta.common.sound.Loudness;
import jquanta.common.sound.SheetMusic;

import java.awt.Color;

/// The start of the Ode to Joy, from the ninth symphony of Beethoven (1824). The left hand is simpler than his music.
public class SheetMusicExample {

    public static void main(String[] args) {
        SheetMusic music = new SheetMusic("Ode to Joy", 120);
        music.setKey("D");
        SheetMusic.Staff right = music.addStaff(Clef.TREBLE);
        SheetMusic.Staff left = music.addStaff(Clef.BASS);

        // Soft at first, and louder during the second line
        for (SheetMusic.Staff staff : new SheetMusic.Staff[] {right, left}) {
            staff.setLoudnessAt(0, Loudness.SOFT);
            staff.changeLoudnessAt(16, 8, Loudness.LOUD);
        }

        for (int line = 0; line < 2; line++) {
            for (String note : "F#4 F#4 G4 A4 A4 G4 F#4 E4 D4 D4 E4 F#4".split(" ")) {
                right.add(1, note);
            }
            // The first time, the melody asks a question. The second time, it answers
            right.add(1.5, line == 0 ? "F#4" : "E4");
            right.add(0.5, line == 0 ? "E4" : "D4");
            right.add(2, line == 0 ? "E4" : "D4");
        }
        right.setColor(12, 4, new Color(0x1F5FA8));
        right.setColor(28, 4, new Color(0x1F7A4D));

        double[] beats = {4, 4, 4, 2, 2, 4, 4, 4, 2, 2};
        String[] chords = {"D", "A7", "D", "D", "A7", "D", "A7", "D", "A7", "D"};
        for (int i = 0; i < chords.length; i++) {
            music.addText(left.beats(), chords[i]);
            if (chords[i].equals("D")) {
                left.add(beats[i], "D3", "F#3", "A3");
            } else {
                left.add(beats[i], "C#3", "G3", "A3");
            }
        }
        music.show();
    }
}
