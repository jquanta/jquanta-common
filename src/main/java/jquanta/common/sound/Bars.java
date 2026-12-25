package jquanta.common.sound;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;

/// Turns notes with a start and a length into what is written down: bars, voices, rests, ties, beams and accidentals. It
/// doesn't know yet where everything is on the paper. That is the work of the [Engraver].
final class Bars {

    private static final int MIDDLE_LINE = 4;
    private static final int VOICES = 2;
    /// How far a rest reaches below and above its place, in steps. The whole rest is first, and then the half rest, and so on.
    private static final int[] REST_BELOW = {-1, 0, 3, 2, 4, 4, 6};
    private static final int[] REST_ABOVE = {2, 2, 3, 2, 2, 4, 4};

    /// Notes that start and end together. Without notes, it is a rest with a hold sign. All other rests come by themselves.
    ///
    /// @param held they have a hold sign
    record Sound(int start, int ticks, List<Pitch> pitches, Color color, boolean held) {

        int end() {
            return start + ticks;
        }

        double height() {
            return pitches.stream().mapToInt(Pitch::whiteKey).average().orElse(0);
        }
    }

    /// The head of one note.
    static final class Head {
        final Pitch pitch;
        /// Steps above the lowest line of the staff.
        final int step;
        /// It is on the other side of the stem, because its neighbor needs the place.
        boolean otherSide;
        /// The sign before it, or null.
        Integer accidental;
        /// Signs that are too close to each other get their own column, counted from the note to the left.
        int accidentalColumn;

        Head(Pitch pitch, int step) {
            this.pitch = pitch;
            this.step = step;
        }
    }

    /// One note, chord or rest on paper.
    static final class Item {
        final int start;
        final int ticks;
        final NoteValue value;
        final List<Head> heads = new ArrayList<>();
        final Color color;
        boolean wholeBarRest;
        boolean stemUp;
        /// The staff has two voices in this bar.
        boolean shared;
        /// It is a bit to the right, because the other voice needs the place.
        boolean aside;
        /// It has a hold sign.
        boolean held;
        /// It has flags of its own, and no beam to its neighbors.
        boolean flag;
        /// How far a rest is above the middle of the staff, in steps.
        int restStep = MIDDLE_LINE;
        /// The next part of the same note.
        Item tiedTo;
        /// The part of the same note before this one.
        Item tiedFrom;
        /// Where it is on the paper. The engraver decides.
        double x;
        int line;

        Item(int start, int ticks, NoteValue value, Color color) {
            this.start = start;
            this.ticks = ticks;
            this.value = value;
            this.color = color;
        }

        boolean isRest() {
            return heads.isEmpty();
        }

        int end() {
            return start + ticks;
        }

        int lowest() {
            return heads.getFirst().step;
        }

        int highest() {
            return heads.getLast().step;
        }
    }

    /// The notes of one voice in one bar.
    static final class Voice {
        final List<Item> items = new ArrayList<>();
        /// Notes with a beam between them. A note that is alone has a flag.
        final List<List<Item>> beams = new ArrayList<>();
        final List<List<Item>> triplets = new ArrayList<>();
    }

    /// One bar.
    ///
    /// @param number 1 for the first whole bar, and 0 for an upbeat
    /// @param staves the voices of every staff
    record Bar(int number, int start, int end, List<List<Voice>> staves) {

        List<Item> items() {
            return staves.stream().flatMap(List::stream).flatMap(voice -> voice.items.stream()).toList();
        }
    }

    private final Meter meter;
    private final KeySignature key;
    private final int upbeat;

    private Bars(Meter meter, KeySignature key, int upbeat) {
        this.meter = meter;
        this.key = key;
        this.upbeat = upbeat;
    }

