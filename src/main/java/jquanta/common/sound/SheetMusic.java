package jquanta.common.sound;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.DoubleSupplier;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;

/// Writes music on paper, the way musicians read it, and plays it. Three steps: create it, add notes, show it.
///
/// ```
/// SheetMusic music = new SheetMusic("Ode to Joy", 100);
/// music.add(1, "E4");             // one note, 1 beat long
/// music.add(1, "E4");
/// music.add(2, "C4", "F4");       // two notes together, 2 beats long
/// music.show();
/// ```
///
/// You write a note as its letter and its octave: "C4" is the C in the middle of the piano. A sharp is "F#4", and a flat is
/// "Bb3". Numbers work too, just like in a [SimpleSound]: 60 is C4.
///
/// One beat is always a quarter note. You don't have to think about bar lines, beams, stems, rests and ties: they come by
/// themselves. While the music plays, the notes that you hear are red.
///
/// Music can be soft or loud, and get louder little by little. See [#setLoudness(Loudness)] and
/// [#changeLoudness(double, Loudness)].
///
/// Music for two hands, or for more instruments, has more than one staff. Add them with [#addStaff(Clef)].
public final class SheetMusic {

    private static final Color NOW = new Color(0xC8452F);
    private static final Color BAND = new Color(0xFBE3C0);
    // Not WIDTH and HEIGHT: every part of a window has those already, and they mean something else
    private static final int WINDOW_WIDTH = 1100;
    private static final int WINDOW_HEIGHT = 720;
    /// The distance between two lines of a staff, in pixels.
    private static final double SIZE = 8;
    private static final double SMALLEST = 4;
    private static final double LARGEST = 24;
    private static final double ZOOM = 1.2;
    private static final int MILLIS_PER_PICTURE = 25;
    private static final int MIDDLE_C = 60;

    /// A note, as a name or only as a number.
    private record Name(int midi, Pitch pitch) {
    }

    private record Added(double start, double beats, List<Name> names, boolean held) {

        double end() {
            return start + beats;
        }
    }

    private record Colored(double start, double beats, Color color) {
    }

    /// From here on, the music is this loud. With beats, it gets there little by little.
    private record LoudnessChange(double start, double beats, Loudness to) {

        double end() {
            return start + beats;
        }

        /// How loud it is at a beat after the start, if it was this loud before.
        double number(double before, double beat) {
            return beat >= end() ? to.number() : before + (to.number() - before) * (beat - start) / beats;
        }
    }

    private final String title;
    private final double beatsPerMinute;
    private final List<Staff> staves = new ArrayList<>();
    private final List<Engraver.Words> words = new ArrayList<>();
    private Instrument instrument = Instrument.PIANO;
    private Meter meter = Meter.FOUR_FOUR;
    private KeySignature key = KeySignature.NONE;
    private double upbeat;
    private boolean endLine = true;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;

    /// Makes sheet music without notes.
    ///
    /// @param title          the name above the music
    /// @param beatsPerMinute how many quarter notes there are in a minute. Most pop songs have between 90 and 130
    /// @throws IllegalArgumentException if the number of beats is not between 10 and 500
    public SheetMusic(String title, double beatsPerMinute) {
        this.title = title;
        this.beatsPerMinute = beatsPerMinute;
        // It checks the number of beats
        new SimpleSound(instrument, beatsPerMinute);
    }

    /// Chooses how the music is counted, such as 3 and 4 for a waltz. Without this, it is 4/4: four quarter notes in a bar.
    ///
    /// @param counts how many there are in a bar
    /// @param note   what you count: 4 for quarter notes, and 8 for eighth notes. An eighth note is half a beat
    /// @throws IllegalArgumentException if there is no such time
    public void setTime(int counts, int note) {
        notShownYet();
        meter = new Meter(counts, note);
    }

    /// Chooses the key, such as "D", "Bb" or "Em" for E minor. It gets its sharps or flats at the start of every line. Without
    /// this, there are none.
    ///
    /// @throws IllegalArgumentException if there is no such key
    public void setKey(String key) {
        notShownYet();
        this.key = KeySignature.of(key);
    }

