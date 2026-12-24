package jquanta.common.charts;

import java.awt.*;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;
import javax.swing.*;

/// A bar chart that fills up, value by value, in three steps: create it, add values or an experiment, show it.
///
/// ```
/// HistogramAnimation dice = new HistogramAnimation("Two dice");
/// dice.setWholeNumbers(2, 12);
/// dice.setExperiment(() -> throwDie() + throwDie());
/// dice.show();
/// ```
///
/// Every value falls into a bar, and the bars show which part of all values fell into them. At first, the bars jump
/// around. With more values, they settle down: that is the law of large numbers. With [#setExpected], you see the chances
/// that you calculated, so you can compare.
///
/// An experiment makes a new value every time that it is called, such as the sum of two dice. The histogram starts slowly,
/// so you can follow the first values, and then it goes faster and faster, up to 2000 values per second.
public final class HistogramAnimation {

    /// The histogram starts with this many values per second.
    private static final double FIRST_SPEED = 5;
    /// After so many seconds, it goes twice as fast.
    private static final double SECONDS_TO_DOUBLE = 1.5;
    /// It never goes faster than this.
    private static final double LAST_SPEED = 2000;
    private static final int MOST_VALUES_PER_PICTURE = 20_000;
    private static final Color EXPECTED = new Color(0x222222);

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private double from = Double.NaN;
    private double to;
    private int bins;
    private boolean whole;
    private String name = "";
    private final List<Double> values = new ArrayList<>();
    private DoubleSupplier experiment;
    private long most = Long.MAX_VALUE;
    private double perSecond;
    private double[] expected;
    private boolean counts;
    private final List<Slider> sliders = new ArrayList<>();