    /// Writes all staves.
    ///
    /// @param sounds the notes of every staff
    /// @param clefs  the clef of every staff
    static List<Bar> of(List<List<Sound>> sounds, List<Clef> clefs, Meter meter, KeySignature key, int upbeat, int end) {
        Bars writer = new Bars(meter, key, upbeat);
        List<Bar> bars = writer.emptyBars(end);
        for (int staff = 0; staff < sounds.size(); staff++) {
            List<Sound> heldRests = sounds.get(staff).stream().filter(sound -> sound.pitches.isEmpty()).toList();
            List<List<Sound>> voices = voices(sounds.get(staff).stream().filter(sound -> !sound.pitches.isEmpty()).toList(), staff);
            List<Map<Integer, List<Item>>> written = new ArrayList<>();
            for (List<Sound> voice : voices) {
                written.add(writer.write(voice, bars, clefs.get(staff)));
            }
            Map<Integer, Integer> before = Map.of();
            for (int i = 0; i < bars.size(); i++) {
                Bar bar = bars.get(i);
                List<List<Item>> here = new ArrayList<>();
                for (Map<Integer, List<Item>> voice : written) {
                    if (voice.containsKey(i)) {
                        here.add(voice.get(i));
                    }
                }
                List<Voice> filled = writer.fill(bar, here, heldRests);
                before = writer.addAccidentals(filled, before);
                filled.forEach(voice -> voice.items.forEach(Bars::placeHeads));
                bar.staves.add(filled);
            }
        }
        return bars;
    }

    private List<Bar> emptyBars(int end) {
        List<Bar> bars = new ArrayList<>();
        int start = 0;
        if (upbeat > 0) {
            bars.add(new Bar(0, 0, upbeat, new ArrayList<>()));
            start = upbeat;
        }
        while (start < end || bars.isEmpty()) {
            int number = bars.isEmpty() ? 1 : bars.getLast().number + 1;
            bars.add(new Bar(number, start, start + meter.bar(), new ArrayList<>()));
            start += meter.bar();
        }
        return bars;
    }

    /// Gives every note a voice, so that notes in one voice never sound at the same time. Notes that start and end together
    /// become one chord.
    private static List<List<Sound>> voices(List<Sound> sounds, int staff) {
        Map<List<Integer>, Sound> chords = new HashMap<>();
        for (Sound sound : sounds) {
            chords.merge(List.of(sound.start, sound.ticks), sound, (one, other) -> {
                List<Pitch> both = new ArrayList<>(one.pitches);
                both.addAll(other.pitches);
                return new Sound(one.start, one.ticks, both, one.color, one.held || other.held);
            });
        }
        List<Sound> sorted = new ArrayList<>(chords.values());
        sorted.sort(Comparator.comparingInt(Sound::start).thenComparing(Comparator.comparingDouble(Sound::height).reversed()));
        List<List<Sound>> voices = new ArrayList<>();
        for (Sound sound : sorted) {
            List<Sound> best = null;
            for (List<Sound> voice : voices) {
                boolean free = voice.getLast().end() <= sound.start;
                if (free && (best == null || leap(voice, sound) < leap(best, sound))) {
                    best = voice;
                }
            }
            if (best == null) {
                if (voices.size() == VOICES) {
                    throw new IllegalArgumentException("At beat " + sound.start / (double) NoteValue.QUARTER + ", staff "
                            + (staff + 1) + " needs more than two voices. Put some notes on another staff.");
                }
                best = new ArrayList<>();
                voices.add(best);
            }
            best.add(sound);
        }
        return voices;
    }

    private static double leap(List<Sound> voice, Sound next) {
        return Math.abs(voice.getLast().height() - next.height());
    }