    /// Lets the music start with a short bar, as "Happy birthday" does. Musicians call this an upbeat.
    ///
    /// @param beats how many beats come before the first whole bar
    /// @throws IllegalArgumentException if it is less than 0, or sheet music can't show it
    public void setUpbeat(double beats) {
        notShownYet();
        if (!(beats >= 0 && Double.isFinite(beats))) {
            throw new IllegalArgumentException("An upbeat has 0 beats or more, not " + beats + ".");
        }
        NoteValue.ticksOf(beats);
        upbeat = beats;
    }

    /// Shows a normal bar line at the end. Use this if you show only a part of a piece, so the music goes on after it. Without
    /// this, there is a thick line, which means that the music is over.
    public void noEndLine() {
        notShownYet();
        endLine = false;
    }

    /// Chooses the instrument. Without this, it is a piano. In the window, you can still choose another one.
    public void setInstrument(Instrument instrument) {
        notShownYet();
        this.instrument = instrument;
    }

    /// Adds a staff below those that are there already. For the piano, the first one has a treble clef for the right hand, and
    /// the second one a bass clef for the left hand.
    ///
    /// @return the staff, to add notes to it
    public Staff addStaff(Clef clef) {
        return addStaff("", clef);
    }

    /// Adds a staff with a name, such as "Violin 1".
    ///
    /// @return the staff, to add notes to it
    public Staff addStaff(String name, Clef clef) {
        notShownYet();
        if (clef == null) {
            throw new IllegalArgumentException("A staff needs a clef, such as Clef.TREBLE.");
        }
        Staff staff = new Staff(name, clef);
        staves.add(staff);
        return staff;
    }

    /// Adds notes that sound together, after everything that is there already. This is for music with one staff. Notes around
    /// and above the middle of the piano get a treble clef, and low notes a bass clef.
    ///
    /// @param beats how long they sound
    /// @param notes their names, such as "C4", "F#4" or "Bb3"
    /// @throws IllegalArgumentException if a note doesn't exist, or sheet music has no note of this length
    public void add(double beats, String... notes) {
        only().add(beats, notes);
    }

    /// Adds notes that sound together, after everything that is there already. This is for music with one staff.
    ///
    /// @param beats how long they sound
    /// @param notes their numbers. 60 is the C in the middle of the piano
    /// @throws IllegalArgumentException if a note doesn't exist, or sheet music has no note of this length
    public void add(double beats, int... notes) {
        only().add(beats, notes);
    }

    /// Adds silence, after everything that is there already. This is for music with one staff.
    ///
    /// @param beats how long it is silent
    /// @throws IllegalArgumentException if sheet music has no rest of this length
    public void addRest(double beats) {
        only().addRest(beats);
    }

    /// Puts a hold sign above the notes or the rest that you added last: a bow with a dot below it. Musicians call it a fermata.
    /// This is for music with one staff. See [Staff#hold()].
    ///
    /// @throws IllegalStateException if there is nothing yet
    public void hold() {
        only().hold();
    }

    /// Chooses how loud the music is from here on, and writes that below the staff. Without it, the music is
    /// [Loudness#MEDIUM_LOUD]. This is for music with one staff.
    ///
    /// ```
    /// music.setLoudness(Loudness.SOFT);
    /// music.add(1, "C4");
    /// ```
    public void setLoudness(Loudness loudness) {
        only().setLoudness(loudness);
    }

    /// Lets the music get louder or softer, little by little, during the next beats. On paper, that is a long sign below the
    /// staff that opens or closes. Musicians call it a crescendo or a diminuendo. This is for music with one staff.
    ///
    /// ```
    /// music.setLoudness(Loudness.SOFT);
    /// music.changeLoudness(4, Loudness.LOUD);     // during the next 4 beats
    /// music.add(1, "C4");
    /// ```
    ///
    /// @param beats how long it takes
    /// @param to    how loud the music is after that
    /// @throws IllegalArgumentException if the number of beats is not more than 0
    public void changeLoudness(double beats, Loudness to) {
        only().changeLoudness(beats, to);
    }

