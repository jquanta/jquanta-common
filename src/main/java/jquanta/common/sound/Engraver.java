package jquanta.common.sound;

import java.awt.Color;
import java.awt.Font;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.TreeSet;
import jquanta.common.sound.Bars.Bar;
import jquanta.common.sound.Bars.Head;
import jquanta.common.sound.Bars.Item;
import jquanta.common.sound.Bars.Voice;

/// Gives every sign its place on the paper, just as the person who engraved sheet music in copper did. One unit is the
/// distance between two lines of the staff. Down is more, and the top line of a staff is 0.
final class Engraver {

    static final Color INK = new Color(0x222222);
    private static final Color STAFF = new Color(0x777777);

    // The sizes that Bravura suggests
    private static final double STAFF_LINE = 0.13;
    private static final double STEM = 0.12;
    private static final double BEAM = 0.5;
    private static final double NEXT_BEAM = 0.75;
    private static final double LEDGER_LINE = 0.16;
    private static final double LEDGER_EXTRA = 0.35;
    private static final double BAR_LINE = 0.16;
    private static final double THICK_BAR_LINE = 0.5;
    /// Where a stem touches the head, above or below its middle.
    private static final double STEM_START = 0.168;

    private static final double STEM_LENGTH = 3.5;
    private static final double SHORTEST_STEM = 2.9;
    /// The distance from the lowest line of a staff to the highest one.
    static final double STAFF_HEIGHT = 4;
    private static final double BETWEEN_STAVES = 5;
    private static final double BETWEEN_LINES = 5;
    private static final double BEFORE_CLEF = 0.7;
    /// From the start of the staff to the first sharp or flat.
    private static final double BEFORE_KEY = 3.7;
    private static final double AFTER_KEY = 0.3;
    private static final double AFTER_BAR_LINE = 1.1;
    private static final double BEFORE_BAR_LINE = 0.4;
    /// The last bar line has a thick one next to it.
    private static final double END_ROOM = 0.9;
    private static final double ACCIDENTAL_COLUMN = 1.1;
    /// From the head to the dot behind it. With a flag, there is more room, or the dot touches it.
    private static final double BEFORE_DOT = 0.35;
    private static final double BEFORE_DOT_WITH_FLAG = 0.95;
    /// The room for the end of a tie that starts on the line before.
    private static final double TIE_ROOM = 1;
    private static final double HEAD = MusicFont.width(MusicFont.BLACK_HEAD);
    private static final double TITLE_SIZE = 3;
    private static final double TEXT_SIZE = 1.9;
    private static final double BETWEEN_WORDS = 0.8;
    private static final double SMALL_SIZE = 1.3;
    /// The note before the tempo is smaller than the notes on the staff.
    private static final double TEMPO_NOTE_SIZE = 0.6;
    private static final double TEMPO_ROOM = 2.2;
    /// Between a hold sign and what is below it.
    private static final double BEFORE_HOLD = 0.5;
    /// From the lowest line of the staff to the base line of the letters for soft and loud, if there are no low notes.
    private static final double LOUDNESS_BELOW = 3;
    private static final double BETWEEN_SIGNS = 0.8;
    private static final double SHORTEST_LONG_SIGN = 2;
    private static final double LONG_SIGN_HEIGHT = 1.7;
    /// The middle of a long sign is as high as the middle of the letters.
    private static final double LONG_SIGN_MIDDLE = -0.55;
    private static final double LONG_SIGN_LINE = 0.16;
    /// A last line with a few bars doesn't get stretched over the whole width.
    private static final double MOST_STRETCH = 1.6;

    /// Something black on the paper.
    ///
    /// @param start the moment at which it starts to sound. Signs that never sound have start and end 0
    record Mark(Shape shape, Color color, int start, int end) {

        Mark moved(double x, double y) {
            return new Mark(AffineTransform.getTranslateInstance(x, y).createTransformedShape(shape), color, start, end);
        }
    }

    /// One line of music, with all its staves.
    ///
    /// @param where the place of every moment, from left to right
    record Line(double top, double bottom, NavigableMap<Integer, Double> where, List<Mark> marks) {

        boolean has(double tick) {
            return tick >= where.firstKey() && tick < where.lastKey();
        }

        /// The place of this moment. Between two notes, it is between their places.
        double x(double tick) {
            return place(where, tick);
        }

        private static double place(NavigableMap<Integer, Double> where, double tick) {
            Map.Entry<Integer, Double> before = where.floorEntry((int) Math.floor(tick));
            Map.Entry<Integer, Double> after = where.higherEntry((int) Math.floor(tick));
            if (before == null) {
                return where.firstEntry().getValue();
            }
            if (after == null) {
                return before.getValue();
            }
            double part = (tick - before.getKey()) / (after.getKey() - before.getKey());
            return before.getValue() + part * (after.getValue() - before.getValue());
        }
    }

    record Page(double width, double height, List<Line> lines, List<Mark> marks) {
    }

    /// Words above the music, such as the name of a chord.
    record Words(int start, String text) {
    }

