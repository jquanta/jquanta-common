package jquanta.common.sound;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.sound.midi.InvalidMidiDataException;
import javax.sound.midi.ShortMessage;
import jquanta.common.sound.Bars.Bar;
import jquanta.common.sound.Bars.Head;
import jquanta.common.sound.Bars.Item;
import jquanta.common.sound.Bars.Sound;
import jquanta.common.sound.Bars.Voice;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// All tests are silent, and need no screen.
public class SheetMusicTest {

    private static final KeySignature C = KeySignature.NONE;
    private static final double WIDTH = 137.5;

    private String before;

    @BeforeEach
    public void turnTheSoundOff() {
        before = System.getProperty(Speakers.SETTING);
        System.setProperty(Speakers.SETTING, "off");
    }

    @AfterEach
    public void putTheSettingBack() {
        if (before == null) {
            System.clearProperty(Speakers.SETTING);
        } else {
            System.setProperty(Speakers.SETTING, before);
        }
    }

    private static Sound sound(double start, double beats, String... names) {
        return new Sound(NoteValue.ticksOf(start), NoteValue.ticksOf(beats), IntStream.range(0, names.length)
                .mapToObj(i -> Pitch.of(names[i])).toList(), null, false);
    }

    /// Notes of the same length, after each other.
    private static List<Sound> melody(double beats, String names) {
        List<Sound> sounds = new ArrayList<>();
        for (String name : names.split(" ")) {
            sounds.add(sound(sounds.size() * beats, beats, name));
        }
        return sounds;
    }

    private static List<Bar> bars(List<Sound> sounds, Meter meter, KeySignature key, double upbeat) {
        int end = sounds.stream().mapToInt(Sound::end).max().orElse(0);
        return Bars.of(List.of(sounds), List.of(Clef.TREBLE), meter, key, NoteValue.ticksOf(upbeat), end);
    }

    private static List<Bar> bars(List<Sound> sounds) {
        return bars(sounds, Meter.FOUR_FOUR, C, 0);
    }

    private static List<Voice> voices(Bar bar) {
        return bar.staves().getFirst();
    }

    /// Such as "1/4 1/8. -1/8": a quarter note, an eighth note with a dot and an eighth rest.
    private static String written(Voice voice) {
        return String.join(" ", voice.items.stream().map(item -> (item.isRest() ? "-" : "") + text(item.value)
                + (item.tiedTo == null ? "" : "~")).toList());
    }

    private static String text(NoteValue value) {
        return "1/" + (1 << value.halvings()) + (value.dot() ? "." : "") + (value.triplet() ? "t" : "");
    }

    private static String text(List<NoteValue> values) {
        return String.join(" ", values.stream().map(SheetMusicTest::text).toList());
    }

    private static List<Integer> accidentals(Bar bar) {
        return bar.items().stream().flatMap(item -> item.heads.stream()).map(head -> head.accidental).toList();
    }

    private static List<Integer> list(Integer... values) {
        return java.util.Arrays.asList(values);
    }

    // Names and keys

    @Test
    public void testNamesOfNotes() {
        assertEquals(60, Pitch.of("C4").midi());
        assertEquals(66, Pitch.of("F#4").midi());
        assertEquals(66, Pitch.of("F♯4").midi());
        assertEquals(66, Pitch.of("Gb4").midi());
        assertEquals(58, Pitch.of("Bb3").midi());
        assertEquals(58, Pitch.of("B♭3").midi());
        assertEquals(71, Pitch.of("Cb5").midi());
        assertEquals(72, Pitch.of("B#4").midi());
        assertEquals(62, Pitch.of("C##4").midi());
        assertEquals(0, Pitch.of("C-1").midi());
        assertEquals("F♯4", Pitch.of("F#4").toString());
        for (String wrong : new String[] {"", "H4", "C", "4", "C#", "Cb-1", "G#9", "C 4", null}) {
            assertThrows(IllegalArgumentException.class, () -> Pitch.of(wrong), "" + wrong);
        }
    }

    @Test
    public void testKeys() {
        assertEquals(0, KeySignature.of("C").fifths());
        assertEquals(0, KeySignature.of("Am").fifths());
        assertEquals(1, KeySignature.of("G").fifths());
        assertEquals(1, KeySignature.of("E minor").fifths());
        assertEquals(2, KeySignature.of("D").fifths());
        assertEquals(-1, KeySignature.of("F").fifths());
        assertEquals(-2, KeySignature.of("Bb").fifths());
        assertEquals(-3, KeySignature.of("Cm").fifths());
        assertEquals(6, KeySignature.of("F#").fifths());
        assertEquals(-7, KeySignature.of("C♭ major").fifths());
        for (String wrong : new String[] {"", "H", "c", "G#", "Dx", null}) {
            assertThrows(IllegalArgumentException.class, () -> KeySignature.of(wrong), "" + wrong);
        }
        // D major: F and C are sharp. C minor: B, E and A are flat
        assertEquals(List.of(1, 0, 0, 1, 0, 0, 0), IntStream.range(0, 7).map(KeySignature.of("D")::accidentalOf).boxed().toList());
        assertEquals(List.of(0, 0, -1, 0, 0, -1, -1),
                IntStream.range(0, 7).map(KeySignature.of("Cm")::accidentalOf).boxed().toList());
    }

    @Test
    public void testNumbersGetTheUsualName() {
        assertEquals("[C4, C♯4, D4, E♭4, E4, F4, F♯4, G4, G♯4, A4, B♭4, B4]", spelled("C"));
        assertEquals("[C4, D♭4, D4, E♭4, E4, F4, F♯4, G4, A♭4, A4, B♭4, B4]", spelled("Bb"));
        assertEquals("[C4, C♯4, D4, D♯4, E4, F4, F♯4, G4, G♯4, A4, B♭4, B4]", spelled("Em"));
        for (int fifths = -7; fifths <= 7; fifths++) {
            for (int midi = 0; midi <= 127; midi++) {
                assertEquals(midi, new KeySignature(fifths).spell(midi).midi());
            }
        }
    }