    private Staff only() {
        notShownYet();
        if (staves.isEmpty()) {
            staves.add(new Staff("", null));
        }
        if (staves.size() > 1) {
            throw new IllegalStateException("This music has " + staves.size() + " staves. Add the notes to one of them.");
        }
        return staves.getFirst();
    }

    /// Writes a few words above the music, such as the name of a chord.
    ///
    /// @param beat where they are, in beats from the start
    /// @param text the words
    /// @throws IllegalArgumentException if the beat is less than 0
    public void addText(double beat, String text) {
        notShownYet();
        checkStart(beat);
        words.add(new Engraver.Words((int) Math.round(beat * NoteValue.QUARTER), text));
    }

    /// How long all the music lasts on paper, in beats. The time that players wait at a hold sign doesn't count.
    public double beats() {
        return staves.stream().mapToDouble(staff -> staff.end).max().orElse(0);
    }

    private void notShownYet() {
        if (shown) {
            throw new IllegalStateException("This music is shown already, so it can't change anymore. Add everything before "
                    + "show().");
        }
    }

    private static void checkStart(double start) {
        if (!(start >= 0 && Double.isFinite(start))) {
            throw new IllegalArgumentException("The music starts at beat 0, so nothing can start at beat " + start + ".");
        }
    }

    /// Five lines with notes on them, for one hand or for one instrument.
    public final class Staff {

        private final String name;
        /// Null if the notes decide.
        private final Clef clef;
        private final List<Added> notes = new ArrayList<>();
        /// Rests with a hold sign. All other rests come by themselves, where there are no notes.
        private final List<Added> heldRests = new ArrayList<>();
        /// The rest that was added last, or null if there are notes after it.
        private Added rest;
        private final List<Colored> colors = new ArrayList<>();
        private final List<LoudnessChange> loudness = new ArrayList<>();
        private double end;

        private Staff(String name, Clef clef) {
            this.name = name;
            this.clef = clef;
        }

        /// Adds notes that sound together, after everything that is on this staff already.
        ///
        /// @param beats how long they sound
        /// @param notes their names, such as "C4", "F#4" or "Bb3"
        /// @throws IllegalArgumentException if a note doesn't exist, or sheet music has no note of this length
        public void add(double beats, String... notes) {
            addAt(end, beats, notes);
        }

        /// Adds notes that sound together, after everything that is on this staff already.
        ///
        /// @param beats how long they sound
        /// @param notes their numbers. 60 is the C in the middle of the piano
        /// @throws IllegalArgumentException if a note doesn't exist, or sheet music has no note of this length
        public void add(double beats, int... notes) {
            addAt(end, beats, notes);
        }

        /// Adds notes at a beat that you choose. They may start while others still sound. Then the staff has two voices: the
        /// high one with its stems up, and the low one with its stems down. More than two don't fit on one staff.
        ///
        /// @param start the beat at which they start. The music starts at beat 0
        /// @param beats how long they sound
        /// @param notes their names, such as "C4", "F#4" or "Bb3"
        /// @throws IllegalArgumentException if a note doesn't exist, or sheet music has no note at this place or of this length
        public void addAt(double start, double beats, String... notes) {
            add(start, beats, Stream.of(notes).map(Pitch::of).map(pitch -> new Name(pitch.midi(), pitch)).toList());
        }

        /// Adds notes at a beat that you choose. They may start while others still sound.
        ///
        /// @param start the beat at which they start. The music starts at beat 0
        /// @param beats how long they sound
        /// @param notes their numbers. 60 is the C in the middle of the piano
        /// @throws IllegalArgumentException if a note doesn't exist, or sheet music has no note at this place or of this length
        public void addAt(double start, double beats, int... notes) {
            for (int note : notes) {
                if (note < 0 || note > SimpleSound.HIGHEST_NOTE) {
                    throw new IllegalArgumentException("A note has a number from 0 to " + SimpleSound.HIGHEST_NOTE + ", not "
                            + note + ".");
                }
            }
            add(start, beats, IntStream.of(notes).mapToObj(note -> new Name(note, null)).toList());
        }