    /// A letter sign below a staff, such as *pp*. With a start before its end, a long sign leads to it.
    ///
    /// @param start  where the music starts to get louder or softer. Without a long sign, this is the end
    /// @param end    where the letters are
    /// @param louder does it get louder? Then the long sign opens. Otherwise, it closes
    record LoudnessSign(int start, int end, Loudness to, boolean louder) {

        boolean isLong() {
            return start < end;
        }

        /// How far the long sign is open at this moment, from 0 to 1.
        double open(double tick) {
            double part = (tick - start) / (end - start);
            return louder ? part : 1 - part;
        }
    }

    private final List<Clef> clefs;
    private final List<String> names;
    private final Meter meter;
    private final KeySignature key;
    private final List<Words> words;
    /// How much room the words at a moment need.
    private final Map<Integer, Double> wordRoom = new HashMap<>();
    /// The signs below every staff.
    private final List<List<LoudnessSign>> loudness;
    /// How much room the letters at a moment need, and the long sign after them.
    private final Map<Integer, Double> loudnessRoom = new HashMap<>();
    /// The music is over at the end. Otherwise, this is only a part of it.
    private final boolean ends;
    private final double width;
    /// Where the music is over.
    private int lastTick;
    /// The marks of every staff in the line that we work on now.
    private List<List<Mark>> staves;

    private Engraver(List<Clef> clefs, List<String> names, Meter meter, KeySignature key, List<Words> words,
            List<List<LoudnessSign>> loudness, boolean ends, double width) {
        this.clefs = clefs;
        this.names = names;
        this.meter = meter;
        this.key = key;
        this.words = words;
        this.loudness = loudness;
        this.ends = ends;
        this.width = width;
        for (Words word : words) {
            wordRoom.merge(word.start, text(word.text, TEXT_SIZE, Font.BOLD).getBounds2D().getMaxX() + BETWEEN_WORDS, Double::sum);
        }
        for (List<LoudnessSign> signs : loudness) {
            Map<Integer, Double> room = new HashMap<>();
            for (LoudnessSign sign : signs) {
                room.merge(sign.end, MusicFont.width(sign.to.glyph()) + BETWEEN_SIGNS, Math::max);
            }
            signs.stream().filter(LoudnessSign::isLong).forEach(sign -> room.merge(sign.start, SHORTEST_LONG_SIGN, Double::sum));
            room.forEach((moment, needed) -> loudnessRoom.merge(moment, needed, Math::max));
        }
    }

    /// @param tempo how many quarter notes there are in a minute, such as "120"
    /// @param ends  is the music over at the end? Then the last bar line is a thick one
    static Page page(String title, String tempo, List<Bar> bars, List<Clef> clefs, List<String> names, Meter meter,
            KeySignature key, List<Words> words, List<List<LoudnessSign>> loudness, boolean ends, double width) {
        Engraver engraver = new Engraver(clefs, names, meter, key, words, loudness, ends, width);
        return engraver.page(title, tempo, bars);
    }

    private Page page(String title, String tempo, List<Bar> bars) {
        List<Mark> marks = new ArrayList<>();
        double y = 1;
        if (!title.isBlank()) {
            Shape shape = text(title, TITLE_SIZE, Font.BOLD);
            double middle = (width - shape.getBounds2D().getWidth()) / 2;
            marks.add(new Mark(shape, INK, 0, 0).moved(Math.max(1, middle), y + TITLE_SIZE));
            y += TITLE_SIZE + 1;
        }
        y += TEMPO_ROOM;
        drawTempo(marks, tempo, left(0), y - 0.3);
        List<List<Bar>> rows = breakIntoLines(bars);
        lastTick = bars.getLast().end();
        for (int row = 0; row < rows.size(); row++) {
            for (Bar bar : rows.get(row)) {
                for (Item item : bar.items()) {
                    item.line = row;
                }
            }
        }
        List<Line> lines = new ArrayList<>();
        for (int row = 0; row < rows.size(); row++) {
            Line line = engrave(rows.get(row), row, row == rows.size() - 1, y);
            lines.add(line);
            y = line.bottom + BETWEEN_LINES;
        }
        return new Page(width, y - BETWEEN_LINES + 2, lines, marks);
    }

    /// A quarter note, and how many of them there are in a minute.
    private static void drawTempo(List<Mark> marks, String tempo, double x, double y) {
        Shape note = AffineTransform.getScaleInstance(TEMPO_NOTE_SIZE, TEMPO_NOTE_SIZE)
                .createTransformedShape(MusicFont.shape(MusicFont.TEMPO_NOTE));
        marks.add(sign(note).moved(x, y));
        marks.add(sign(text("= " + tempo, SMALL_SIZE, Font.PLAIN)).moved(x + note.getBounds2D().getMaxX() + 0.5, y));
    }

    // From left to right

    private double left(int row) {
        double names = 0;
        if (row == 0) {
            for (String name : this.names) {
                names = Math.max(names, name.isBlank() ? 0 : text(name, TEXT_SIZE, Font.PLAIN).getBounds2D().getMaxX() + 1);
            }
        }
        return names + (isPiano() ? 3 : 2);
    }

    private boolean isPiano() {
        return clefs.equals(List.of(Clef.TREBLE, Clef.BASS)) && names.stream().allMatch(String::isBlank);
    }

