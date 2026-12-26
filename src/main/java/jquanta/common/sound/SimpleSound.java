package jquanta.common.sound;

import java.util.ArrayList;
import java.util.List;
import javax.sound.midi.InvalidMidiDataException;
import javax.sound.midi.MetaMessage;
import javax.sound.midi.MidiEvent;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Sequence;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;
import javax.sound.midi.Track;

/// Plays notes in three steps: create it, add notes, play it.
///
/// ```
/// SimpleSound sound = new SimpleSound(Instrument.PIANO, 100);
/// sound.add(4, 60, 64, 67);      // a chord of 3 notes, 4 beats long
/// sound.add(1, 72);              // then one note, 1 beat long
/// sound.play();
/// ```
///
/// Every note is a number, just like the keys of a piano from left to right: 60 is the C in the middle of the piano, and 61
/// is the next key, a black one. These are the numbers of MIDI, which every electronic instrument uses.
///
/// Can this computer not make sound? Then everything works, but you hear nothing.
public final class SimpleSound {

    /// The highest number that a note can have. The lowest is 0.
    public static final int HIGHEST_NOTE = 127;

    private static final int TICKS_PER_BEAT = 480;
    private static final int HIGHEST_LOUDNESS = 127;
    private static final int TEMPO_MESSAGE = 0x51;
    /// The last note rings a little longer than it lasts.
    private static final long RINGING_MILLIS = 1200;

    private final Instrument instrument;
    private final double beatsPerMinute;
    private final List<Tone> tones = new ArrayList<>();
    private double end;
    /// How hard the keys are pressed for the next notes, from 1 to 127.
    private int loudness = Loudness.MEDIUM_LOUD.number();

    private Sequencer sequencer;
    private Thread untilTheEnd;
    private boolean started;
    /// The moment when the first beat sounds, on the clock of [System#nanoTime()].
    private long startNanos;

    /// One note, from a beat until some beats later.
    record Tone(int note, double start, double beats, int loudness) {
    }

    /// Makes a sound without notes.
    ///
    /// @param instrument     what plays the notes
    /// @param beatsPerMinute how fast it goes. Most pop songs have between 90 and 130 beats per minute
    /// @throws IllegalArgumentException if the number of beats is not between 10 and 500
    public SimpleSound(Instrument instrument, double beatsPerMinute) {
        if (instrument == null) {
            throw new IllegalArgumentException("A sound needs an instrument, such as Instrument.PIANO.");
        }
        if (!(beatsPerMinute >= 10 && beatsPerMinute <= 500)) {
            throw new IllegalArgumentException("A sound needs between 10 and 500 beats per minute, not " + beatsPerMinute + ".");
        }
        this.instrument = instrument;
        this.beatsPerMinute = beatsPerMinute;
    }

    /// Chooses how loud the notes are that you add after this. Without it, they are [Loudness#MEDIUM_LOUD].
    ///
    /// ```
    /// sound.setLoudness(Loudness.VERY_SOFT);
    /// sound.add(1, 60);
    /// sound.setLoudness(Loudness.VERY_LOUD);
    /// sound.add(1, 60);              // the same note, but loud
    /// ```
    public synchronized void setLoudness(Loudness loudness) {
        if (loudness == null) {
            throw new IllegalArgumentException("Choose a loudness, such as Loudness.SOFT.");
        }
        this.loudness = loudness.number();
    }

    /// Chooses how loud the notes are that you add after this, in small steps. So music can get louder little by little.
    ///
    /// @param loudness from 1, which you almost can't hear, to 127. [Loudness#number()] gives the numbers of soft and loud
    /// @throws IllegalArgumentException if it is not between 1 and 127
    public synchronized void setLoudness(int loudness) {
        if (loudness < 1 || loudness > HIGHEST_LOUDNESS) {
            throw new IllegalArgumentException("The loudness is a number from 1 to " + HIGHEST_LOUDNESS + ", not " + loudness
                    + ".");
        }
        this.loudness = loudness;
    }

    /// Adds notes that sound together, after everything that is there already. With one note, you make a melody. With three
    /// or more, you make a chord.
    ///
    /// @param beats how long they sound
    /// @param notes their numbers. 60 is the C in the middle of the piano
    /// @throws IllegalArgumentException if a note is not between 0 and 127, or the number of beats is not more than 0
    public synchronized void add(double beats, int... notes) {
        addAt(end, beats, notes);
    }

    /// Adds notes at a beat that you choose. So a melody can sound at the same time as the chords.
    ///
    /// @param start the beat at which they start. The music starts at beat 0
    /// @param beats how long they sound
    /// @param notes their numbers. 60 is the C in the middle of the piano
    /// @throws IllegalArgumentException if a note is not between 0 and 127, the start is less than 0, or the number of beats
    ///                                  is not more than 0
    public synchronized void addAt(double start, double beats, int... notes) {
        if (!(start >= 0 && Double.isFinite(start))) {
            throw new IllegalArgumentException("The music starts at beat 0, so a note can't start at beat " + start + ".");
        }
        checkBeats(beats);
        if (notes.length == 0) {
            throw new IllegalArgumentException("There are no notes. Do you want silence? Then use addRest.");
        }
        for (int note : notes) {
            if (note < 0 || note > HIGHEST_NOTE) {
                throw new IllegalArgumentException("A note has a number from 0 to " + HIGHEST_NOTE + ", not " + note + ".");
            }
        }
        for (int note : notes) {
            tones.add(new Tone(note, start, beats, loudness));
        }
        end = Math.max(end, start + beats);
    }