        private void add(double start, double beats, List<Name> names) {
            notShownYet();
            checkStart(start);
            checkBeats(beats);
            if (names.isEmpty()) {
                throw new IllegalArgumentException("There are no notes. Do you want silence? Then use addRest.");
            }
            NoteValue.ticksOf(start);
            notes.add(new Added(start, beats, names, false));
            rest = null;
            end = Math.max(end, start + beats);
        }

        /// Puts a hold sign above the notes or the rest that you added last: a bow with a dot below it. Musicians call it a
        /// fermata, and wait there for as long as they like. Here, it lasts twice as long, and all staves wait for it.
        ///
        /// @throws IllegalStateException if there is nothing on this staff yet
        public void hold() {
            notShownYet();
            if (rest != null) {
                heldRests.add(rest);
                return;
            }
            if (notes.isEmpty()) {
                throw new IllegalStateException("There is nothing to hold yet. Add notes or a rest first.");
            }
            Added last = notes.removeLast();
            notes.add(new Added(last.start, last.beats, last.names, true));
        }

        /// Adds silence, after everything that is on this staff already.
        ///
        /// @param beats how long it is silent
        /// @throws IllegalArgumentException if sheet music has no rest of this length
        public void addRest(double beats) {
            notShownYet();
            checkBeats(beats);
            NoteValue.ticksOf(end);
            rest = new Added(end, beats, List.of(), true);
            end += beats;
        }

        /// Where the next note comes, in beats from the start: everything on this staff is over then.
        public double beats() {
            return end;
        }

        private static void checkBeats(double beats) {
            if (!(beats > 0 && Double.isFinite(beats))) {
                throw new IllegalArgumentException("Notes and rests last more than 0 beats, not " + beats + ".");
            }
            NoteValue.ticksOf(beats);
        }

        /// Gives the notes in a part of this staff their own color, for example to show a melody that comes back.
        ///
        /// @param start the first beat of the part
        /// @param beats how long the part is
        /// @param color the color of every note that starts in it
        /// @throws IllegalArgumentException if the start is less than 0, or the number of beats is not more than 0
        public void setColor(double start, double beats, Color color) {
            notShownYet();
            checkStart(start);
            checkBeats(beats);
            colors.add(new Colored(start, beats, color));
        }

        /// Chooses how loud this staff is from the next note on, and writes that below it. Without it, the music is
        /// [Loudness#MEDIUM_LOUD].
        public void setLoudness(Loudness loudness) {
            setLoudnessAt(end, loudness);
        }

        /// Chooses how loud this staff is from a beat that you choose, and writes that below it.
        ///
        /// @param start the beat at which it starts. The music starts at beat 0
        /// @throws IllegalArgumentException if the start is less than 0
        public void setLoudnessAt(double start, Loudness loudness) {
            notShownYet();
            checkStart(start);
            addLoudness(new LoudnessChange(start, 0, loudness));
        }

        /// Lets this staff get louder or softer, little by little, during the next beats. On paper, that is a long sign below
        /// the staff that opens or closes. Musicians call it a crescendo or a diminuendo.
        ///
        /// @param beats how long it takes
        /// @param to    how loud the staff is after that
        /// @throws IllegalArgumentException if the number of beats is not more than 0
        public void changeLoudness(double beats, Loudness to) {
            changeLoudnessAt(end, beats, to);
        }

        /// Lets this staff get louder or softer, little by little, from a beat that you choose.
        ///
        /// @param start the beat at which it starts to change. The music starts at beat 0
        /// @param beats how long it takes
        /// @param to    how loud the staff is after that
        /// @throws IllegalArgumentException if the start is less than 0, or the number of beats is not more than 0
        public void changeLoudnessAt(double start, double beats, Loudness to) {
            notShownYet();
            checkStart(start);
            if (!(beats > 0 && Double.isFinite(beats))) {
                throw new IllegalArgumentException("Getting louder or softer takes more than 0 beats, not " + beats + ".");
            }
            addLoudness(new LoudnessChange(start, beats, to));
        }