    /// The width of the clef, the key and on the first line the counts of a bar.
    private double head(int row) {
        return 3.7 + key.count() + (row == 0 ? 2.6 : 0);
    }

    private double space(int row) {
        return width - left(row) - head(row) - 2;
    }

    private List<List<Bar>> breakIntoLines(List<Bar> bars) {
        List<List<Bar>> rows = new ArrayList<>();
        double used = Double.MAX_VALUE;
        for (Bar bar : bars) {
            double needed = place(bar, 0, 1, null);
            if (rows.isEmpty() || used + needed > space(rows.size() - 1) - TIE_ROOM) {
                rows.add(new ArrayList<>());
                used = 0;
            }
            rows.getLast().add(bar);
            used += needed;
        }
        return rows;
    }

    /// Places everything in a bar from left to right.
    ///
    /// @param stretch how much air there is between the notes
    /// @param where   gets the place of every moment, or null if you only want to know the width
    /// @return the place of the bar line at the end
    private double place(Bar bar, double from, double stretch, Map<Integer, Double> where) {
        TreeSet<Integer> all = new TreeSet<>(Bars.moments(bar));
        // Words get their own place too, for example when the chord changes during a long note
        wordRoom.keySet().stream().filter(start -> start >= bar.start() && start < bar.end()).forEach(all::add);
        loudnessRoom.keySet().stream().filter(start -> start >= bar.start() && start < bar.end()).forEach(all::add);
        List<Integer> moments = List.copyOf(all);
        double x = from + AFTER_BAR_LINE;
        // Where the last words end
        double free = 0;
        // Where the last letters below a staff end
        double freeBelow = 0;
        for (int i = 0; i < moments.size(); i++) {
            int now = moments.get(i);
            int next = i + 1 < moments.size() ? moments.get(i + 1) : bar.end();
            if (i == 0) {
                x += leftOf(bar, now);
            }
            if (wordRoom.containsKey(now)) {
                x = Math.max(x, free);
                free = x + wordRoom.get(now);
            }
            if (loudnessRoom.containsKey(now)) {
                x = Math.max(x, freeBelow);
                freeBelow = x + loudnessRoom.get(now);
            }
            if (where != null) {
                where.put(now, x);
            }
            double needed = rightOf(bar, now) + 0.45 + (i + 1 < moments.size() ? leftOf(bar, next) : 0);
            x += Math.max(needed, air(next - now) * stretch);
        }
        return Math.max(x + BEFORE_BAR_LINE, Math.max(free, freeBelow) - AFTER_BAR_LINE);
    }

    /// A note that is twice as long gets more room, but not twice as much.
    private static double air(int ticks) {
        double halvings = Math.log(ticks / (double) NoteValue.EIGHTH) / Math.log(2);
        return Math.max(1.6, 3.2 + 1.5 * halvings);
    }

    /// How much room the accidentals need, and the notes at the wrong side of the stem.
    private static double leftOf(Bar bar, int moment) {
        double most = 0;
        for (Item item : bar.items()) {
            if (item.start == moment) {
                double left = 0;
                for (Head head : item.heads) {
                    if (head.accidental != null) {
                        left = Math.max(left, 0.25 + ACCIDENTAL_COLUMN * (head.accidentalColumn + 1));
                    }
                }
                left += otherSide(item) && !item.stemUp ? HEAD : 0;
                left += comesFromTheLineBefore(item) ? TIE_ROOM : 0;
                most = Math.max(most, left - aside(item));
            }
        }
        return most;
    }

    private static double rightOf(Bar bar, int moment) {
        double most = 0;
        for (Item item : bar.items()) {
            if (item.start == moment && !item.wholeBarRest) {
                double right = headWidth(item) + (otherSide(item) && item.stemUp ? HEAD : 0) + (item.value.dot() ? 0.8 : 0)
                        + (item.flag && item.stemUp ? 1 : 0);
                most = Math.max(most, right + aside(item));
            }
        }
        return most;
    }

    private static boolean comesFromTheLineBefore(Item item) {
        return item.tiedFrom != null && item.tiedFrom.line != item.line;
    }

    private static double beforeDot(Item item) {
        return item.flag && item.stemUp ? BEFORE_DOT_WITH_FLAG : BEFORE_DOT;
    }

    private static boolean otherSide(Item item) {
        return item.heads.stream().anyMatch(head -> head.otherSide);
    }

    private static double aside(Item item) {
        return item.aside ? HEAD + 0.1 : 0;
    }

    private static int headGlyph(Item item) {
        return switch (item.value.halvings()) {
            case 0 -> MusicFont.WHOLE_HEAD;
            case 1 -> MusicFont.HALF_HEAD;
            default -> MusicFont.BLACK_HEAD;
        };
    }

    private static double headWidth(Item item) {
        return MusicFont.width(item.isRest() ? MusicFont.WHOLE_REST + item.value.halvings() : headGlyph(item));
    }

    // One line