    private static String spelled(String key) {
        return IntStream.range(60, 72).mapToObj(KeySignature.of(key)::spell).toList().toString();
    }

    @Test
    public void testPlacesOnTheStaff() {
        // The lines of the treble clef are E G B D F, and those of the bass clef are G B D F A
        assertEquals(0, Clef.TREBLE.stepOf(Pitch.of("E4")));
        assertEquals(8, Clef.TREBLE.stepOf(Pitch.of("F5")));
        assertEquals(-2, Clef.TREBLE.stepOf(Pitch.of("C4")));
        assertEquals(0, Clef.BASS.stepOf(Pitch.of("G2")));
        assertEquals(8, Clef.BASS.stepOf(Pitch.of("A3")));
        assertEquals(10, Clef.BASS.stepOf(Pitch.of("C4")));
        assertEquals(4, Clef.ALTO.stepOf(Pitch.of("C4")), "On the middle line");
        // The first sharp is always an F, and the first flat always a B
        for (Clef clef : Clef.values()) {
            assertEquals(3, Math.floorMod(KeySignature.of("G").step(0) + clef.keyShift() - clef.stepOf(Pitch.of("C4")), 7));
            assertEquals(6, Math.floorMod(KeySignature.of("F").step(0) + clef.keyShift() - clef.stepOf(Pitch.of("C4")), 7));
        }
        assertEquals(Clef.TREBLE.stepOf(Pitch.of("F4")), Clef.TREBLE.stepOf(Pitch.of("F#4")));
    }

    // Values

    @Test
    public void testLengths() {
        assertEquals(96, NoteValue.ticksOf(1));
        assertEquals(32, NoteValue.ticksOf(1.0 / 3));
        assertEquals(12, NoteValue.ticksOf(0.125));
        for (double wrong : new double[] {0.1, 0.33, 0.01}) {
            assertThrows(IllegalArgumentException.class, () -> NoteValue.ticksOf(wrong));
        }
        for (NoteValue value : List.of(new NoteValue(0, false, false), new NoteValue(2, true, false), new NoteValue(3, false, true))) {
            assertEquals(value, NoteValue.exactly(value.ticks()).orElseThrow());
        }
    }

    @Test
    public void testANoteIsSplitWhereYouSeeTheBeats() {
        Meter four = Meter.FOUR_FOUR;
        assertEquals("1/1", text(NoteValue.ofNote(0, 384, four)));
        assertEquals("1/2.", text(NoteValue.ofNote(0, 288, four)));
        assertEquals("1/2 1/8", text(NoteValue.ofNote(0, 240, four)));
        // Between the beats: a quarter note is still one note, but a sixteenth later it is not
        assertEquals("1/4", text(NoteValue.ofNote(48, 96, four)));
        assertEquals("1/8. 1/16", text(NoteValue.ofNote(24, 96, four)));
        assertEquals("1/4 1/4", text(NoteValue.ofNote(48, 192, new Meter(6, 8))));
    }

    @Test
    public void testRestsStartAtTheirOwnPlace() {
        Meter four = Meter.FOUR_FOUR;
        assertEquals("1/2 1/4", text(NoteValue.ofRest(0, 288, four)));
        assertEquals("1/4 1/2", text(NoteValue.ofRest(96, 384, four)));
        assertEquals("1/16 1/8", text(NoteValue.ofRest(24, 96, four)));
        assertEquals("1/8t", text(NoteValue.ofRest(64, 96, four)));
        assertEquals("1/4 1/4", text(NoteValue.ofRest(96, 288, new Meter(3, 4))));
    }

    @Test
    public void testEveryPlaceAndLengthAddsUp() {
        for (Meter meter : List.of(Meter.FOUR_FOUR, new Meter(3, 4), new Meter(2, 2), new Meter(6, 8), new Meter(5, 4), new Meter(7, 8))) {
            for (int start = 0; start < meter.bar(); start += 12) {
                for (int end = start + 12; end <= meter.bar(); end += 12) {
                    String where = meter + " " + start + " " + end;
                    assertEquals(end - start, NoteValue.ofNote(start, end - start, meter).stream().mapToInt(NoteValue::ticks).sum(), where);
                    assertEquals(end - start, NoteValue.ofRest(start, end, meter).stream().mapToInt(NoteValue::ticks).sum(), where);
                }
            }
        }
    }

    // Bars

    @Test
    public void testBarsTiesAndRests() {
        List<Bar> bars = bars(List.of(sound(0, 3, "G4"), sound(3, 2, "A4"), sound(5.5, 0.5, "B4")));
        assertEquals(2, bars.size());
        assertEquals("1/2. 1/4~", written(voices(bars.get(0)).getFirst()));
        assertEquals("1/4 -1/8 1/8 -1/2", written(voices(bars.get(1)).getFirst()));
        Item tied = voices(bars.get(0)).getFirst().items.getLast();
        assertSame(tied, tied.tiedTo.tiedFrom);
        assertSame(tied.tiedTo, voices(bars.get(1)).getFirst().items.getFirst());
    }

    @Test
    public void testAnUpbeat() {
        List<Bar> bars = bars(List.of(sound(0, 0.75, "B3"), sound(0.75, 0.25, "B4"), sound(1, 4, "B4")), Meter.FOUR_FOUR, C, 1);
        assertEquals(List.of(0, 1), bars.stream().map(Bar::number).toList());
        assertEquals("1/8. 1/16", written(voices(bars.get(0)).getFirst()));
        assertEquals("1/1", written(voices(bars.get(1)).getFirst()));
        // A silent staff has a rest of one beat there, and no rest of a whole bar
        Bar silent = bars(List.of(sound(1, 4, "B4")), Meter.FOUR_FOUR, C, 1).getFirst();
        assertEquals("-1/4", written(voices(silent).getFirst()));
        assertFalse(silent.items().getFirst().wholeBarRest);
    }

