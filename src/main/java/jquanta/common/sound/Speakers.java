package jquanta.common.sound;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.util.Optional;
import javax.sound.midi.InvalidMidiDataException;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Soundbank;
import javax.sound.midi.Synthesizer;

/// The synthesizer of Java, which turns notes into sound. All sounds of a program share one, because it takes about a second
/// to open. A computer without loudspeakers, such as the one that runs our tests, has none: then everything works, but in
/// silence.
final class Speakers {

    /// With `-Djquanta.sound=off`, there is no sound, and nothing waits for it. Our tests use this.
    static final String SETTING = "jquanta.sound";

    /// The piano and the other instruments that every Mac has. Without them, Java on a Mac uses a much simpler piano.
    private static final File INSTRUMENTS_OF_A_MAC
            = new File("/System/Library/Components/CoreAudio.component/Contents/Resources/gs_instruments.dls");

    private static Optional<Synthesizer> synthesizer;

    private Speakers() {
    }

    /// Is the sound turned off? It is on a computer without a screen too: then nobody is there to listen.
    static boolean areOff() {
        return "off".equalsIgnoreCase(System.getProperty(SETTING)) || GraphicsEnvironment.isHeadless();
    }

    /// The synthesizer, or nothing if this computer can't make sound, or the sound is off.
    static synchronized Optional<Synthesizer> open() {
        if (areOff()) {
            return Optional.empty();
        }
        if (synthesizer == null) {
            synthesizer = openSynthesizer();
        }
        return synthesizer;
    }

    private static Optional<Synthesizer> openSynthesizer() {
        try {
            Synthesizer opened = MidiSystem.getSynthesizer();
            opened.open();
            loadBetterInstruments(opened);
            return Optional.of(opened);
        } catch (MidiUnavailableException | IllegalArgumentException | SecurityException e) {
            System.err.println("This computer can't play sound now, so you hear nothing: " + e.getMessage());
            return Optional.empty();
        }
    }

    private static void loadBetterInstruments(Synthesizer opened) {
        if (!INSTRUMENTS_OF_A_MAC.canRead()) {
            return;
        }
        try {
            Soundbank better = MidiSystem.getSoundbank(INSTRUMENTS_OF_A_MAC);
            Soundbank simple = opened.getDefaultSoundbank();
            if (opened.isSoundbankSupported(better)) {
                if (simple != null) {
                    opened.unloadAllInstruments(simple);
                }
                for (Instrument instrument : Instrument.values()) {
                    load(opened, better, instrument);
                }
            }
        } catch (InvalidMidiDataException | IOException e) {
            // Then the simple instruments of Java play
        }
    }

    private static void load(Synthesizer opened, Soundbank instruments, Instrument instrument) {
        for (javax.sound.midi.Instrument each : instruments.getInstruments()) {
            if (each.getPatch().getBank() == 0 && each.getPatch().getProgram() == instrument.program()
                    && !each.toString().startsWith("Drumkit")) {
                opened.loadInstrument(each);
            }
        }
    }
}