    private Line engrave(List<Bar> bars, int row, boolean last, double top) {
        double left = left(row);
        double start = left + head(row);
        double stretch = stretch(bars, space(row) - (last && ends ? END_ROOM : 0), last);
        NavigableMap<Integer, Double> where = new TreeMap<>();
        List<Double> barLines = new ArrayList<>();
        double x = start;
        for (Bar bar : bars) {
            x = place(bar, x, stretch, where);
            barLines.add(x);
        }
        if (last && ends) {
            x += END_ROOM;
            barLines.set(barLines.size() - 1, x);
        }
        double end = x;
        where.put(bars.getLast().end(), end);
        for (Bar bar : bars) {
            for (Item item : bar.items()) {
                item.x = where.get(item.start) + aside(item);
            }
        }

        staves = new ArrayList<>();
        for (int staff = 0; staff < clefs.size(); staff++) {
            staves.add(new ArrayList<>());
            drawStaff(staff, row, left, end);
            for (int i = 0; i < bars.size(); i++) {
                double from = i == 0 ? start : barLines.get(i - 1);
                for (Voice voice : bars.get(i).staves().get(staff)) {
                    drawVoice(staff, voice, from, barLines.get(i), end);
                }
            }
            drawHolds(staves.getLast(), bars, staff);
            drawLoudness(staff, where);
        }
        drawWords(bars, where);
        return putTogether(bars, row, last && ends, top, left, end, barLines, where);
    }