    @Test
    public void testASilentBar() {
        Bar bar = bars(List.of(sound(3, 3, "B4")), new Meter(3, 4), C, 0).getFirst();
        assertEquals(1, bar.items().size());
        assertTrue(bar.items().getFirst().wholeBarRest);
    }

    @Test
    public void testNotesThatStartAndEndTogetherAreOneChord() {
        Item chord = bars(List.of(sound(0, 4, "G4"), sound(0, 4, "C5", "E4"))).getFirst().items().getFirst();
        assertEquals("[E4, G4, C5]", chord.heads.stream().map(head -> head.pitch).toList().toString());
    }

    @Test
    public void testTwoVoices() {
        Bar bar = bars(List.of(sound(0, 4, "C4"), sound(0, 1, "E5"), sound(1, 3, "D5"))).getFirst();
        assertEquals(List.of("1/4 1/2.", "1/1"), voices(bar).stream().map(SheetMusicTest::written).toList());
        assertTrue(voices(bar).get(0).items.stream().allMatch(item -> item.stemUp));
        assertFalse(voices(bar).get(1).items.getFirst().stemUp);
        IllegalArgumentException three = assertThrows(IllegalArgumentException.class,
                () -> bars(List.of(sound(4, 4, "C4"), sound(4, 3, "E4"), sound(4, 2, "G4"))));
        assertTrue(three.getMessage().startsWith("At beat 4.0, staff 1 needs more than two voices."), three.getMessage());
    }

    @Test
    public void testVoicesMakePlaceForEachOther() {
        // A half note C with a rest above it, as in the first prelude of Bach
        Bar bach = bars(List.of(sound(0, 2, "G4"), sound(0.25, 1.75, "B4"))).getFirst();
        Item rest = voices(bach).getFirst().items.getFirst();
        assertTrue(rest.isRest());
        assertTrue(rest.restStep - 4 > voices(bach).get(1).items.getFirst().highest(), "The rest is above the G");
        // Neighbors don't fit above each other. The same note does, but not as a quarter note and a half note
        assertTrue(lowIsAside(sound(0, 1, "A4"), sound(0, 2, "G4")));
        assertFalse(lowIsAside(sound(0, 1, "C5"), sound(0, 2, "G4")));
        assertFalse(lowIsAside(sound(0, 1, "G4"), sound(0, 0.5, "G4")));
        assertTrue(lowIsAside(sound(0, 1, "G4"), sound(0, 2, "G4")));
    }

    private static boolean lowIsAside(Sound one, Sound other) {
        return bars(List.of(one, other)).getFirst().items().stream().anyMatch(item -> item.aside);
    }

    @Test
    public void testBeams() {
        assertEquals(List.of(4, 4), beams(bars(melody(0.5, "C5 D5 E5 F5 G5 F5 E5 D5")).getFirst()));
        assertEquals(List.of(4, 4, 4, 4), beams(bars(melody(0.25, "C5 D5 E5 F5 G5 F5 E5 D5 C5 D5 E5 F5 G5 F5 E5 D5")).getFirst()));
        assertEquals(List.of(3, 3), beams(bars(melody(0.5, "C5 D5 E5 F5 G5 F5"), new Meter(6, 8), C, 0).getFirst()));
        assertEquals(List.of(6), beams(bars(melody(0.5, "C5 D5 E5 F5 G5 F5"), new Meter(3, 4), C, 0).getFirst()));
        // A rest breaks the beam, and one eighth note has a flag
        Bar bar = bars(List.of(sound(0, 0.5, "C5"), sound(1, 0.5, "C5"), sound(1.5, 0.5, "C5"))).getFirst();
        assertEquals(List.of(2), beams(bar));
        assertEquals(List.of(true, false, false), bar.items().stream().filter(item -> !item.isRest()).map(item -> item.flag).toList());
    }

    private static List<Integer> beams(Bar bar) {
        return voices(bar).getFirst().beams.stream().map(List::size).toList();
    }

    @Test
    public void testTriplets() {
        Voice voice = voices(bars(List.of(sound(0, 1.0 / 3, "C5"), sound(1.0 / 3, 1.0 / 3, "D5"), sound(2.0 / 3, 1.0 / 3, "E5"),
                sound(1, 2.0 / 3, "C5"), sound(5.0 / 3, 1.0 / 3, "D5"))).getFirst()).getFirst();
        assertEquals("1/8t 1/8t 1/8t 1/4t 1/8t -1/2", written(voice));
        assertEquals(List.of(3, 2), voice.triplets.stream().map(List::size).toList());
    }

    @Test
    public void testStemsStayCloseToTheStaff() {
        assertTrue(bars(melody(1, "A4")).getFirst().items().getFirst().stemUp);
        assertFalse(bars(melody(1, "B4")).getFirst().items().getFirst().stemUp);
        assertFalse(bars(melody(1, "C5")).getFirst().items().getFirst().stemUp);
        // One beam, one side
        List<Item> beam = voices(bars(melody(0.5, "A4 A4 A4 A5")).getFirst()).getFirst().beams.getFirst();
        assertTrue(beam.stream().noneMatch(item -> item.stemUp));
    }

    @Test
    public void testAccidentalsCountUntilTheBarLine() {
        List<Bar> bars = bars(melody(1, "F#4 F#4 F4 F#5 F#4"));
        assertEquals(list(1, null, 0, 1), accidentals(bars.get(0)));
        assertEquals(list(1, null).getFirst(), accidentals(bars.get(1)).getFirst());
        // In D, an F sharp is normal and an F is not
        assertEquals(list(null, 0, 1, null), accidentals(bars(melody(1, "F#4 F4 F#4 C#5"), Meter.FOUR_FOUR, KeySignature.of("D"), 0)
                .getFirst()));
        // The second part of a tied note doesn't need its sign again
        List<Bar> tied = bars(List.of(sound(3, 2, "F#4"), sound(5, 1, "F#4")));
        assertNull(tied.get(1).items().get(0).heads.getFirst().accidental);
        assertEquals(1, tied.get(1).items().get(1).heads.getFirst().accidental);
    }