    /// Adds silence, after everything that is there already. Musicians call this a rest.
    ///
    /// @param beats how long it is silent
    /// @throws IllegalArgumentException if the number of beats is not more than 0
    public synchronized void addRest(double beats) {
        checkBeats(beats);
        end += beats;
    }

    private static void checkBeats(double beats) {
        if (!(beats > 0 && Double.isFinite(beats))) {
            throw new IllegalArgumentException("Notes and rests last more than 0 beats, not " + beats + ".");
        }
    }

    /// How long all the music lasts, in beats.
    public synchronized double beats() {
        return end;
    }

    /// Plays everything, and waits until it is done. So the next line of your program runs after the last beat.
    public void play() {
        start();
        if (Speakers.areOff()) {
            stop();
            return;
        }
        try {
            while (isPlaying()) {
                Thread.sleep(5);
            }
        } catch (InterruptedException e) {
            stop();
            Thread.currentThread().interrupt();
        }
    }

    /// Starts to play, and doesn't wait. So your program can do something during the music, such as show where it is, with
    /// [#beat()]. If it plays already, it starts again from beat 0.
    public void start() {
        Synthesizer synthesizer = Speakers.open().orElse(null);
        synchronized (this) {
            stop();
            long latency = synthesizer == null ? 0 : synthesizer.getLatency() * 1000;
            if (synthesizer != null && !tones.isEmpty()) {
                startSequencer(synthesizer);
            }
            startNanos = System.nanoTime() + latency;
            started = true;
            keepTheProgramRunning(latency);
        }
    }

    private void startSequencer(Synthesizer synthesizer) {
        try {
            sequencer = MidiSystem.getSequencer(false);
            sequencer.getTransmitter().setReceiver(synthesizer.getReceiver());
            sequencer.setSequence(sequence());
            sequencer.open();
            sequencer.start();
        } catch (MidiUnavailableException | InvalidMidiDataException e) {
            System.err.println("This computer can't play sound now, so you hear nothing: " + e.getMessage());
            sequencer = null;
        }
    }

    /// Java stops a program when its main method is done, also in the middle of a song. This thread prevents that.
    private void keepTheProgramRunning(long latency) {
        if (Speakers.areOff()) {
            return;
        }
        long millis = latency / 1_000_000 + (long) (end * 60_000 / beatsPerMinute) + RINGING_MILLIS;
        Sequencer mine = sequencer;
        untilTheEnd = Thread.ofPlatform().daemon(false).name("jquanta-sound").start(() -> {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException e) {
                // Somebody called stop
            }
            if (mine != null) {
                mine.close();
            }
        });
    }

    /// Stops the music now.
    public synchronized void stop() {
        boolean wasPlaying = isPlaying();
        started = false;
        if (untilTheEnd != null) {
            untilTheEnd.interrupt();
            untilTheEnd = null;
        }
        if (sequencer != null) {
            sequencer.close();
            sequencer = null;
            if (wasPlaying) {
                Speakers.open().ifPresent(synthesizer ->
                        synthesizer.getChannels()[instrument.channel()].allNotesOff());
            }
        }
    }

    /// Is the music playing now?
    public synchronized boolean isPlaying() {
        return started && beat() < end;
    }

    /// Where the music is now, in beats from the start. This is 0 before the first beat sounds, and never more than
    /// [#beats()]. An animation can use it to move together with the music.
    public synchronized double beat() {
        if (!started) {
            return 0;
        }
        double seconds = (System.nanoTime() - startNanos) / 1e9;
        return Math.clamp(seconds * beatsPerMinute / 60, 0, end);
    }

    /// The notes that sound at this beat, from low to high, such as 60, 64 and 67. An animation can use it to show which keys
    /// are down.
    ///
    /// @param beat a beat, counted from the start. [#beat()] is the beat of now
    public synchronized List<Integer> notesAt(double beat) {
        return tones.stream().filter(tone -> beat >= tone.start && beat < tone.start + tone.beats)
                .map(Tone::note).distinct().sorted().toList();
    }

    /// Everything as MIDI messages: press these keys now, release them later.
    synchronized Sequence sequence() throws InvalidMidiDataException {
        Sequence sequence = new Sequence(Sequence.PPQ, TICKS_PER_BEAT);
        Track track = sequence.createTrack();
        int microsPerBeat = (int) Math.round(60_000_000 / beatsPerMinute);
        byte[] tempo = {(byte) (microsPerBeat >> 16), (byte) (microsPerBeat >> 8), (byte) microsPerBeat};
        track.add(new MidiEvent(new MetaMessage(TEMPO_MESSAGE, tempo, tempo.length), 0));
        int channel = instrument.channel();
        track.add(new MidiEvent(new ShortMessage(ShortMessage.PROGRAM_CHANGE, channel, instrument.program(), 0), 0));
        for (Tone tone : tones) {
            long on = tick(tone.start);
            long off = tick(tone.start + tone.beats);
            // One tick earlier, so that the same note can be played again right after it
            off = Math.max(on + 1, off - 1);
            track.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_ON, channel, tone.note, tone.loudness), on));
            track.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_OFF, channel, tone.note, 0), off));
        }
        return sequence;
    }

    private static long tick(double beat) {
        return Math.round(beat * TICKS_PER_BEAT);
    }
}