        private void addLoudness(LoudnessChange change) {
            if (change.to == null) {
                throw new IllegalArgumentException("Choose a loudness, such as Loudness.SOFT.");
            }
            NoteValue.ticksOf(change.start);
            NoteValue.ticksOf(change.end());
            loudness.add(change);
            // With the same start, the one that was added last comes last. So first soft, and then louder from there
            loudness.sort(Comparator.comparingDouble(LoudnessChange::start));
        }

        /// How loud a note is that starts at this beat, from 1 to 127.
        private int loudness(double beat) {
            double before = Loudness.MEDIUM_LOUD.number();
            LoudnessChange last = null;
            for (LoudnessChange change : loudness) {
                if (change.start > beat + 1e-6) {
                    break;
                }
                before = last == null ? before : last.number(before, change.start);
                last = change;
            }
            return (int) Math.round(last == null ? before : last.number(before, Math.max(beat, last.start)));
        }

        /// The signs below this staff.
        private List<Engraver.LoudnessSign> loudnessSigns() {
            List<Engraver.LoudnessSign> signs = new ArrayList<>();
            double before = Loudness.MEDIUM_LOUD.number();
            LoudnessChange last = null;
            for (LoudnessChange change : loudness) {
                if (last != null && change.start < last.end() - 1e-6) {
                    throw new IllegalArgumentException("The loudness changes from beat " + last.start + " to beat " + last.end()
                            + ", so another change can't start at beat " + change.start + ".");
                }
                before = last == null ? before : last.to.number();
                if (change.beats > 0 && change.to.number() == before) {
                    throw new IllegalArgumentException("At beat " + change.start + ", the loudness is " + change.to
                            + " already, so the music can't get louder or softer to reach it.");
                }
                signs.add(new Engraver.LoudnessSign(NoteValue.ticksOf(change.start), NoteValue.ticksOf(change.end()), change.to,
                        change.to.number() > before));
                last = change;
            }
            return signs;
        }

        private Clef clef() {
            if (clef != null) {
                return clef;
            }
            double average = notes.stream().flatMap(added -> added.names.stream()).mapToInt(Name::midi).average().orElse(MIDDLE_C);
            return average >= MIDDLE_C - 1 ? Clef.TREBLE : Clef.BASS;
        }

        private List<Bars.Sound> sounds() {
            return Stream.concat(notes.stream(), heldRests.stream()).map(added -> new Bars.Sound(NoteValue.ticksOf(added.start), NoteValue.ticksOf(added.beats),
                    added.names.stream().map(name -> name.pitch != null ? name.pitch : key.spell(name.midi)).toList(),
                    color(added.start), added.held)).toList();
        }

        private Color color(double start) {
            Color color = null;
            for (Colored part : colors) {
                if (start > part.start - 1e-6 && start < part.start + part.beats - 1e-6) {
                    color = part.color;
                }
            }
            return color;
        }
    }

    /// Where everybody waits because of a hold sign: the beat on paper at which the notes end, and how many beats longer they
    /// sound.
    private TreeMap<Double, Double> waits() {
        TreeMap<Double, Double> waits = new TreeMap<>();
        staves.stream().flatMap(staff -> Stream.concat(staff.notes.stream(), staff.heldRests.stream())).filter(Added::held)
                .forEach(added -> waits.merge(rounded(added.end()), added.beats, Math::max));
        return waits;
    }

    /// Two staves can reach the same beat along another way, with a tiny difference.
    private static double rounded(double beat) {
        return NoteValue.ticksOf(beat) / (double) NoteValue.QUARTER;
    }

    /// When a beat on paper sounds. Notes that end at a hold sign are longer, and those after it are later.
    private static double toSound(double beat, TreeMap<Double, Double> waits) {
        return beat + waits.headMap(rounded(beat), true).values().stream().mapToDouble(Double::doubleValue).sum();
    }