    @Test
    public void testAReminderAfterTheBarLine() {
        // After an F sharp, the F in the next bar gets a natural, but only the first one. In the bar after that, it is over
        List<Bar> bars = bars(melody(1, "F#4 G4 A4 B4 F4 F4 G4 A4 F4 G4 A4 B4"));
        assertEquals(list(0, null, null, null), accidentals(bars.get(1)));
        assertEquals(list(null, null, null, null), accidentals(bars.get(2)));
        // The bar before ended with a normal F already, or the sharp was in another octave
        assertNull(accidentals(bars(melody(1, "F#4 F4 A4 B4 F4 G4 A4 B4")).get(1)).getFirst());
        assertNull(accidentals(bars(melody(1, "F#5 G4 A4 B4 F4 G4 A4 B4")).get(1)).getFirst());
        // In D, an F sharp is normal. After an F, it gets its sharp back
        assertEquals(list(1, null, null, null), accidentals(bars(melody(1, "F4 G4 A4 B4 F#4 F#4 A4 B4"), Meter.FOUR_FOUR,
                KeySignature.of("D"), 0).get(1)));
        // A tied note has no sign in its second bar, but you still hear it there
        assertEquals(list(null, 0), accidentals(bars(List.of(sound(3, 2, "F#4"), sound(5, 1, "F4"))).get(1)));
        assertEquals(list(0, null), accidentals(bars(List.of(sound(3, 4, "F#4"), sound(8, 1, "F4"), sound(9, 1, "F4"))).get(2)));
    }

    @Test
    public void testAReminderInAnotherOctave() {
        assertEquals(list(1, null, 0, null), accidentals(bars(melody(1, "F#4 G4 F5 F5")).getFirst()));
        // Both are F sharp, or the F is there first
        assertEquals(list(1, null, 1, null), accidentals(bars(melody(1, "F#4 G4 F#5 F#4")).getFirst()));
        assertEquals(list(null, 1, null, null), accidentals(bars(melody(1, "F5 F#4 G4 A4")).getFirst()));
    }

    @Test
    public void testHeadsAndSignsDontTouch() {
        List<Head> heads = bars(List.of(sound(0, 1, "C#5", "D#5", "E5"))).getFirst().items().getFirst().heads;
        assertEquals(1, heads.stream().filter(head -> head.otherSide).count());
        assertTrue(heads.get(1).otherSide);
        assertEquals(List.of(1, 0), heads.stream().limit(2).map(head -> head.accidentalColumn).toList());
    }

    // The page

    private static SheetMusic scale(int notes) {
        SheetMusic music = new SheetMusic("Scale", 120);
        for (int i = 0; i < notes; i++) {
            music.add(1, 60 + i % 12);
        }
        return music;
    }

    @Test
    public void testLinesAreFullAndInOrder() {
        Engraver.Page page = scale(80).page(WIDTH);
        assertTrue(page.lines().size() > 1);
        assertEquals(page.lines().size(), scale(80).page(WIDTH).lines().size());
        assertTrue(scale(80).page(WIDTH / 2).lines().size() > page.lines().size(), "Narrow paper needs more lines");
        double y = 0;
        int tick = 0;
        for (Engraver.Line line : page.lines()) {
            assertTrue(line.top() >= y, "Lines don't touch");
            y = line.bottom();
            assertEquals(tick, line.where().firstKey());
            tick = line.where().lastKey();
            double x = 0;
            for (double next : line.where().values()) {
                assertTrue(next > x, "From left to right");
                x = next;
            }
            if (line != page.lines().getLast()) {
                assertEquals(WIDTH - 2, x, 0.01);
            }
        }
        assertEquals(80 * 96, tick);
        assertTrue(y < page.height());
    }

    @Test
    public void testNothingFallsOffThePaper() {
        SheetMusic music = new SheetMusic("Everything", 100);
        music.setKey("Eb");
        SheetMusic.Staff high = music.addStaff("Violin", Clef.TREBLE);
        SheetMusic.Staff low = music.addStaff("Cello", Clef.BASS);
        for (int i = 0; i < 40; i++) {
            high.add(0.75, 108 - i, 60 + i);
            high.add(0.25, "F##4", "G4", "Abb5");
            high.add(1.0 / 3, "C5");
            high.add(2.0 / 3, "C5");
            high.addRest(0.5);
            high.add(4.5, "Bb4");
            low.add(4, 21 + i);
            music.addText(i, "Am7♭5");
        }
        for (double width : new double[] {45, 70, WIDTH, 300}) {
            Engraver.Page page = music.page(width);
            for (Engraver.Line line : page.lines()) {
                for (Engraver.Mark mark : line.marks()) {
                    var place = mark.shape().getBounds2D();
                    assertTrue(place.getMinX() >= 0 && place.getMinY() >= 0 && place.getMaxY() <= page.height(), width + " " + place);
                    assertTrue(width < WIDTH || place.getMaxX() <= width, width + " " + place);
                }
            }
        }
    }

    @Test
    public void testAllNotesAreOnThePageAtTheirTime() {
        Engraver.Page page = scale(9).page(WIDTH);
        List<Integer> starts = page.lines().stream().flatMap(line -> line.marks().stream()).filter(mark -> mark.end() > 0)
                .map(Engraver.Mark::start).distinct().sorted().toList();
        assertEquals(IntStream.range(0, 9).map(i -> 96 * i).boxed().toList(), starts);
    }

    @Test
    public void testTheNoteOfNowIsRed() {
        SheetMusic music = scale(4);
        assertEquals(0, red(music, -1));
        int first = red(music, 0);
        assertTrue(first > 20, first + " red pixels");
        assertTrue(red(music, 3.5) > 20);
        assertEquals(0, red(music, 4), "The music is over");
    }