    private double stretch(List<Bar> bars, double space, boolean last) {
        // Less than 1 is only for one bar that is too long for the paper
        double low = 0.3;
        double high = last ? MOST_STRETCH : 20;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2;
            double x = 0;
            for (Bar bar : bars) {
                x = place(bar, x, middle, null);
            }
            if (x > space) {
                high = middle;
            } else {
                low = middle;
            }
        }
        return low;
    }

    /// Puts the staves below each other, with enough room between them.
    private Line putTogether(List<Bar> bars, int row, boolean thick, double top, double left, double end, List<Double> barLines,
            NavigableMap<Integer, Double> where) {
        List<Mark> marks = new ArrayList<>();
        double y = top;
        double firstLine = 0;
        double lastLine = 0;
        double below = 0;
        for (int staff = 0; staff < staves.size(); staff++) {
            Rectangle2D size = bounds(staves.get(staff));
            y += staff == 0 ? Math.max(1.5, -size.getMinY())
                    : STAFF_HEIGHT + Math.max(BETWEEN_STAVES, below - STAFF_HEIGHT - size.getMinY() + 1.2);
            for (Mark mark : staves.get(staff)) {
                marks.add(mark.moved(0, y));
            }
            if (staff == 0) {
                firstLine = y;
            }
            lastLine = y + STAFF_HEIGHT;
            below = size.getMaxY();
            if (row == 0 && !names.get(staff).isBlank()) {
                marks.add(new Mark(text(names.get(staff), TEXT_SIZE, Font.PLAIN), INK, 0, 0).moved(1, y + 2.7));
            }
        }
        double height = lastLine - firstLine;
        if (staves.size() > 1) {
            marks.add(sign(new Rectangle2D.Double(left, firstLine, BAR_LINE, height)));
        }
        if (isPiano()) {
            Shape brace = MusicFont.shape(MusicFont.BRACE);
            Rectangle2D size = brace.getBounds2D();
            AffineTransform tall = AffineTransform.getTranslateInstance(left - 0.35, lastLine);
            tall.scale(1.3, height / size.getHeight());
            tall.translate(-size.getMaxX(), -size.getMaxY());
            marks.add(sign(tall.createTransformedShape(brace)));
        }
        for (int i = 0; i < barLines.size(); i++) {
            double x = barLines.get(i);
            if (thick && i == barLines.size() - 1) {
                marks.add(sign(new Rectangle2D.Double(end - THICK_BAR_LINE, firstLine, THICK_BAR_LINE, height)));
                x = end - THICK_BAR_LINE - 0.4;
            }
            marks.add(sign(new Rectangle2D.Double(x - BAR_LINE, firstLine, BAR_LINE, height)));
        }
        if (row > 0) {
            Shape number = text(Integer.toString(bars.getFirst().number()), SMALL_SIZE, Font.PLAIN);
            marks.add(new Mark(number, STAFF, 0, 0).moved(left, firstLine - 1.6));
        }
        return new Line(top, Math.max(lastLine, y + below), where, marks);
    }

    private static Rectangle2D bounds(List<Mark> marks) {
        Rectangle2D all = new Rectangle2D.Double(0, 0, 1, STAFF_HEIGHT);
        marks.forEach(mark -> all.add(mark.shape.getBounds2D()));
        return all;
    }

    private void drawStaff(int staff, int row, double left, double end) {
        List<Mark> marks = staves.get(staff);
        double x = drawKey(marks, clefs.get(staff), key, left, end);
        if (row == 0) {
            drawNumber(marks, meter.top(), x, 1);
            drawNumber(marks, meter.bottom(), x, 3);
        }
    }

    /// Only the start of a staff, from 0 to [#keyWidth]: the five lines, the clef, and the sharps or flats.
    static List<Mark> key(Clef clef, KeySignature key) {
        List<Mark> marks = new ArrayList<>();
        drawKey(marks, clef, key, 0, keyWidth(key));
        return marks;
    }

    /// How wide that is. The room after it is a bit more than in a piece, because nothing follows.
    static double keyWidth(KeySignature key) {
        return BEFORE_KEY + key.count() + 2 * AFTER_KEY;
    }

    /// Draws the five lines, the clef, and the sharps or flats.
    ///
    /// @return where the next sign can come
    private static double drawKey(List<Mark> marks, Clef clef, KeySignature key, double left, double end) {
        for (int line = 0; line <= STAFF_HEIGHT; line++) {
            marks.add(new Mark(new Rectangle2D.Double(left, line - STAFF_LINE / 2, end - left, STAFF_LINE), STAFF, 0, 0));
        }
        marks.add(sign(MusicFont.shape(clef.glyph(), left + BEFORE_CLEF, y(clef.step()))));
        double x = left + BEFORE_KEY;
        int accidental = MusicFont.accidental(key.hasSharps() ? 1 : -1);
        for (int i = 0; i < key.count(); i++) {
            marks.add(sign(MusicFont.shape(accidental, x + i, y(key.step(i) + clef.keyShift()))));
        }
        return x + key.count() + AFTER_KEY;
    }

    /// The counts of a bar, with the middle of the number here.
    private static void drawNumber(List<Mark> marks, int number, double left, double y) {
        String digits = Integer.toString(number);
        double x = left + (2 - digits.length()) * 0.85;
        for (char digit : digits.toCharArray()) {
            marks.add(sign(MusicFont.shape(MusicFont.DIGIT_0 + digit - '0', x, y)));
            x += 1.7;
        }
    }

    private static double y(double step) {
        return STAFF_HEIGHT - step / 2;
    }

    private static Mark sign(Shape shape) {
        return new Mark(shape, INK, 0, 0);
    }

    private static Mark note(Shape shape, Item item) {
        return new Mark(shape, color(item), item.start, item.end());
    }

    private static Color color(Item item) {
        return item.color == null ? INK : item.color;
    }

    // The notes

    private void drawVoice(int staff, Voice voice, double from, double to, double end) {
        List<Mark> marks = staves.get(staff);
        Map<Item, Double> tips = new HashMap<>();
        for (List<Item> beam : voice.beams) {
            drawBeam(marks, beam, tips);
        }
        for (Item item : voice.items) {
            if (item.wholeBarRest) {
                double x = (from + to - MusicFont.width(MusicFont.WHOLE_REST)) / 2;
                marks.add(sign(MusicFont.shape(MusicFont.WHOLE_REST, x, 1)));
                // A hold sign comes above it
                item.x = x;
            } else if (item.isRest()) {
                drawRest(marks, item);
            } else {
                drawHeads(marks, item);
                if (item.value.halvings() > 0) {
                    drawStem(marks, item, tips);
                }
                if (item.tiedTo != null) {
                    drawTie(marks, item, end);
                }
                if (comesFromTheLineBefore(item)) {
                    drawTieFromTheLineBefore(marks, item);
                }
            }
        }
        for (List<Item> triplet : voice.triplets) {
            drawTriplet(marks, voice, triplet, tips);
        }
    }

    /// Above the notes, or below them for the low voice of two. This comes after everything else on the staff, so that it
    /// touches nothing.
    private static void drawHolds(List<Mark> marks, List<Bar> bars, int staff) {
        List<Item> held = bars.stream().flatMap(bar -> bar.staves().get(staff).stream()).flatMap(voice -> voice.items.stream())
                .filter(item -> item.held).toList();
        for (Item item : held) {
            boolean above = !item.shared || item.stemUp;
            Rectangle2D sign = MusicFont.shape(above ? MusicFont.HOLD_ABOVE : MusicFont.HOLD_BELOW).getBounds2D();
            double x = item.x + headWidth(item) / 2 - sign.getCenterX();
            double edge = above ? 0 : STAFF_HEIGHT;
            for (Mark mark : marks) {
                Rectangle2D place = mark.shape.getBounds2D();
                if (place.getMaxX() > x + sign.getMinX() && place.getMinX() < x + sign.getMaxX()) {
                    edge = above ? Math.min(edge, place.getMinY()) : Math.max(edge, place.getMaxY());
                }
            }
            double y = above ? edge - BEFORE_HOLD - sign.getMaxY() : edge + BEFORE_HOLD - sign.getMinY();
            Shape shape = MusicFont.shape(above ? MusicFont.HOLD_ABOVE : MusicFont.HOLD_BELOW, x, y);
            marks.add(item.isRest() ? sign(shape) : note(shape, item));
        }
    }

    /// The letters and the long signs of a staff are all at the same height, below everything else.
    private void drawLoudness(int staff, NavigableMap<Integer, Double> where) {
        List<Mark> marks = staves.get(staff);
        List<LoudnessSign> signs = new ArrayList<>(loudness.get(staff));
        if (isPiano() && staff == 1) {
            // Between the two staves, one sign is for both hands
            signs.removeAll(loudness.getFirst());
        }
        int from = where.firstKey();
        int to = where.lastKey();
        List<Shape> found = new ArrayList<>();
        // The room that the letters take, by their moment
        Map<Integer, Rectangle2D> letters = new HashMap<>();
        for (int i = 0; i < signs.size(); i++) {
            LoudnessSign sign = signs.get(i);
            // At the end of the paper, the music is over. At the end of another line, the letters are on the next one
            boolean here = sign.end >= from && (sign.end < to || sign.end == to && to == lastTick);
            boolean again = i + 1 < signs.size() && !signs.get(i + 1).isLong() && signs.get(i + 1).end == sign.end;
            if (here && !again) {
                Rectangle2D size = MusicFont.shape(sign.to.glyph()).getBounds2D();
                double x = sign.end == to ? where.get(to) - size.getMaxX() - 0.3 - (ends ? END_ROOM : 0)
                        : where.get(sign.end) + HEAD / 2 - size.getCenterX();
                Shape shape = MusicFont.shape(sign.to.glyph(), x, 0);
                found.add(shape);
                letters.put(sign.end, shape.getBounds2D());
            }
        }
        for (LoudnessSign sign : signs) {
            if (sign.isLong() && sign.start < to && sign.end > from) {
                found.add(longSign(sign, where, letters));
            }
        }
        double y = STAFF_HEIGHT + LOUDNESS_BELOW;
        for (Shape shape : found) {
            Rectangle2D size = shape.getBounds2D();
            for (Mark mark : marks) {
                Rectangle2D place = mark.shape.getBounds2D();
                if (place.getMaxX() > size.getMinX() - 0.2 && place.getMinX() < size.getMaxX() + 0.2) {
                    y = Math.max(y, place.getMaxY() + 0.6 - size.getMinY());
                }
            }
        }
        for (Shape shape : found) {
            marks.add(sign(shape).moved(0, y));
        }
    }

    /// Two lines that open or close, around the middle of the letters. On the next line of music, they go on as wide as they
    /// were.
    private static Shape longSign(LoudnessSign sign, NavigableMap<Integer, Double> where, Map<Integer, Rectangle2D> letters) {
        int from = Math.max(sign.start, where.firstKey());
        int to = Math.min(sign.end, where.lastKey());
        double left = letters.containsKey(from) ? letters.get(from).getMaxX() + 0.4 : Line.place(where, from);
        double right = letters.containsKey(to) ? letters.get(to).getMinX() - 0.4 : Line.place(where, to) - 0.4;
        double open = sign.open(from) * LONG_SIGN_HEIGHT / 2;
        double openAtEnd = sign.open(to) * LONG_SIGN_HEIGHT / 2;
        Path2D lines = new Path2D.Double();
        for (int side : new int[] {-1, 1}) {
            double y1 = LONG_SIGN_MIDDLE + side * open;
            double y2 = LONG_SIGN_MIDDLE + side * openAtEnd;
            double half = LONG_SIGN_LINE / 2;
            lines.append(polygon(left, y1 - half, right, y2 - half, right, y2 + half, left, y1 + half), false);
        }
        return lines;
    }

    private static void drawRest(List<Mark> marks, Item item) {
        // A whole rest hangs on a line, and the others are around the middle
        int step = item.restStep + (item.value.halvings() == 0 ? 2 : 0);
        marks.add(sign(MusicFont.shape(MusicFont.WHOLE_REST + item.value.halvings(), item.x, y(step))));
        if (item.value.dot()) {
            marks.add(sign(MusicFont.shape(MusicFont.DOT, item.x + headWidth(item) + BEFORE_DOT, y(step + 1))));
        }
    }

    private static double headX(Item item, Head head) {
        return item.x + (head.otherSide ? item.stemUp ? HEAD - STEM : STEM - HEAD : 0);
    }

    private static void drawHeads(List<Mark> marks, Item item) {
        double width = headWidth(item);
        double leftmost = item.heads.stream().mapToDouble(head -> headX(item, head)).min().orElseThrow();
        double rightmost = item.heads.stream().mapToDouble(head -> headX(item, head)).max().orElseThrow() + width;
        for (int step = -2; step >= item.lowest(); step -= 2) {
            drawLedgerLine(marks, item, step, width);
        }
        for (int step = 10; step <= item.highest(); step += 2) {
            drawLedgerLine(marks, item, step, width);
        }
        for (Head head : item.heads) {
            double x = headX(item, head);
            marks.add(note(MusicFont.shape(headGlyph(item), x, y(head.step)), item));
            if (head.accidental != null) {
                double accidentalX = leftmost - 0.25 - ACCIDENTAL_COLUMN * (head.accidentalColumn + 1);
                marks.add(note(MusicFont.shape(MusicFont.accidental(head.accidental), accidentalX, y(head.step)), item));
            }
            if (item.value.dot()) {
                // Never on a line
                int step = Math.floorMod(head.step, 2) == 0 ? head.step + (item.shared && !item.stemUp ? -1 : 1) : head.step;
                marks.add(note(MusicFont.shape(MusicFont.DOT, rightmost + beforeDot(item), y(step)), item));
            }
        }
    }

    private static void drawLedgerLine(List<Mark> marks, Item item, int step, double width) {
        double from = Double.MAX_VALUE;
        double to = -Double.MAX_VALUE;
        for (Head head : item.heads) {
            // Only the notes that are at least as far away as this line
            if (step < 0 ? head.step <= step : head.step >= step) {
                from = Math.min(from, headX(item, head));
                to = Math.max(to, headX(item, head) + width);
            }
        }
        marks.add(new Mark(new Rectangle2D.Double(from - LEDGER_EXTRA, y(step) - LEDGER_LINE / 2, to - from + 2 * LEDGER_EXTRA,
                LEDGER_LINE), STAFF, 0, 0));
    }

    /// The left side of the stem.
    private static double stemX(Item item) {
        return item.stemUp ? item.x + HEAD - STEM : item.x;
    }

    /// The end of a stem without a beam. It always reaches the middle of the staff.
    private static double freeTip(Item item) {
        double longer = Math.max(0, item.value.flags() - 2) * NEXT_BEAM;
        return item.stemUp ? Math.min(y(item.highest()) - STEM_LENGTH - longer, STAFF_HEIGHT / 2)
                : Math.max(y(item.lowest()) + STEM_LENGTH + longer, STAFF_HEIGHT / 2);
    }

    private static void drawStem(List<Mark> marks, Item item, Map<Item, Double> tips) {
        boolean free = !tips.containsKey(item);
        double tip = tips.computeIfAbsent(item, Engraver::freeTip);
        double from = item.stemUp ? y(item.lowest()) - STEM_START : y(item.highest()) + STEM_START;
        marks.add(note(new Rectangle2D.Double(stemX(item), Math.min(from, tip), STEM, Math.abs(from - tip)), item));
        if (free && item.value.flags() > 0) {
            int glyph = (item.stemUp ? MusicFont.FLAG_UP : MusicFont.FLAG_DOWN) + 2 * (item.value.flags() - 1);
            marks.add(note(MusicFont.shape(glyph, stemX(item), tip), item));
        }
    }

    /// A beam is almost flat: it goes up or down with the notes, but at most one unit.
    private static void drawBeam(List<Mark> marks, List<Item> beam, Map<Item, Double> tips) {
        boolean up = beam.getFirst().stemUp;
        int most = beam.stream().mapToInt(item -> item.value.flags()).max().orElseThrow();
        double shortest = SHORTEST_STEM + (most - 1) * NEXT_BEAM * 0.8;
        double[] ends = beam.stream().mapToDouble(item -> up ? y(item.highest()) - shortest : y(item.lowest()) + shortest).toArray();
        double first = ends[0];
        double last = ends[ends.length - 1];
        double slope = Math.clamp((last - first) / 2, -1, 1);
        for (int i = 1; i < ends.length - 1; i++) {
            // A note in the middle that sticks out: then the beam is flat
            if (up ? ends[i] < Math.min(first, last) : ends[i] > Math.max(first, last)) {
                slope = 0;
            }
        }
        double fromX = stemX(beam.getFirst());
        double toX = stemX(beam.getLast()) + STEM;
        double perUnit = slope / (toX - fromX);
        double at = STAFF_HEIGHT / 2;
        for (int i = 0; i < ends.length; i++) {
            double needed = ends[i] - perUnit * (stemX(beam.get(i)) - fromX);
            at = up ? Math.min(at, needed) : Math.max(at, needed);
        }
        double start = at;
        for (Item item : beam) {
            tips.put(item, start + perUnit * (stemX(item) - fromX));
        }
        Color color = color(beam.getFirst());
        Color all = beam.stream().allMatch(item -> color(item).equals(color)) ? color : INK;
        for (int level = 0; level < most; level++) {
            // The first beam is at the end of the stems, and the next ones are closer to the notes
            double y = start + (up ? level * NEXT_BEAM : -level * NEXT_BEAM - BEAM);
            for (int i = 0; i < beam.size(); i++) {
                if (beam.get(i).value.flags() <= level) {
                    continue;
                }
                int j = i;
                while (j + 1 < beam.size() && beam.get(j + 1).value.flags() > level) {
                    j++;
                }
                double x1 = stemX(beam.get(i));
                double x2 = stemX(beam.get(j)) + STEM;
                if (i == j) {
                    // Alone at this level: a short piece, toward its neighbor
                    x1 = i > 0 ? x2 - 1.1 : x1;
                    x2 = i > 0 ? x2 : x1 + 1.1;
                }
                double y1 = y + perUnit * (x1 - fromX);
                double y2 = y + perUnit * (x2 - fromX);
                marks.add(new Mark(polygon(x1, y1, x2, y2, x2, y2 + BEAM, x1, y1 + BEAM), all, 0, 0));
                i = j;
            }
        }
    }

    private static void drawTriplet(List<Mark> marks, Voice voice, List<Item> triplet, Map<Item, Double> tips) {
        Item first = triplet.getFirst();
        Item last = triplet.getLast();
        boolean up = triplet.stream().filter(item -> !item.isRest()).findFirst().map(item -> item.stemUp).orElse(true);
        double edge = up ? 0 : STAFF_HEIGHT;
        for (Item item : triplet) {
            double tip = tips.getOrDefault(item, up ? 0 : STAFF_HEIGHT);
            edge = up ? Math.min(edge, tip) : Math.max(edge, tip);
        }
        double middle = (first.x + last.x + HEAD) / 2;
        double y = up ? edge - 0.7 : edge + 1.9;
        Shape three = MusicFont.shape(MusicFont.TRIPLET_3);
        double half = three.getBounds2D().getCenterX();
        marks.add(sign(MusicFont.shape(MusicFont.TRIPLET_3, middle - half, y)));
        boolean oneBeam = voice.beams.stream().anyMatch(beam -> beam.containsAll(triplet));
        if (!oneBeam) {
            double lineY = y - 0.6;
            double hook = up ? 0.7 : -0.7;
            double from = first.x - 0.2;
            double to = last.x + HEAD + 0.2;
            for (double[] part : new double[][] {{from, middle - 1}, {middle + 1, to}}) {
                marks.add(sign(new Rectangle2D.Double(part[0], lineY - 0.06, part[1] - part[0], 0.12)));
            }
            marks.add(sign(new Rectangle2D.Double(from, Math.min(lineY, lineY + hook), 0.12, 0.7)));
            marks.add(sign(new Rectangle2D.Double(to - 0.12, Math.min(lineY, lineY + hook), 0.12, 0.7)));
        }
    }

    private static Shape polygon(double... points) {
        Path2D path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) {
            path.lineTo(points[i], points[i + 1]);
        }
        path.closePath();
        return path;
    }

    // Ties: a bow between two parts of the same note

    private static void drawTie(List<Mark> marks, Item item, double end) {
        for (int i = 0; i < item.heads.size(); i++) {
            Head head = item.heads.get(i);
            double from = headX(item, head) + headWidth(item) + (item.value.dot() ? beforeDot(item) + 0.55 : 0.15);
            boolean sameLine = item.tiedTo.line == item.line;
            double to = sameLine ? headX(item.tiedTo, item.tiedTo.heads.get(i)) - 0.15 : end - 0.2;
            marks.add(note(bow(from, to, y(head.step), isAbove(item, i)), item));
        }
    }

    private static void drawTieFromTheLineBefore(List<Mark> marks, Item item) {
        for (int i = 0; i < item.heads.size(); i++) {
            double to = headX(item, item.heads.get(i)) - 0.15;
            marks.add(note(bow(to - 1.7, to, y(item.heads.get(i).step), isAbove(item, i)), item));
        }
    }

    /// Away from the stem. In a chord, the upper half goes up and the lower half goes down.
    private static boolean isAbove(Item item, int i) {
        if (item.shared) {
            return item.stemUp;
        }
        return item.heads.size() == 1 ? !item.stemUp : i >= item.heads.size() / 2.0;
    }

    private static Shape bow(double from, double to, double y, boolean above) {
        int up = above ? -1 : 1;
        double length = to - from;
        double height = Math.min(1.1, 0.35 + length * 0.09);
        double at = y + up * 0.65;
        Path2D path = new Path2D.Double();
        path.moveTo(from, at);
        path.curveTo(from + length * 0.25, at + up * height, to - length * 0.25, at + up * height, to, at);
        path.curveTo(to - length * 0.25, at + up * (height + 0.25), from + length * 0.25, at + up * (height + 0.25), from, at);
        path.closePath();
        return path;
    }

    // Words

    private void drawWords(List<Bar> bars, NavigableMap<Integer, Double> where) {
        List<Mark> marks = staves.getFirst();
        double y = Math.min(-1.2, bounds(marks).getMinY() - 0.6);
        double free = 0;
        List<Shape> found = new ArrayList<>();
        List<Double> places = new ArrayList<>();
        for (Words word : words) {
            if (word.start < bars.getFirst().start() || word.start >= bars.getLast().end()) {
                continue;
            }
            Map.Entry<Integer, Double> near = where.floorEntry(word.start);
            Shape shape = text(word.text, TEXT_SIZE, Font.BOLD);
            // Two words never touch: the second one moves to the right
            double x = Math.max(near.getValue(), free);
            found.add(shape);
            places.add(x);
            free = x + shape.getBounds2D().getMaxX() + BETWEEN_WORDS;
        }
        // And they stay on the paper: then the last one moves to the left
        double most = width - 1;
        for (int i = found.size() - 1; i >= 0; i--) {
            double x = Math.min(places.get(i), most - found.get(i).getBounds2D().getMaxX());
            marks.add(sign(found.get(i)).moved(x, y));
            most = x - BETWEEN_WORDS;
        }
    }

    /// The outline of some words, with the start of the base line at 0, 0.
    private static Shape text(String text, double size, int style) {
        Font font = new Font(Font.SANS_SERIF, style, 100);
        Shape large = font.createGlyphVector(new FontRenderContext(null, true, true), text).getOutline();
        return AffineTransform.getScaleInstance(size / 100, size / 100).createTransformedShape(large);
    }

    /// A light box around the notes of now.
    static Shape now(Line line, double tick) {
        double x = line.x(tick);
        return new RoundRectangle2D.Double(x - 0.5, line.top, 2.2, line.bottom - line.top, 1, 1);
    }
}
