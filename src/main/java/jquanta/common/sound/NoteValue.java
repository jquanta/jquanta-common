package jquanta.common.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/// How long a note is on paper: a whole note, a half, a quarter, and so on. A dot makes it half as long again. Three notes of a
/// triplet are as long as two normal ones.
///
/// Times are in ticks, so that they are always exact: a quarter note has 96 of them.
///
/// @param halvings 0 for a whole note, 1 for a half note, 2 for a quarter note, up to 6
record NoteValue(int halvings, boolean dot, boolean triplet) {

    static final int QUARTER = 96;
    static final int WHOLE = 4 * QUARTER;
    static final int EIGHTH = QUARTER / 2;
    private static final int SHORTEST = 6;
    /// From long to short.
    private static final List<NoteValue> PLAIN = IntStream.rangeClosed(0, SHORTEST).boxed()
            .flatMap(halvings -> Stream.of(new NoteValue(halvings, true, false),
                    new NoteValue(halvings, false, false))).toList();
    private static final List<NoteValue> TRIPLETS = IntStream.rangeClosed(1, SHORTEST)
            .mapToObj(halvings -> new NoteValue(halvings, false, true)).toList();

    int ticks() {
        int ticks = WHOLE >> halvings;
        return triplet ? ticks * 2 / 3 : dot ? ticks * 3 / 2 : ticks;
    }

    /// Does it have flags, or beams to its neighbors? How many?
    int flags() {
        return Math.max(0, halvings - 2);
    }

    /// The ticks of so many beats.
    static int ticksOf(double beats) {
        double exact = beats * QUARTER;
        int ticks = (int) Math.round(exact);
        if (Math.abs(exact - ticks) > 0.05 || ticks % 6 != 0 && ticks % 4 != 0) {
            throw new IllegalArgumentException("Sheet music has no note of " + beats + " beats. Take 4, 2, 1, 0.5, 0.25 or 0.125, or "
                    + "add some of them. For a triplet, take 1.0 / 3.");
        }
        return ticks;
    }

    /// The value with exactly this length, if there is one.
    static Optional<NoteValue> exactly(int ticks) {
        return Stream.concat(PLAIN.stream(), TRIPLETS.stream()).filter(value -> value.ticks() == ticks).findFirst();
    }

    /// Writes a note as one value, or as several that are tied together. A new one starts at a beat if that is easier to read.
    ///
    /// @param start where it starts in its bar
    /// @param ticks how long it is. It ends in the same bar
    static List<NoteValue> ofNote(int start, int ticks, Meter meter) {
        int nextBeat = (start / meter.beat() + 1) * meter.beat();
        boolean onBeat = start % meter.beat() == 0;
        boolean crosses = !onBeat && start + ticks > nextBeat;
        // Between two beats, such as an eighth note, a quarter note and an eighth note
        boolean syncopation = !meter.isCompound() && start % EIGHTH == 0 && ticks <= QUARTER + EIGHTH;
        Optional<NoteValue> one = exactly(ticks);
        if (one.isPresent() && (!crosses || syncopation || one.get().triplet())) {
            return List.of(one.get());
        }
        List<NoteValue> values = new ArrayList<>();
        if (crosses) {
            values.addAll(ofNote(start, nextBeat - start, meter));
            values.addAll(ofNote(nextBeat, start + ticks - nextBeat, meter));
            return values;
        }
        return split(ticks).orElseThrow(() -> new IllegalArgumentException("Sheet music can't show a note of "
                + ticks / (double) QUARTER + " beats at this place. Make it a little longer or shorter."));
    }

    /// The longest values first.
    private static Optional<List<NoteValue>> split(int ticks) {
        if (ticks == 0) {
            return Optional.of(List.of());
        }
        for (NoteValue value : Stream.concat(PLAIN.stream(), TRIPLETS.stream()).toList()) {
            if (value.ticks() <= ticks) {
                Optional<List<NoteValue>> others = split(ticks - value.ticks());
                if (others.isPresent()) {
                    List<NoteValue> values = new ArrayList<>(List.of(value));
                    values.addAll(others.get());
                    return Optional.of(values);
                }
            }
        }
        return Optional.empty();
    }

    /// Writes silence. Each rest starts at a place where such a rest can start, so you can still see the beats.
    static List<NoteValue> ofRest(int start, int end, Meter meter) {
        List<NoteValue> values = new ArrayList<>();
        int now = start;
        while (now < end) {
            NoteValue value = nextRest(now, end, meter);
            values.add(value);
            now += value.ticks();
        }
        return values;
    }

    private static NoteValue nextRest(int now, int end, Meter meter) {
        int longest = meter.restsUpTo();
        Optional<NoteValue> whole = exactly(end - now);
        if (whole.isPresent() && whole.get().triplet()) {
            return whole.get();
        }
        for (List<NoteValue> values : List.of(PLAIN, TRIPLETS)) {
            for (NoteValue value : values) {
                int ticks = value.ticks();
                if (!value.dot() && ticks <= longest && now % ticks == 0 && now + ticks <= end) {
                    return value;
                }
            }
        }
        throw new IllegalArgumentException("Sheet music can't show a rest of " + (end - now) / (double) QUARTER
                + " beats at this place. Do your notes start at a beat, or at a half or a quarter of it?");
    }
}