    private static int red(SheetMusic music, double beat) {
        return count(music, beat, new Color(0xC8452F));
    }

    private static int count(SheetMusic music, double beat, Color color) {
        Engraver.Page page = music.page(WIDTH);
        BufferedImage picture = new BufferedImage(1100, (int) (8 * page.height()), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, picture.getWidth(), picture.getHeight());
        SheetMusic.draw(g, page, 8, beat);
        g.dispose();
        return (int) IntStream.of(picture.getRGB(0, 0, picture.getWidth(), picture.getHeight(), null, 0, picture.getWidth()))
                .filter(pixel -> pixel == color.getRGB()).count();
    }

    @Test
    public void testAPartWithItsOwnColor() {
        SheetMusic music = new SheetMusic("Blue", 100);
        SheetMusic.Staff staff = music.addStaff(Clef.TREBLE);
        staff.add(1, "C5");
        staff.add(1, "D5");
        staff.setColor(1, 1, Color.BLUE);
        List<Color> colors = music.page(WIDTH).lines().getFirst().marks().stream().filter(mark -> mark.end() > 0)
                .filter(mark -> mark.start() == 96).map(Engraver.Mark::color).distinct().toList();
        assertEquals(List.of(Color.BLUE), colors);
        assertTrue(count(music, -1, Color.BLUE) > 20);
    }

    @Test
    public void testAHoldSignIsAtTheEndOfTheNote() {
        SheetMusic music = new SheetMusic("Hold", 100);
        music.add(2, "C5");
        music.add(4, "D5");
        int without = marks(music).size();
        music.hold();
        List<Engraver.Mark> marks = marks(music);
        assertEquals(without + 1, marks.size());
        // The D is written as two notes, and the sign is above the second one, and above the staff
        Engraver.Mark sign = marks.stream().filter(mark -> mark.end() > 0)
                .min(Comparator.comparingDouble(mark -> mark.shape().getBounds2D().getMinY())).orElseThrow();
        assertEquals(List.of(4 * 96, 6 * 96), List.of(sign.start(), sign.end()));
        for (Engraver.Mark mark : marks) {
            assertTrue(mark == sign || !mark.shape().getBounds2D().intersects(sign.shape().getBounds2D()), "It touches nothing");
        }
    }

    @Test
    public void testTwoVoicesHoldAboveAndBelow() {
        SheetMusic music = new SheetMusic("Hold", 100);
        SheetMusic.Staff staff = music.addStaff(Clef.TREBLE);
        staff.add(2, "E5");
        staff.add(2, "F5");
        staff.hold();
        double withOne = music.page(WIDTH).lines().getFirst().bottom();
        staff.addAt(0, 4, "C4");
        double lowNote = music.page(WIDTH).lines().getFirst().bottom();
        staff.hold();
        assertTrue(lowNote >= withOne);
        assertTrue(music.page(WIDTH).lines().getFirst().bottom() > lowNote, "The second sign is below the low note");
    }

    // Loud and soft

    private static final String NOTES = "C4 D4 E4 F4 G4 A4 B4 C5";