    /// Cuts the notes of one voice at the bar lines, and into values that exist on paper. The parts are tied.
    private Map<Integer, List<Item>> write(List<Sound> voice, List<Bar> bars, Clef clef) {
        Map<Integer, List<Item>> written = new HashMap<>();
        for (Sound sound : voice) {
            Item before = null;
            for (int i = 0; i < bars.size(); i++) {
                Bar bar = bars.get(i);
                int start = Math.max(sound.start, bar.start);
                int end = Math.min(sound.end(), bar.end);
                if (start >= end) {
                    continue;
                }
                for (NoteValue value : NoteValue.ofNote(place(bar, start), end - start, meter)) {
                    Item item = new Item(start, value.ticks(), value, sound.color);
                    sound.pitches.stream().distinct()
                            .map(pitch -> new Head(pitch, clef.stepOf(pitch)))
                            .sorted(Comparator.comparingInt((Head head) -> head.step).thenComparingInt(head -> head.pitch.midi()))
                            .forEach(item.heads::add);
                    if (before != null) {
                        before.tiedTo = item;
                        item.tiedFrom = before;
                    }
                    before = item;
                    written.computeIfAbsent(i, _ -> new ArrayList<>()).add(item);
                    start += value.ticks();
                }
            }
            // Everybody waits at the end of the note, so only its last part has the sign
            before.held = sound.held;
        }
        return written;
    }

    /// Where a moment is in its bar. The notes of an upbeat are the last ones of a bar that isn't complete.
    private int place(Bar bar, int tick) {
        return tick - bar.end + meter.bar();
    }

    /// Adds the rests, the beams and the stems to the voices of one staff in one bar.
    private List<Voice> fill(Bar bar, List<List<Item>> parts, List<Sound> heldRests) {
        List<Voice> voices = new ArrayList<>();
        boolean cut = heldRests.stream().anyMatch(rest -> isInside(rest.start, bar.start, bar.end)
                || isInside(rest.end(), bar.start, bar.end));
        if (parts.isEmpty() && (cut || bar.end - bar.start < meter.bar())) {
            // An upbeat isn't a whole bar, so it gets normal rests. So does a bar in which players wait halfway
            Voice silent = new Voice();
            addRests(silent, bar, bar.start, bar.end, heldRests);
            return List.of(silent);
        }
        if (parts.isEmpty()) {
            Item rest = new Item(bar.start, bar.end - bar.start, new NoteValue(0, false, false), null);
            rest.wholeBarRest = true;
            rest.held = isHeld(rest, heldRests);
            Voice silent = new Voice();
            silent.items.add(rest);
            return List.of(silent);
        }
        List<List<Item>> highFirst = new ArrayList<>(parts);
        highFirst.sort(Comparator.comparingDouble(Bars::height).reversed());
        for (List<Item> part : highFirst) {
            Voice voice = new Voice();
            boolean shared = parts.size() > 1;
            boolean upper = part == highFirst.getFirst();
            int now = bar.start;
            for (Item item : part) {
                addRests(voice, bar, now, item.start, heldRests);
                voice.items.add(item);
                now = item.end();
            }
            addRests(voice, bar, now, bar.end, heldRests);
            voice.items.forEach(item -> item.shared = shared);
            group(voice, bar);
            chooseStems(voice, shared, upper);
            if (shared) {
                moveRests(voice, upper);
            }
            voices.add(voice);
        }
        if (voices.size() > 1) {
            makePlace(voices.get(0), voices.get(1));
            moveRestsAway(voices.get(0), voices.get(1));
        }
        return voices;
    }

    private static double height(List<Item> items) {
        return items.stream().flatMap(item -> item.heads.stream()).mapToInt(head -> head.step).average().orElse(0);
    }

    private void addRests(Voice voice, Bar bar, int from, int to, List<Sound> heldRests) {
        // A rest with a hold sign is written on its own, and not as a part of a longer rest
        TreeSet<Integer> cuts = new TreeSet<>(List.of(to));
        heldRests.stream().flatMap(rest -> Stream.of(rest.start, rest.end())).filter(tick -> isInside(tick, from, to))
                .forEach(cuts::add);
        int now = from;
        for (int cut : cuts) {
            for (NoteValue value : NoteValue.ofRest(place(bar, now), place(bar, cut), meter)) {
                Item rest = new Item(now, value.ticks(), value, null);
                rest.held = isHeld(rest, heldRests);
                voice.items.add(rest);
                now += value.ticks();
            }
        }
    }

    private static boolean isInside(int tick, int from, int to) {
        return tick > from && tick < to;
    }

