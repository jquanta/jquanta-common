package jquanta.common.examples;

import jquanta.common.sound.Instrument;
import jquanta.common.sound.SimpleSound;

/// Four chords that thousands of songs use, on three instruments: C, G, A minor and F.
public class SoundExample {

    public static void main(String[] args) {
        for (Instrument instrument : Instrument.values()) {
            System.out.println(instrument);
            SimpleSound sound = new SimpleSound(instrument, 120);
            sound.add(2, 48, 60, 64, 67);
            sound.add(2, 43, 59, 62, 67);
            sound.add(2, 45, 60, 64, 69);
            sound.add(2, 41, 60, 65, 69);
            sound.play();
        }
    }
}