    /// How hard the keys are pressed, note by note.
    private static List<Integer> loudness(SheetMusic music) {
        try {
            var track = music.sound(Instrument.PIANO).sequence().getTracks()[0];
            return IntStream.range(0, track.size()).mapToObj(i -> track.get(i).getMessage())
                    .filter(message -> message instanceof ShortMessage on && on.getCommand() == ShortMessage.NOTE_ON)
                    .map(message -> ((ShortMessage) message).getData2()).toList();
        } catch (InvalidMidiDataException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void addNotes(SheetMusic music) {
        for (String note : NOTES.split(" ")) {
            music.add(1, note);
        }
    }

    @Test
    public void testWithoutSignsTheMusicIsMediumLoud() {
        SheetMusic music = new SheetMusic("Loud and soft", 100);
        addNotes(music);
        assertEquals(java.util.Collections.nCopies(8, 80), loudness(music));
    }

    @Test
    public void testTheMusicGetsLouder() {
        SheetMusic music = new SheetMusic("Loud and soft", 100);
        music.setLoudness(Loudness.SOFT);
        music.changeLoudness(4, Loudness.VERY_LOUD);
        addNotes(music);
        // From 49 to 112 in 4 steps
        assertEquals(List.of(49, 65, 81, 96, 112, 112, 112, 112), loudness(music));
    }

    @Test
    public void testTheMusicGetsSofterAndStopsSuddenly() {
        SheetMusic music = new SheetMusic("Loud and soft", 100);
        SheetMusic.Staff staff = music.addStaff(Clef.TREBLE);
        // Not in order: that doesn't matter
        staff.setLoudnessAt(6, Loudness.VERY_LOUD);
        staff.changeLoudnessAt(2, 4, Loudness.VERY_SOFT);
        addNotes(music);
        assertEquals(List.of(80, 80, 80, 68, 57, 45, 112, 112), loudness(music));
        assertEquals(List.of("ff"), letters(music, Loudness.VERY_LOUD));
        assertEquals(List.of(), letters(music, Loudness.VERY_SOFT), "At the same moment, only the last letters count");
    }

    @Test
    public void testOneStaffIsLouderThanTheOther() {
        SheetMusic music = new SheetMusic("Loud and soft", 100);
        SheetMusic.Staff right = music.addStaff(Clef.TREBLE);
        SheetMusic.Staff left = music.addStaff(Clef.BASS);
        right.setLoudness(Loudness.LOUD);
        right.add(1, "C5");
        left.add(1, "C3");
        assertEquals(List.of(96, 80), loudness(music));
    }

    @Test
    public void testAHoldDoesNotMoveTheLoudness() {
        SheetMusic music = new SheetMusic("Loud and soft", 100);
        music.setLoudness(Loudness.SOFT);
        music.add(2, "C4");
        music.hold();
        music.setLoudness(Loudness.LOUD);
        music.add(1, "D4");
        assertEquals(List.of(49, 96), loudness(music));
    }

    @Test
    public void testWrongLoudness() {
        SheetMusic music = new SheetMusic("Loud and soft", 100);
        assertThrows(IllegalArgumentException.class, () -> music.setLoudness(null));
        assertThrows(IllegalArgumentException.class, () -> music.changeLoudness(2, null));
        assertThrows(IllegalArgumentException.class, () -> music.changeLoudness(0, Loudness.LOUD));
        addNotes(music);
        SheetMusic.Staff staff = music.addStaff(Clef.BASS);
        assertThrows(IllegalStateException.class, () -> music.setLoudness(Loudness.LOUD), "Which staff?");
        assertThrows(IllegalArgumentException.class, () -> staff.setLoudnessAt(-1, Loudness.LOUD));
        staff.changeLoudnessAt(0, 4, Loudness.LOUD);
        music.page(WIDTH);
        staff.changeLoudnessAt(2, 4, Loudness.SOFT);
        String message = assertThrows(IllegalArgumentException.class, () -> music.page(WIDTH)).getMessage();
        assertTrue(message.contains("from beat 0.0 to beat 4.0"), message);
        SheetMusic same = new SheetMusic("Loud and soft", 100);
        same.changeLoudness(4, Loudness.MEDIUM_LOUD);
        addNotes(same);
        message = assertThrows(IllegalArgumentException.class, () -> same.page(WIDTH)).getMessage();
        assertTrue(message.contains("MEDIUM_LOUD already"), message);
        assertThrows(IllegalArgumentException.class, () -> Loudness.of("loud"));
        assertSame(Loudness.VERY_SOFT, Loudness.of("pp"));
    }

    /// The signs of this loudness on all pages.
    private static List<String> letters(SheetMusic music, Loudness loudness) {
        Rectangle2D size = MusicFont.shape(loudness.glyph()).getBounds2D();
        return music.page(WIDTH).lines().stream().flatMap(line -> line.marks().stream()).map(mark -> mark.shape().getBounds2D())
                .filter(place -> Math.abs(place.getWidth() - size.getWidth()) < 1e-3
                        && Math.abs(place.getHeight() - size.getHeight()) < 1e-3)
                .map(place -> loudness.sign()).toList();
    }

    @Test
    public void testForAPianoOneSignIsForBothHands() {
        SheetMusic music = new SheetMusic("Loud and soft", 100);
        SheetMusic.Staff right = music.addStaff(Clef.TREBLE);
        SheetMusic.Staff left = music.addStaff(Clef.BASS);
        right.setLoudness(Loudness.SOFT);
        left.setLoudness(Loudness.SOFT);
        right.add(4, "C5");
        left.add(4, "C3");
        assertEquals(List.of("p"), letters(music, Loudness.SOFT));
        SheetMusic two = new SheetMusic("Loud and soft", 100);
        for (String name : List.of("Violin", "Cello")) {
            SheetMusic.Staff staff = two.addStaff(name, Clef.TREBLE);
            staff.setLoudness(Loudness.SOFT);
            staff.add(4, "C5");
        }
        assertEquals(List.of("p", "p"), letters(two, Loudness.SOFT));
    }

    /// Low notes, short notes and long signs that continue on the next line: the signs touch nothing.
    @Test
    public void testTheSignsForLoudAndSoftTouchNothing() {
        SheetMusic music = new SheetMusic("Loud and soft", 100);
        SheetMusic.Staff staff = music.addStaff("Violin", Clef.TREBLE);
        SheetMusic.Staff low = music.addStaff("Cello", Clef.BASS);
        Loudness[] all = Loudness.values();
        for (int i = 0; i < 24; i++) {
            staff.setLoudness(all[i % 6]);
            staff.changeLoudness(i % 5 + 0.5, all[(i + 1) % 6]);
            low.setLoudness(all[(i + 3) % 6]);
            staff.add(0.5, 55 + i % 7);
            staff.add(i % 5 + 0.5, 72 - i % 3);
            low.add(i % 5 + 1, 36 + i);
        }
        for (double width : new double[] {60, WIDTH, 250}) {
            for (Engraver.Line line : music.page(width).lines()) {
                List<Rectangle2D> signs = new ArrayList<>();
                List<Rectangle2D> notes = new ArrayList<>();
                for (Engraver.Mark mark : line.marks()) {
                    Rectangle2D place = mark.shape().getBounds2D();
                    if (isLoudness(place)) {
                        signs.add(place);
                    } else if (mark.end() > 0) {
                        notes.add(place);
                    }
                }
                assertFalse(signs.isEmpty());
                for (Rectangle2D sign : signs) {
                    assertTrue(sign.getMaxX() <= width && sign.getMaxY() <= line.bottom() + 1e-6, width + " " + sign);
                    assertTrue(notes.stream().noneMatch(sign::intersects), width + ": " + sign + " touches a note");
                    for (Rectangle2D other : signs) {
                        assertTrue(other == sign || !other.intersects(sign), width + ": " + sign + " touches " + other);
                    }
                }
            }
        }
    }

    private static boolean isLoudness(Rectangle2D place) {
        return Stream.of(Loudness.values()).map(loudness -> MusicFont.shape(loudness.glyph()).getBounds2D())
                .anyMatch(size -> Math.abs(place.getWidth() - size.getWidth()) < 1e-3
                        && Math.abs(place.getHeight() - size.getHeight()) < 1e-3);
    }

    private static List<Engraver.Mark> marks(SheetMusic music) {
        return music.page(WIDTH).lines().getFirst().marks();
    }

    @Test
    public void testTheEndLine() {
        SheetMusic music = scale(4);
        int marks = marks(music).size();
        music.noEndLine();
        assertEquals(marks - 1, marks(music).size());
    }

    @Test
    public void testTheTempoIsOnThePaper() {
        assertEquals(1 + 2, scale(4).page(WIDTH).marks().size(), "The title, a note and a number");
        assertEquals(2, new SheetMusic("", 72.5).page(WIDTH).marks().size());
    }

    @Test
    public void testThePaperOfTheWindow() {
        SheetMusic.Paper paper = scale(200).new Paper();
        assertEquals(new Dimension(1100, 720), paper.getPreferredScrollableViewportSize());
        int height = paper.getPreferredSize().height;
        assertTrue(height > 720, "Long music is higher than the window");
        paper.zoom(1.5);
        assertTrue(paper.getPreferredSize().height > height);
        assertTrue(scale(4).new Paper().getPreferredScrollableViewportSize().height < 300, "Short music has a small window");
    }

    /// The beat comes from somebody else, who also makes the sound.
    @Test
    public void testThePaperInAWindowOfYourOwn() {
        SheetMusic music = scale(4);
        double[] beat = {-1};
        SheetMusic.Following panel = (SheetMusic.Following) music.panel(() -> beat[0]);
        panel.setSize(1100, 300);
        layOut(panel);
        assertEquals(0, redNow(panel));
        beat[0] = 2;
        assertTrue(redNow(panel) > 20);
        beat[0] = -1;
        assertEquals(0, redNow(panel));
        assertThrows(IllegalStateException.class, () -> music.add(1, "C4"));
        assertThrows(NullPointerException.class, () -> scale(4).panel(null));
    }

    @Test
    public void testAPanelTellsAtOnceThatTheNotesDontFit() {
        SheetMusic music = new SheetMusic("Three voices", 100);
        SheetMusic.Staff staff = music.addStaff(Clef.TREBLE);
        staff.addAt(0, 4, "C4");
        staff.addAt(1, 3, "E4");
        staff.addAt(2, 2, "G4");
        assertThrows(IllegalArgumentException.class, () -> music.panel(() -> 0));
    }

    @Test
    public void testAKeyInAPictureOfYourOwn() {
        // Five lines and a clef, and then the sharps or flats
        assertEquals(6, Engraver.key(Clef.TREBLE, C).size());
        assertEquals(8, Engraver.key(Clef.TREBLE, KeySignature.of("D")).size());
        assertEquals(12, Engraver.key(Clef.BASS, KeySignature.of("Gb")).size());

        BufferedImage picture = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = picture.createGraphics();
        SheetMusic.drawKey(g, Clef.TREBLE, "C#", 100, 50, 24);
        g.dispose();
        List<Integer> used = IntStream.range(0, 200 * 100).filter(i -> picture.getRGB(i % 200, i / 200) != 0).boxed().toList();
        // Seven sharps: 11.3 distances of 6 pixels wide, with the middle at 100
        assertEquals(66, used.stream().mapToInt(i -> i % 200).min().orElseThrow(), 1);
        assertEquals(134, used.stream().mapToInt(i -> i % 200).max().orElseThrow(), 1);
        assertTrue(used.stream().allMatch(i -> i / 200 > 50 - 30 && i / 200 < 50 + 30));
        assertThrows(IllegalArgumentException.class, () -> SheetMusic.drawKey(picture.createGraphics(), Clef.TREBLE, "G#", 0, 0, 24));
    }

    /// Without a screen, nobody else gives the parts of a window their places.
    private static void layOut(Container container) {
        container.doLayout();
        for (Component part : container.getComponents()) {
            if (part instanceof Container inner) {
                layOut(inner);
            }
        }
    }

    private static int redNow(SheetMusic.Following panel) {
        panel.showNow();
        BufferedImage picture = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        panel.printAll(g);
        g.dispose();
        return (int) IntStream.of(picture.getRGB(0, 0, picture.getWidth(), picture.getHeight(), null, 0, picture.getWidth()))
                .filter(pixel -> pixel == new Color(0xC8452F).getRGB()).count();
    }

    // The music

    @Test
    public void testYouHearWhatYouSee() {
        SheetMusic music = new SheetMusic("Two hands", 100);
        SheetMusic.Staff right = music.addStaff(Clef.TREBLE);
        SheetMusic.Staff left = music.addStaff(Clef.BASS);
        right.add(1, "C5");
        right.addRest(1);
        right.add(1, "F#5", "D5");
        left.add(4, "C3");
        left.addRest(1);
        assertEquals(5, music.beats());
        assertEquals(3, right.beats());
        SimpleSound sound = music.sound(Instrument.PIANO);
        assertEquals(5, sound.beats());
        assertEquals(List.of(48, 72), sound.notesAt(0.5));
        assertEquals(List.of(48), sound.notesAt(1.5));
        assertEquals(List.of(48, 74, 78), sound.notesAt(2.5));
        assertEquals(List.of(), sound.notesAt(4.5));
    }

    @Test
    public void testEverybodyWaitsAtAHoldSign() {
        SheetMusic music = new SheetMusic("Two hands", 100);
        SheetMusic.Staff right = music.addStaff(Clef.TREBLE);
        SheetMusic.Staff left = music.addStaff(Clef.BASS);
        right.add(2, "C5");
        right.hold();
        right.add(2, "D5");
        left.add(1, "C3");
        left.add(3, "E3");
        assertEquals(4, music.beats(), "On paper, nothing changes");
        SimpleSound sound = music.sound(Instrument.PIANO);
        // The C sounds 4 beats, the D comes later, and the E waits too
        assertEquals(6, sound.beats());
        assertEquals(List.of(48, 72), sound.notesAt(0.5));
        assertEquals(List.of(52, 72), sound.notesAt(3.9));
        assertEquals(List.of(52, 74), sound.notesAt(4));
        assertEquals(List.of(52, 74), sound.notesAt(5.9));
        // The red notes follow the sound
        assertEquals(-1, music.toPaper(-1));
        assertEquals(0.5, music.toPaper(0.5));
        assertEquals(1, music.toPaper(1));
        assertEquals(1.5, music.toPaper(2.5), 1e-9, "Halfway from the E at beat 1 to the D, which sounds at beat 4");
        assertTrue(music.toPaper(3.9) > 1.9 && music.toPaper(3.9) < 2, "Still the C");
        assertEquals(2, music.toPaper(4));
        assertEquals(3.5, music.toPaper(5.5));
    }

    @Test
    public void testEverybodyWaitsAtARest() {
        SheetMusic music = new SheetMusic("Silence", 100);
        music.add(2, "C5");
        music.addRest(2);
        music.hold();
        music.add(4, "D5");
        assertEquals(8, music.beats());
        SimpleSound sound = music.sound(Instrument.PIANO);
        assertEquals(10, sound.beats());
        assertEquals(List.of(72), sound.notesAt(1.9));
        assertEquals(List.of(), sound.notesAt(2));
        assertEquals(List.of(), sound.notesAt(5.9));
        assertEquals(List.of(74), sound.notesAt(6));
        assertEquals(3, music.toPaper(4), 1e-9);
        assertEquals(4, music.toPaper(6));
        // The last thing can be a rest too
        SheetMusic end = scale(2);
        end.addRest(2);
        end.hold();
        assertEquals(6, end.sound(Instrument.PIANO).beats());
    }

    @Test
    public void testARestWithAHoldSignStandsAlone() {
        assertEquals(List.of(192), rests(192, 192, 0));
        assertEquals(List.of(96, 96, 192), rests(96, 96, 96), "Without the sign, the first two are one rest");
        assertEquals(List.of(384), rests(0, 384, 0), "A whole bar");
    }

    /// The lengths of the rests in a bar without notes, or with a note before them. The one in the middle has a hold sign.
    private static List<Integer> rests(int before, int held, int after) {
        List<Bars.Sound> sounds = new ArrayList<>(List.of(new Bars.Sound(before, held, List.of(), null, true)));
        if (after == 0 && before > 0) {
            sounds.add(new Bars.Sound(0, before, List.of(Pitch.of("C5")), null, false));
        }
        Bars.Bar bar = Bars.of(List.of(sounds), List.of(Clef.TREBLE), Meter.FOUR_FOUR, KeySignature.NONE, 0, 384).getFirst();
        List<Bars.Item> rests = bar.items().stream().filter(Bars.Item::isRest).toList();
        assertEquals(List.of(before + held), rests.stream().filter(rest -> rest.held).map(Bars.Item::end).toList());
        return rests.stream().map(rest -> rest.ticks).toList();
    }

    @Test
    public void testTheHoldSignOfAWholeBarIsAboveTheRest() {
        SheetMusic music = new SheetMusic("Hold", 100);
        music.addRest(4);
        List<Rectangle2D> without = marks(music).stream().map(mark -> mark.shape().getBounds2D()).toList();
        music.hold();
        List<Rectangle2D> places = marks(music).stream().map(mark -> mark.shape().getBounds2D()).toList();
        assertEquals(without.size() + 1, places.size());
        // The sign is the highest, and the rest is the only thing below it that isn't a line of the staff
        Rectangle2D sign = places.stream().min(Comparator.comparingDouble(Rectangle2D::getMinY)).orElseThrow();
        assertTrue(places.stream().anyMatch(place -> place != sign && place.getWidth() < 2 && place.getHeight() < 1
                && Math.abs(place.getCenterX() - sign.getCenterX()) < 0.1));
    }

    @Test
    public void testTheClefFollowsTheNotes() {
        assertEquals(Clef.TREBLE.glyph(), 0xE050);
        SheetMusic low = new SheetMusic("Low", 100);
        low.add(1, "C2");
        SheetMusic high = new SheetMusic("Low", 100);
        high.addStaff(Clef.BASS).add(1, "C2");
        assertEquals(high.page(WIDTH).lines().getFirst().marks().size(), low.page(WIDTH).lines().getFirst().marks().size());
    }

    @Test
    public void testEmptyMusicIsAnEmptyBar() {
        SheetMusic music = new SheetMusic("Nothing", 100);
        assertEquals(0, music.beats());
        assertEquals(1, music.page(WIDTH).lines().size());
    }

    @Test
    public void testErrorsTellWhatIsWrong() {
        assertThrows(IllegalArgumentException.class, () -> new SheetMusic("Slow", 5));
        SheetMusic music = new SheetMusic("Wrong", 100);
        assertThrows(IllegalArgumentException.class, () -> music.add(1, "H4"));
        assertThrows(IllegalArgumentException.class, () -> music.add(1, 128));
        assertThrows(IllegalArgumentException.class, () -> music.add(0, "C4"));
        assertThrows(IllegalArgumentException.class, () -> music.add(0.3, "C4"));
        assertThrows(IllegalArgumentException.class, () -> music.add(1, new String[0]));
        assertThrows(IllegalArgumentException.class, () -> music.addRest(-1));
        assertThrows(IllegalArgumentException.class, () -> music.setTime(4, 3));
        assertThrows(IllegalArgumentException.class, () -> music.setTime(0, 4));
        assertThrows(IllegalArgumentException.class, () -> music.setUpbeat(-1));
        assertThrows(IllegalArgumentException.class, () -> music.addText(-1, "Am"));
        assertThrows(IllegalArgumentException.class, () -> music.addStaff(null));
        assertThrows(IllegalStateException.class, music::hold);
        assertEquals(0, music.beats());
        music.addStaff(Clef.TREBLE);
        music.addStaff(Clef.BASS);
        assertThrows(IllegalStateException.class, () -> music.add(1, "C4"));
    }

    @Test
    public void testWindowsPlayOneAfterTheOther() throws InterruptedException {
        SimpleSound first = new SimpleSound(Instrument.PIANO, 500);
        first.add(1, 60);
        Turns.Turn turn = Turns.next(first);
        Turns.Turn never = Turns.next(first);
        never.stop();
        for (int i = 0; i < 400 && turn.beat() >= 0; i++) {
            Thread.sleep(5);
        }
        assertEquals(-1, turn.beat());
        assertEquals(-1, never.beat());
    }
}