    /// A new, empty histogram. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    public HistogramAnimation(String title) {
        this.title = title;
    }

    /// Divides the values from `from` to `to` over so many bars of the same width. A value on the border between two
    /// bars falls into the right one.
    public void setBins(double from, double to, int count) {
        notShownYet();
        if (!(from < to) || !Double.isFinite(from) || !Double.isFinite(to)) {
            throw new IllegalArgumentException("The bars need a start before the end, not " + from + " and " + to + ".");
        }
        if (count < 1 || count > 500) {
            throw new IllegalArgumentException("A histogram needs 1 to 500 bars, not " + count + ".");
        }
        this.from = from;
        this.to = to;
        this.bins = count;
        this.whole = false;
    }

    /// One bar for every whole number from lowest to highest, such as 2 to 12 for two dice.
    public void setWholeNumbers(int lowest, int highest) {
        notShownYet();
        if (highest < lowest || highest - lowest >= 500) {
            throw new IllegalArgumentException("The whole numbers need a lowest that is not more than the highest, and at "
                    + "most 500 of them, not " + lowest + " to " + highest + ".");
        }
        this.from = lowest - 0.5;
        this.to = highest + 0.5;
        this.bins = highest - lowest + 1;
        this.whole = true;
    }

    /// The name below the bars: what the values are, such as "Sum of two dice" or "Time until decay (s)".
    public void setName(String name) {
        notShownYet();
        this.name = name;
    }

    /// Adds a value. The values come one by one, in this order, when the histogram plays.
    public void add(double value) {
        notShownYet();
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("The histogram can't count " + value
                    + ". Is there a division by 0 in your program?");
        }
        values.add(value);
    }

    /// An experiment that makes a new value every time it is called, such as the sum of two dice. It comes after the
    /// values of [#add], and goes on until you close the window, or until [#setMostValues].
    public void setExperiment(DoubleSupplier experiment) {
        notShownYet();
        this.experiment = experiment;
    }

    /// Stops after this many values.
    public void setMostValues(long most) {
        notShownYet();
        if (most < 1) {
            throw new IllegalArgumentException("The histogram needs at least 1 value, not " + most + ".");
        }
        this.most = most;
    }

    /// Always so many values per second. Without it, the histogram starts slowly and then goes faster and faster.
    public void setValuesPerSecond(double perSecond) {
        notShownYet();
        if (!(perSecond > 0) || perSecond > 100_000) {
            throw new IllegalArgumentException("The values per second must be more than 0 and at most 100000, not "
                    + perSecond + ".");
        }
        this.perSecond = perSecond;
    }

    /// The chance of every bar that you calculated, from left to right, such as 1/36 for a sum of 2 with two dice. They
    /// are black marks on the bars.
    public void setExpected(double... chances) {
        notShownYet();
        for (double chance : chances) {
            if (!(chance >= 0 && chance <= 1)) {
                throw new IllegalArgumentException("A chance must be from 0 to 1, not " + chance + ".");
            }
        }
        this.expected = chances.clone();
    }

    /// Shows how many values fell into every bar, and not which part of all values.
    public void showCounts() {
        notShownYet();
        this.counts = true;
    }

    /// Adds a slider below the histogram. Read its value in your experiment. After a change, the histogram starts again
    /// with the new value. You can add 2 sliders.
    ///
    /// @param name  what it changes, such as "Chance of heads"
    /// @param from  the value at the left side
    /// @param to    the value at the right side
    /// @param start the value at the start
    /// @param unit  the unit after the value, or an empty text
    public Slider addSlider(String name, double from, double to, double start, String unit) {
        notShownYet();
        if (sliders.size() == 2) {
            throw new IllegalStateException("An animation has room for 2 sliders, and this one has 2 already.");
        }
        Slider slider = new Slider(name, from, to, start, unit);
        sliders.add(slider);
        return slider;
    }

    private void notShownYet() {
        if (shown) {
            throw new IllegalStateException("This animation is shown already, so it can't change anymore. "
                    + "Add everything before show().");
        }
    }

    /// Opens a window, and plays the animation. When all windows are closed and your main method is done, the program stops.
    ///
    /// Add everything before this. After it, the animation doesn't change anymore, so a change is an
    /// [IllegalStateException].
    public void show() {
        Model model = model();
        shown = true;
        SwingUtilities.invokeLater(() -> {
            Stage stage = new Stage(model, 1);
            Windows.open(title, stage.inside(sliders), 1024, 768);
            stage.play();
        });
    }

    /// Checks that there is something to show, chooses the bars if you didn't, and makes the histogram that plays.
    Model model() {
        if (values.isEmpty() && experiment == null) {
            throw new IllegalStateException("There is nothing to show yet. First add values or an experiment.");
        }
        if (expected != null && Double.isNaN(from)) {
            throw new IllegalStateException("The expected chances belong to bars. Choose them with setBins or "
                    + "setWholeNumbers.");
        }
        if (Double.isNaN(from)) {
            if (experiment != null) {
                throw new IllegalStateException("The histogram can't know the values of an experiment before it starts. "
                        + "Choose the bars with setBins or setWholeNumbers.");
            }
            chooseBins();
        }
        if (expected != null && expected.length != bins) {
            throw new IllegalStateException("There are " + bins + " bars, so give " + bins + " expected chances, not "
                    + expected.length + ".");
        }
        return new Model();
    }

    /// Whole numbers if all values are whole, and else 20 bars from the lowest to the highest value.
    private void chooseBins() {
        double low = values.stream().mapToDouble(Double::doubleValue).min().orElseThrow();
        double high = values.stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        if (values.stream().allMatch(value -> value == Math.rint(value)) && high - low < 500) {
            from = low - 0.5;
            to = high + 0.5;
            bins = (int) (high - low) + 1;
            whole = true;
        } else {
            from = low;
            to = high > low ? high + (high - low) * 1e-9 : low + 1;
            bins = 20;
        }
    }

    /// How many values it shows after so many seconds.
    long valuesAfter(double seconds) {
        if (perSecond > 0) {
            return (long) Math.floor(perSecond * seconds + 1e-9);
        }
        double fastest = SECONDS_TO_DOUBLE * Math.log(LAST_SPEED / FIRST_SPEED) / Math.log(2);
        double rate = FIRST_SPEED * SECONDS_TO_DOUBLE / Math.log(2);
        if (seconds <= fastest) {
            return (long) Math.floor(rate * (Math.pow(2, seconds / SECONDS_TO_DOUBLE) - 1) + 1e-9);
        }
        return (long) Math.floor(rate * (LAST_SPEED / FIRST_SPEED - 1) + LAST_SPEED * (seconds - fastest) + 1e-9);
    }

    /// When it shows so many values: the opposite of [#valuesAfter].
    double secondsFor(long count) {
        if (perSecond > 0) {
            return count / perSecond;
        }
        double fastest = SECONDS_TO_DOUBLE * Math.log(LAST_SPEED / FIRST_SPEED) / Math.log(2);
        double rate = FIRST_SPEED * SECONDS_TO_DOUBLE / Math.log(2);
        double atFastest = rate * (LAST_SPEED / FIRST_SPEED - 1);
        if (count <= atFastest) {
            return SECONDS_TO_DOUBLE * Math.log(count / rate + 1) / Math.log(2);
        }
        return fastest + (count - atFastest) / LAST_SPEED;
    }

    /// The histogram while it plays.
    class Model implements Stage.Scene {

        final long[] bars = new long[bins];
        long outside;
        long count;
        private double sum;
        private double since;
        private double seconds;
        private volatile boolean forget;

        Model() {
            sliders.forEach(slider -> slider.whenChanged(() -> forget = true));
        }

        @Override
        public void restart() {
            java.util.Arrays.fill(bars, 0);
            outside = 0;
            count = 0;
            sum = 0;
            since = 0;
            forget = false;
        }

        @Override
        public void advance(double moment) {
            seconds = moment;
            if (forget) {
                restart();
                since = moment;
            }
            long wanted = Math.min(last(), valuesAfter(moment - since));
            for (int i = 0; i < MOST_VALUES_PER_PICTURE && count < wanted; i++) {
                double value = count < values.size() ? values.get((int) count) : experiment.getAsDouble();
                count(value);
            }
        }

        /// Puts one value in its bar.
        void count(double value) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("The experiment gave " + value + " as value number " + (count + 1)
                        + ". Is there a division by 0 in your program?");
            }
            count++;
            sum += value;
            int bar = (int) Math.floor((value - from) / (to - from) * bins);
            if (bar >= 0 && bar < bins) {
                bars[bar]++;
            } else {
                outside++;
            }
        }

        /// The number of values at the end: all values that you added, or the most values that you set.
        private long last() {
            return experiment == null ? Math.min(most, values.size()) : most;
        }

        @Override
        public double end() {
            long last = last();
            return last == Long.MAX_VALUE ? Double.POSITIVE_INFINITY : secondsFor(last);
        }

        /// The mean of all values until now.
        double mean() {
            return count == 0 ? Double.NaN : sum / count;
        }

        @Override
        public void draw(Graphics2D g, int width, int height) {
            Stage.begin(g, width, height);
            String rest = count == 0 ? "" : "mean " + Stage.number(mean())
                    + (outside > 0 ? ",  " + outside + (outside == 1 ? " value" : " values") + " outside the bars" : "");
            Stage.header(g, count + (count == 1 ? " value" : " values"), rest);

            int left = Stage.MARGIN + 10;
            int right = width - Stage.MARGIN;
            int top = 80;
            int bottom = height - 80;
            double highest = 0;
            for (long bar : bars) {
                highest = Math.max(highest, height(bar));
            }
            if (expected != null) {
                for (double chance : expected) {
                    highest = Math.max(highest, counts ? chance * count : chance);
                }
            }
            highest = highest == 0 ? (counts ? 10 : 0.1) : highest * 1.1;
            double pixelsPerUnit = (bottom - top) / highest;

            // The lines and numbers on the left side
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 13f));
            double step = SimpleAnimation.niceStep(highest, 8);
            if (counts) {
                step = Math.max(1, step);
            }
            for (int i = 0; i * step <= highest; i++) {
                double y = bottom - i * step * pixelsPerUnit;
                g.setColor(i == 0 ? Color.GRAY : new Color(0xE4E4E4));
                g.draw(new Line2D.Double(left, y, right, y));
                g.setColor(Color.GRAY);
                String label = counts ? Stage.number(i * step) : Stage.number(i * step * 100) + "%";
                g.drawString(label, left - 8 - g.getFontMetrics().stringWidth(label), (float) y + 5);
            }

            // The bars, and the expected chances on top of them
            double barWidth = (double) (right - left) / bins;
            double gap = barWidth > 6 ? Math.max(1, barWidth * 0.12) : 0;
            for (int i = 0; i < bins; i++) {
                double barHeight = height(bars[i]) * pixelsPerUnit;
                g.setColor(SimpleChart.COLORS[0]);
                g.fill(new Rectangle2D.Double(left + i * barWidth + gap / 2, bottom - barHeight, barWidth - gap, barHeight));
            }
            if (expected != null) {
                g.setColor(EXPECTED);
                g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < bins; i++) {
                    double y = bottom - (counts ? expected[i] * count : expected[i]) * pixelsPerUnit;
                    g.draw(new Line2D.Double(left + i * barWidth + gap / 2, y, left + (i + 1) * barWidth - gap / 2, y));
                }
                g.setStroke(new BasicStroke(1));
                Stage.legend(g, right, 30, List.of("Measured", "Expected"), List.of(SimpleChart.COLORS[0], EXPECTED));
            }

            drawNumbersBelow(g, left, right, bottom, barWidth);
            g.setColor(Color.DARK_GRAY);
            g.setFont(g.getFont().deriveFont(Font.BOLD, 15f));
            g.drawString(name, (left + right - g.getFontMetrics().stringWidth(name)) / 2f, bottom + 50);
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 13f));
            g.drawString(counts ? "Count" : "Share", 12, top - 20);
        }

        /// A whole number below its bar, or the borders of the bars at nice numbers.
        private void drawNumbersBelow(Graphics2D g, int left, int right, int bottom, double barWidth) {
            g.setColor(Color.GRAY);
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 13f));
            if (whole) {
                long lowest = Math.round(from + 0.5);
                double step = Math.max(1, SimpleAnimation.niceStep(bins, Math.max(1, (right - left) / 40)));
                for (int i = 0; i < bins; i++) {
                    if ((lowest + i) % (long) step == 0 || step == 1) {
                        String label = String.valueOf(lowest + i);
                        g.drawString(label, (float) (left + (i + 0.5) * barWidth) - g.getFontMetrics().stringWidth(label) / 2f,
                                bottom + 22);
                    }
                }
                return;
            }
            double step = SimpleAnimation.niceStep(to - from, Math.max(1, (right - left) / 80));
            for (long i = Math.round(Math.ceil(from / step)); i * step <= to + 1e-9 * (to - from); i++) {
                double x = left + (i * step - from) / (to - from) * (right - left);
                String label = Stage.number(i * step);
                g.drawString(label, (float) x - g.getFontMetrics().stringWidth(label) / 2f, bottom + 22);
            }
        }

        /// How high a bar is: its share of all values, or its count.
        private double height(long bar) {
            if (counts) {
                return bar;
            }
            return count == 0 ? 0 : (double) bar / count;
        }
    }
}