    /// Everybody waits at the end of a rest, just like with notes.
    private static boolean isHeld(Item rest, List<Sound> heldRests) {
        return heldRests.stream().anyMatch(held -> held.end() == rest.end());
    }

    /// Finds the notes that share a beam, and the triplets.
    private void group(Voice voice, Bar bar) {
        List<Item> group = new ArrayList<>();
        int window = -1;
        for (Item item : voice.items) {
            int time = beamTime(voice, bar, item);
            int mine = item.isRest() || item.value.flags() == 0 ? -1 : place(bar, item.start) / time * 1000 + time;
            if (mine != window || mine == -1) {
                close(group, voice.beams);
                group = new ArrayList<>();
            }
            window = mine;
            if (mine != -1) {
                group.add(item);
            }
        }
        close(group, voice.beams);
        for (Item item : voice.items) {
            item.flag = !item.isRest() && item.value.flags() > 0 && voice.beams.stream().noneMatch(beam -> beam.contains(item));
        }

        List<Item> triplet = new ArrayList<>();
        int sum = 0;
        for (Item item : voice.items) {
            if (!item.value.triplet()) {
                triplet = new ArrayList<>();
                sum = 0;
                continue;
            }
            triplet.add(item);
            sum += item.ticks;
            if (sum % 12 == 0) {
                voice.triplets.add(triplet);
                triplet = new ArrayList<>();
                sum = 0;
            }
        }
    }

    private static void close(List<Item> group, List<List<Item>> beams) {
        if (group.size() > 1) {
            beams.add(group);
        }
    }

    /// Eighth notes can share a longer beam, but only if there is nothing shorter between them.
    private int beamTime(Voice voice, Bar bar, Item item) {
        int longTime = meter.beamOfEighths();
        int part = place(bar, item.start) / longTime;
        boolean onlyEighths = voice.items.stream().filter(other -> place(bar, other.start) / longTime == part)
                .allMatch(other -> other.value.flags() == 0 || other.value.equals(new NoteValue(3, false, false)));
        return onlyEighths ? longTime : meter.beam();
    }

    /// One voice: away from the middle of the staff, so the stems stay close to it. Two voices: up for the high one.
    private static void chooseStems(Voice voice, boolean shared, boolean upper) {
        for (Item item : voice.items) {
            item.stemUp = shared ? upper : isUp(List.of(item));
        }
        if (!shared) {
            for (List<Item> beam : voice.beams) {
                boolean up = isUp(beam);
                beam.forEach(item -> item.stemUp = up);
            }
        }
    }

    private static boolean isUp(List<Item> items) {
        List<Head> heads = items.stream().flatMap(item -> item.heads.stream()).toList();
        int above = heads.stream().mapToInt(head -> head.step).max().orElse(MIDDLE_LINE) - MIDDLE_LINE;
        int below = MIDDLE_LINE - heads.stream().mapToInt(head -> head.step).min().orElse(MIDDLE_LINE);
        return below > above;
    }

    /// With two voices, a rest is near the notes of its own voice.
    private static void moveRests(Voice voice, boolean upper) {
        for (int i = 0; i < voice.items.size(); i++) {
            Item rest = voice.items.get(i);
            if (!rest.isRest()) {
                continue;
            }
            Item near = null;
            for (int away = 1; away < voice.items.size() && near == null; away++) {
                for (int j : new int[] {i + away, i - away}) {
                    if (near == null && j >= 0 && j < voice.items.size() && !voice.items.get(j).isRest()) {
                        near = voice.items.get(j);
                    }
                }
            }
            if (near != null) {
                int step = Math.floorDiv(near.lowest() + near.highest(), 4) * 2;
                rest.restStep = upper ? Math.max(step, MIDDLE_LINE + 2) : Math.min(step, MIDDLE_LINE - 2);
            }
        }
    }