    /// The last moment before this beat at which something starts or stops.
    private double lastChange(double end) {
        return staves.stream().flatMap(staff -> Stream.concat(staff.notes.stream(), staff.heldRests.stream()))
                .flatMapToDouble(added -> DoubleStream.of(rounded(added.start), rounded(added.end())))
                .filter(beat -> beat < end).max().orElse(0);
    }

    /// Which beat on paper sounds now. At a hold sign, the beats on paper go slower. So the strip in the window stays with the
    /// notes that everybody holds, and it is at the next note when that one sounds.
    ///
    /// @param beat a beat of [#sound(Instrument)], or less than 0 if nothing plays
    double toPaper(double beat) {
        double waited = 0;
        for (Map.Entry<Double, Double> wait : waits().entrySet()) {
            double end = wait.getKey();
            double slow = lastChange(end);
            if (beat - waited < slow) {
                break;
            }
            if (beat - waited < end + wait.getValue()) {
                return slow + (beat - waited - slow) * (end - slow) / (end - slow + wait.getValue());
            }
            waited += wait.getValue();
        }
        return beat - waited;
    }

    /// The music as sound.
    SimpleSound sound(Instrument instrument) {
        SimpleSound sound = new SimpleSound(instrument, beatsPerMinute);
        TreeMap<Double, Double> waits = waits();
        for (Staff staff : staves) {
            for (Added added : staff.notes) {
                double start = toSound(added.start, waits);
                sound.setLoudness(staff.loudness(added.start));
                sound.addAt(start, toSound(added.end(), waits) - start, added.names.stream().mapToInt(Name::midi).toArray());
            }
        }
        double silence = toSound(beats(), waits) - sound.beats();
        if (silence > 0) {
            sound.addRest(silence);
        }
        return sound;
    }

    /// Such as "120", or "72.5".
    private String tempo() {
        double tenths = Math.round(beatsPerMinute * 10) / 10.0;
        return tenths == Math.rint(tenths) ? Integer.toString((int) tenths) : Double.toString(tenths);
    }

    /// The music on paper of this width, counted in the distance between two lines of a staff.
    Engraver.Page page(double width) {
        List<Staff> used = staves.isEmpty() ? List.of(new Staff("", Clef.TREBLE)) : staves;
        List<Clef> clefs = used.stream().map(Staff::clef).toList();
        // Every page writes the notes again, because the engraver puts the places in them
        List<Bars.Bar> bars = Bars.of(used.stream().map(Staff::sounds).toList(), clefs, meter, key, NoteValue.ticksOf(upbeat),
                (int) Math.round(beats() * NoteValue.QUARTER));
        return Engraver.page(title, tempo(), bars, clefs, used.stream().map(staff -> staff.name).toList(), meter, key, words,
                used.stream().map(Staff::loudnessSigns).toList(), endLine, width);
    }

    /// Opens a window with the music, and plays it. If other sheet music plays, it waits until that is over.
    ///
    /// Add everything before this. After it, the music doesn't change anymore, so a change is an [IllegalStateException].
    ///
    /// @throws IllegalArgumentException if the notes don't fit on paper, for example because a staff needs more than two voices,
    ///                                  or if two changes of the loudness are at the same time
    public void show() {
        // If something is wrong with the notes, you see it in your own program, and not in the window
        page(WINDOW_WIDTH / SIZE);
        shown = true;
        SwingUtilities.invokeLater(() -> new Window().open());
    }

    /// Makes the music on paper without sound, to put in a window of your own. It follows something else that plays, such as an
    /// animation with a [SimpleSound]: the notes of now are red, and the paper moves along. Below it are two buttons, to make it
    /// larger and smaller.
    ///
    /// ```
    /// window.add(music.panel(() -> sound.isPlaying() ? sound.beat() : -1));
    /// ```
    ///
    /// Add everything before this. After it, the music doesn't change anymore, so a change is an [IllegalStateException].
    ///
    /// @param beat gives the beat of now on paper, or less than 0 if nothing plays. It is asked many times per second
    /// @throws IllegalArgumentException if the notes don't fit on paper, for example because a staff needs more than two voices,
    ///                                  or if two changes of the loudness are at the same time
    public JComponent panel(DoubleSupplier beat) {
        Objects.requireNonNull(beat, "The paper needs to know the beat of now.");
        page(WINDOW_WIDTH / SIZE);
        shown = true;
        return new Following(beat);
    }

