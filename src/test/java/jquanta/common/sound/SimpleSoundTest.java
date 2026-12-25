package jquanta.common.sound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sound.midi.MidiEvent;
import javax.sound.midi.Sequence;
import javax.sound.midi.ShortMessage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// All tests are silent: they check the messages that go to the synthesizer, and the clock.
public class SimpleSoundTest {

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

    private static SimpleSound twoChords() {
        SimpleSound sound = new SimpleSound(Instrument.PIANO, 120);
        sound.add(4, 60, 64, 67);
        sound.add(2, 59, 62, 67);
        return sound;
    }

    private static List<String> messages(Sequence sequence) {
        List<String> messages = new ArrayList<>();
        for (int i = 0; i < sequence.getTracks()[0].size(); i++) {
            MidiEvent event = sequence.getTracks()[0].get(i);
            if (event.getMessage() instanceof ShortMessage message) {
                String what = switch (message.getCommand()) {
                    case ShortMessage.NOTE_ON -> "on ";
                    case ShortMessage.NOTE_OFF -> "off ";
                    default -> "program ";
                };
                messages.add(event.getTick() + " " + what + message.getData1());
            }
        }
        return messages;
    }

    @Test
    public void testNotesComeAfterEachOther() {
        SimpleSound sound = twoChords();
        assertEquals(6, sound.beats());
        assertEquals(List.of(60, 64, 67), sound.notesAt(0));
        assertEquals(List.of(60, 64, 67), sound.notesAt(3.99));
        assertEquals(List.of(59, 62, 67), sound.notesAt(4));
        assertEquals(List.of(), sound.notesAt(6));
    }

    @Test
    public void testTheMessagesForTheSynthesizer() throws Exception {
        SimpleSound sound = new SimpleSound(Instrument.STRINGS, 120);
        sound.add(1, 60);
        sound.addRest(1);
        sound.add(1, 60, 64);
        assertEquals(List.of("0 program 48", "0 on 60", "479 off 60", "960 on 60", "960 on 64", "1439 off 60", "1439 off 64"),
                messages(sound.sequence()));
        // 3 beats at 120 beats per minute are 1.5 seconds
        assertEquals(1.5e6, sound.sequence().getMicrosecondLength(), 2e3);
    }

    @Test
    public void testLoudAndSoft() throws Exception {
        SimpleSound sound = new SimpleSound(Instrument.PIANO, 120);
        sound.add(1, 60);
        sound.setLoudness(Loudness.VERY_SOFT);
        sound.add(1, 60, 64);
        sound.setLoudness(127);
        sound.addAt(0, 1, 72);
        List<Integer> loudness = new ArrayList<>();
        var track = sound.sequence().getTracks()[0];
        for (int i = 0; i < track.size(); i++) {
            if (track.get(i).getMessage() instanceof ShortMessage message && message.getCommand() == ShortMessage.NOTE_ON) {
                loudness.add(message.getData2());
            }
        }
        assertEquals(List.of(80, 127, 33, 33), loudness);
        for (int wrong : new int[] {-1, 0, 128}) {
            assertThrows(IllegalArgumentException.class, () -> sound.setLoudness(wrong));
        }
        assertThrows(IllegalArgumentException.class, () -> sound.setLoudness(null));
    }

    @Test
    public void testAMelodyAboveAChord() {
        SimpleSound sound = new SimpleSound(Instrument.GUITAR, 100);
        sound.add(4, 60, 64, 67);
        sound.addAt(0, 1, 72);
        sound.addAt(1, 1, 74);
        assertEquals(4, sound.beats());
        assertEquals(List.of(60, 64, 67, 72), sound.notesAt(0.5));
        assertEquals(List.of(60, 64, 67, 74), sound.notesAt(1.5));
        sound.add(1, 48);
        assertEquals(List.of(48), sound.notesAt(4));
    }

    @Test
    public void testTheClockRunsWithTheMusic() throws InterruptedException {
        SimpleSound sound = new SimpleSound(Instrument.PIANO, 500);
        sound.add(2, 60);
        assertEquals(0, sound.beat());
        assertFalse(sound.isPlaying());
        sound.start();
        assertTrue(sound.isPlaying());
        // 2 beats at 500 beats per minute are 0.24 seconds
        Thread.sleep(60);
        double early = sound.beat();
        assertTrue(early >= 0.5, "beat " + early);
        Thread.sleep(300);
        assertEquals(2, sound.beat());
        assertFalse(sound.isPlaying());
        sound.start();
        assertTrue(sound.beat() < 2, "It starts again");
        sound.stop();
        assertFalse(sound.isPlaying());
    }

    @Test
    public void testWithoutSoundNothingWaits() {
        SimpleSound sound = new SimpleSound(Instrument.PIANO, 10);
        sound.add(1000, 60);
        assertTimeoutPreemptively(Duration.ofSeconds(5), sound::play);
        assertFalse(sound.isPlaying());
    }

    @Test
    public void testAnEmptySoundIsDoneAtOnce() {
        SimpleSound sound = new SimpleSound(Instrument.PIANO, 100);
        sound.play();
        assertEquals(0, sound.beats());
        assertFalse(sound.isPlaying());
    }

    @Test
    public void testWrongNotesAndBeats() {
        SimpleSound sound = twoChords();
        assertThrows(IllegalArgumentException.class, () -> sound.add(1, 128));
        assertThrows(IllegalArgumentException.class, () -> sound.add(1, 60, -1));
        assertThrows(IllegalArgumentException.class, () -> sound.add(1));
        assertThrows(IllegalArgumentException.class, () -> sound.add(0, 60));
        assertThrows(IllegalArgumentException.class, () -> sound.addAt(-1, 1, 60));
        assertThrows(IllegalArgumentException.class, () -> sound.addRest(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new SimpleSound(Instrument.PIANO, 0));
        assertThrows(IllegalArgumentException.class, () -> new SimpleSound(null, 100));
        assertEquals(6, sound.beats(), "A wrong note adds nothing");
    }

    @Test
    public void testEveryInstrumentHasItsOwnChannel() {
        assertEquals(Instrument.values().length,
                java.util.Arrays.stream(Instrument.values()).mapToInt(Instrument::channel).distinct().count());
        assertEquals("Piano", Instrument.PIANO.toString());
    }
}