    /// A rest never touches a note of the other voice that starts together with it.
    private static void moveRestsAway(Voice high, Voice low) {
        for (Item one : high.items) {
            for (Item other : low.items) {
                if (one.start != other.start) {
                    continue;
                }
                if (one.isRest() && !other.isRest()) {
                    int free = other.highest() + 2 + REST_BELOW[one.value.halvings()];
                    one.restStep = Math.max(one.restStep, Math.ceilDiv(free, 2) * 2);
                } else if (other.isRest() && !one.isRest()) {
                    int free = one.lowest() - 2 - REST_ABOVE[other.value.halvings()];
                    other.restStep = Math.min(other.restStep, Math.floorDiv(free, 2) * 2);
                }
            }
        }
    }

    /// Two voices at the same moment: if their notes would touch, the low voice moves aside.
    private static void makePlace(Voice high, Voice low) {
        for (Item one : high.items) {
            for (Item other : low.items) {
                if (one.start == other.start && !one.isRest() && !other.isRest()) {
                    int between = one.lowest() - other.highest();
                    // One head with two stems is enough for the same note in both voices, but a whole note has no stem
                    int kind = Math.min(one.value.halvings(), 2);
                    boolean sameHead = kind > 0 && kind == Math.min(other.value.halvings(), 2)
                            && one.value.dot() == other.value.dot();
                    other.aside = between < 0 || between == 1 || between == 0 && !sameHead;
                }
            }
        }
    }

    /// A sign is needed when a note is not what the key and the bar so far say. It counts until the end of the bar.
    ///
    /// After the bar line, a note is normal again, but people easily forget that. So if the same note was different in the bar
    /// before, it gets a sign as a reminder, once. The same if it is different in another octave of this bar.
    ///
    /// @param before how each white key was played last in the bar before this one, on the same staff
    /// @return how each white key was played last in this bar
    private Map<Integer, Integer> addAccidentals(List<Voice> voices, Map<Integer, Integer> before) {
        Map<Integer, Integer> signs = new HashMap<>();
        Map<Integer, Integer> last = new HashMap<>();
        List<Item> inOrder = voices.stream().flatMap(voice -> voice.items.stream())
                .sorted(Comparator.comparingInt(item -> item.start)).toList();
        for (Item item : inOrder) {
            for (Head head : item.heads) {
                int white = head.pitch.whiteKey();
                int mine = head.pitch.accidental();
                boolean octave = last.entrySet().stream().anyMatch(other -> other.getValue() != mine
                        && Math.floorMod(other.getKey() - white, 7) == 0 && other.getKey() != white);
                last.put(white, mine);
                if (item.tiedFrom != null) {
                    continue;
                }
                Integer sign = signs.get(white);
                boolean different = mine != (sign != null ? sign : key.accidentalOf(head.pitch.letter()));
                boolean reminder = sign == null && (octave || mine != before.getOrDefault(white, mine));
                if (different || reminder) {
                    head.accidental = mine;
                    signs.put(white, mine);
                }
            }
        }
        return last;
    }

    /// Two notes next to each other don't fit on one side of the stem. And two signs need 6 steps between them.
    private static void placeHeads(Item item) {
        List<Head> heads = item.stemUp ? item.heads : item.heads.reversed();
        for (int i = 1; i < heads.size(); i++) {
            Head before = heads.get(i - 1);
            heads.get(i).otherSide = Math.abs(heads.get(i).step - before.step) <= 1 && !before.otherSide;
        }
        List<Integer> lowest = new ArrayList<>();
        for (Head head : item.heads.reversed()) {
            if (head.accidental == null) {
                continue;
            }
            int column = 0;
            while (column < lowest.size() && lowest.get(column) - head.step < 6) {
                column++;
            }
            if (column == lowest.size()) {
                lowest.add(head.step);
            }
            lowest.set(column, head.step);
            head.accidentalColumn = column;
        }
    }

    /// All moments in this bar at which something starts.
    static List<Integer> moments(Bar bar) {
        TreeSet<Integer> moments = new TreeSet<>(List.of(bar.start));
        bar.items().stream().filter(item -> !item.wholeBarRest).forEach(item -> moments.add(item.start));
        return List.copyOf(moments);
    }
}