    /// Draws a key in a picture of your own: five short lines with a clef, and the sharps or flats of that key.
    ///
    /// ```
    /// SheetMusic.drawKey(g, Clef.TREBLE, "D", 100, 50, 24);
    /// ```
    ///
    /// @param g      where it draws
    /// @param clef   the sign at the start
    /// @param key    the key, such as "D", "Bb" or "Em" for E minor
    /// @param x      the middle, from left to right
    /// @param y      the line in the middle
    /// @param height the distance from the lowest line to the highest one. A clef can be larger than that
    /// @throws IllegalArgumentException if there is no such key
    public static void drawKey(Graphics2D g, Clef clef, String key, double x, double y, double height) {
        KeySignature signature = KeySignature.of(key);
        double size = height / Engraver.STAFF_HEIGHT;
        Graphics2D paper = (Graphics2D) g.create();
        paper.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        paper.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        paper.translate(x - Engraver.keyWidth(signature) * size / 2, y - height / 2);
        paper.scale(size, size);
        drawMarks(paper, Engraver.key(clef, signature), -1);
        paper.dispose();
    }

    /// Draws the page.
    ///
    /// @param beat the beat of now, or less than 0 if the music doesn't play
    static void draw(Graphics2D g, Engraver.Page page, double size, double beat) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setStroke(new BasicStroke(1));
        Rectangle clip = g.getClipBounds();
        AffineTransform before = g.getTransform();
        g.scale(size, size);
        drawMarks(g, page.marks(), -1);
        double tick = beat * NoteValue.QUARTER;
        for (Engraver.Line line : page.lines()) {
            if (clip != null && !clip.intersects(place(line, page, size))) {
                continue;
            }
            boolean now = beat >= 0 && line.has(tick);
            if (now) {
                g.setColor(BAND);
                g.fill(Engraver.now(line, tick));
            }
            drawMarks(g, line.marks(), now ? tick : -1);
        }
        g.setTransform(before);
    }

    private static void drawMarks(Graphics2D g, List<Engraver.Mark> marks, double tick) {
        for (Engraver.Mark mark : marks) {
            g.setColor(tick >= mark.start() && tick < mark.end() ? NOW : mark.color());
            g.fill(mark.shape());
        }
    }

    /// The pixels of a line, with a bit around it.
    private static Rectangle place(Engraver.Line line, Engraver.Page page, double size) {
        return new Rectangle(0, (int) ((line.top() - 1) * size), (int) Math.ceil(page.width() * size),
                (int) Math.ceil((line.bottom() - line.top() + 2) * size));
    }

    /// The paper. It is as wide as the window, and as high as the music.
    final class Paper extends JPanel implements Scrollable {

        private double size = SIZE;
        private Engraver.Page page;
        private double pageSize;
        private int pageWidth;
        private double beat = -1;
        private Engraver.Line playing;

        Paper() {
            setBackground(Color.WHITE);
            getAccessibleContext().setAccessibleName(title);
        }

        private Engraver.Page page() {
            int width = getParent() instanceof JViewport viewport && viewport.getWidth() > 0 ? viewport.getWidth()
                    : getWidth() > 0 ? getWidth() : WINDOW_WIDTH;
            if (page == null || width != pageWidth || size != pageSize) {
                pageWidth = width;
                pageSize = size;
                page = SheetMusic.this.page(width / size);
                playing = null;
            }
            return page;
        }

        void zoom(double factor) {
            size = Math.clamp(size * factor, SMALLEST, LARGEST);
            revalidate();
            repaint();
        }

        /// Shows this beat. Only the line of now is drawn again, and the paper moves along with the music.
        void show(double beat) {
            this.beat = beat;
            Engraver.Page page = page();
            Engraver.Line now = page.lines().stream().filter(line -> beat >= 0 && line.has(beat * NoteValue.QUARTER))
                    .findFirst().orElse(null);
            if (playing != null) {
                repaint(place(playing, page, size));
            }
            if (now != null) {
                repaint(place(now, page, size));
                if (now != playing) {
                    // The next line is in view as well, so you can read ahead
                    int next = Math.min(page.lines().size() - 1, page.lines().indexOf(now) + 1);
                    scrollRectToVisible(place(page.lines().get(next), page, size));
                    scrollRectToVisible(place(now, page, size));
                }
            }
            playing = now;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            draw(g, page(), size, beat);
            g.dispose();
        }

        @Override
        public Dimension getPreferredSize() {
            Engraver.Page page = page();
            return new Dimension((int) (page.width() * size), (int) Math.ceil(page.height() * size));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return new Dimension(WINDOW_WIDTH, Math.min(WINDOW_HEIGHT, getPreferredSize().height + 20));
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return (int) (3 * size);
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return visible.height * 3 / 4;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getPreferredSize().height < getParent().getHeight();
        }
    }

    /// The paper with a scroll bar.
    private static JScrollPane scroll(Paper paper) {
        JScrollPane scroll = new JScrollPane(paper, JScrollPane.VERTICAL_SCROLLBAR_ALWAYS,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        return scroll;
    }

    private static JPanel buttons() {
        return new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 6));
    }

    private static JButton button(String text, ActionListener action) {
        JButton button = new JButton(text);
        button.addActionListener(action);
        return button;
    }

    private static void addZoom(JPanel buttons, Paper paper) {
        buttons.add(button("+", _ -> paper.zoom(ZOOM)));
        buttons.add(button("-", _ -> paper.zoom(1 / ZOOM)));
    }

    /// The paper in a window of somebody else, who also makes the sound.
    final class Following extends JPanel {

        private final Paper paper = new Paper();
        private final transient DoubleSupplier beat;
        private final transient Timer timer = new Timer(MILLIS_PER_PICTURE, _ -> showNow());

        private Following(DoubleSupplier beat) {
            super(new BorderLayout());
            this.beat = beat;
            JPanel buttons = buttons();
            addZoom(buttons, paper);
            add(scroll(paper));
            add(buttons, BorderLayout.SOUTH);
        }

        void showNow() {
            paper.show(beat.getAsDouble());
        }

        /// It only looks at the beat while it is in a window.
        @Override
        public void addNotify() {
            super.addNotify();
            timer.start();
        }

        @Override
        public void removeNotify() {
            timer.stop();
            super.removeNotify();
        }
    }

    /// The window: the paper, and the buttons below it.
    final class Window {

        private final Paper paper = new Paper();
        private Instrument chosen = instrument;
        private Turns.Turn turn;

        JComponent inside() {
            JPanel buttons = buttons();
            buttons.add(button("Play again", _ -> play(true)));
            buttons.add(button("Stop", _ -> stop()));
            JComboBox<Instrument> instruments = new JComboBox<>(Instrument.values());
            instruments.setSelectedItem(chosen);
            instruments.addActionListener(_ -> {
                chosen = (Instrument) instruments.getSelectedItem();
                if (turn != null && turn.beat() >= 0) {
                    play(true);
                }
            });
            buttons.add(instruments);
            addZoom(buttons, paper);
            JPanel inside = new JPanel(new BorderLayout());
            inside.add(scroll(paper));
            inside.add(buttons, BorderLayout.SOUTH);
            return inside;
        }

        private void play(boolean now) {
            stop();
            turn = now ? Turns.now(sound(chosen)) : Turns.next(sound(chosen));
        }

        private void stop() {
            if (turn != null) {
                turn.stop();
            }
        }

        void open() {
            JFrame window = new JFrame(title);
            window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            window.add(inside());
            window.pack();
            window.setLocationRelativeTo(null);
            Timer timer = new Timer(MILLIS_PER_PICTURE, _ -> paper.show(turn == null ? -1 : toPaper(turn.beat())));
            window.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent event) {
                    timer.stop();
                    stop();
                }
            });
            window.setVisible(true);
            timer.start();
            play(false);
        }
    }
}
