package jquanta.common.charts;

import org.djunits.quantity.Duration;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.swing.*;

/// A grid of cells that changes step by step, in three steps: create it, add the cells and a rule, show it.
///
/// ```
/// GridAnimation grid = new GridAnimation("Measles", 60, 80);
/// grid.set(30, 40, ILL);
/// grid.setRule((cells, row, column) -> ...);
/// grid.show();
/// ```
///
/// Every cell holds a number. The rule gets the grid of now, and tells what one cell becomes in the next step. So all cells
/// change at the same moment, like in the Game of Life. You can also give whole grids that you made yourself, with
/// [#addFrame].
///
/// With [#setColor], each number is a group with its own color and name, such as "Ill", and the legend counts the cells
/// of each group. Without it, the grid is a heat map: a small number is dark blue, and a large number is red.
public final class GridAnimation {

    /// What a cell becomes in the next step.
    @FunctionalInterface
    public interface Rule {

        /// The number of this cell in the next step.
        ///
        /// @param cells  the whole grid, as it is now
        /// @param row    the row of the cell, from 0 at the top
        /// @param column the column of the cell, from 0 at the left
        double next(Cells cells, int row, int column);
    }

    /// The grid as it is now. A [Rule] reads it, and doesn't change it.
    public static final class Cells {

        private final double[][] values;
        private final double outside;
        private final Random random;
        private final int step;

        private Cells(double[][] values, double outside, Random random, int step) {
            this.values = values;
            this.outside = outside;
            this.random = random;
            this.step = step;
        }

        /// The number in this cell. Outside the grid, it is the number of [#setOutside], or 0.
        public double get(int row, int column) {
            if (row < 0 || column < 0 || row >= values.length || column >= values[0].length) {
                return outside;
            }
            return values[row][column];
        }

        /// The number of rows.
        public int rows() {
            return values.length;
        }

        /// The number of columns.
        public int columns() {
            return values[0].length;
        }

        /// The number of steps since the start: 0 for the first grid.
        public int step() {
            return step;
        }

        /// The sum of the 8 cells around this one: left, right, above, below and the corners.
        public double sumOfNeighbors(int row, int column) {
            double sum = 0;
            for (int down = -1; down <= 1; down++) {
                for (int right = -1; right <= 1; right++) {
                    if (down != 0 || right != 0) {
                        sum += get(row + down, column + right);
                    }
                }
            }
            return sum;
        }

        /// How many of the 8 cells around this one hold this number, such as the number of ill neighbors.
        public int countNeighbors(int row, int column, double value) {
            int count = 0;
            for (int down = -1; down <= 1; down++) {
                for (int right = -1; right <= 1; right++) {
                    if ((down != 0 || right != 0) && get(row + down, column + right) == value) {
                        count++;
                    }
                }
            }
            return count;
        }

        /// A random number from 0 to 1, for chance. With [#setSeed], every run gets the same numbers.
        public double random() {
            return random.nextDouble();
        }
    }

    private static final int MOST_STEPS_PER_PICTURE = 50;
    private static final int LEGEND_WIDTH = 230;
    private static final Color OTHER = new Color(0xB0B0B0);
    /// From a small number to a large one: dark blue, blue, light blue, yellow, red.
    private static final Color[] HEAT = {
            new Color(0x1B2A6B), new Color(0x2B7BBA), new Color(0x9AD1D4), new Color(0xF9E27D), new Color(0xD7301F)
    };

    private final String title;
    private final int rows;
    private final int columns;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final double[][] start;
    private Rule startRule;
    private Rule rule;
    private final List<double[][]> frames = new ArrayList<>();
    private final Map<Double, Group> groups = new LinkedHashMap<>();
    private double lowest = Double.NaN;
    private double highest = Double.NaN;
    private double stepsPerSecond = 10;
    private double secondsPerStep;
    private int steps = -1;
    private double outside;
    private Long seed;
    private final List<Slider> sliders = new ArrayList<>();

    /// A new grid, with 0 in every cell. Nothing is shown until you call [#show()].
    ///
    /// @param title   the title of the window
    /// @param rows    the number of rows, from top to bottom
    /// @param columns the number of columns, from left to right
    public GridAnimation(String title, int rows, int columns) {
        if (rows < 1 || columns < 1 || rows > 2000 || columns > 2000) {
            throw new IllegalArgumentException("A grid needs 1 to 2000 rows and columns, not " + rows + " rows and "
                    + columns + " columns.");
        }
        this.title = title;
        this.rows = rows;
        this.columns = columns;
        this.start = new double[rows][columns];
    }

    /// Puts a number in one cell of the first grid.
    public void set(int row, int column, double value) {
        notShownYet();
        if (row < 0 || row >= rows || column < 0 || column >= columns) {
            throw new IllegalArgumentException("The grid has rows 0 to " + (rows - 1) + " and columns 0 to " + (columns - 1)
                    + ", so there is no cell at row " + row + ", column " + column + ".");
        }
        start[row][column] = finite(value, "row " + row + ", column " + column);
    }

    /// Fills the first grid with a rule, every time that it starts. The rule gets the grid of [#set], so you can, for
    /// example, give every cell a chance to be vaccinated. With a slider in the rule, Again starts with the new value.
    public void setStart(Rule startRule) {
        notShownYet();
        this.startRule = startRule;
    }

    /// The rule that makes the next grid from the grid of now. Without a rule or frames, the grid stays as it is.
    public void setRule(Rule rule) {
        notShownYet();
        this.rule = rule;
    }

    /// Adds a whole grid that you made yourself, as the next step. The first frame is the first grid. A frame is
    /// `values[row][column]`, with as many rows and columns as the grid.
    public void addFrame(double[][] values) {
        notShownYet();
        if (values.length != rows || values[0].length != columns) {
            throw new IllegalArgumentException("A frame of this grid needs " + rows + " rows and " + columns
                    + " columns, not " + values.length + " rows and " + values[0].length + " columns.");
        }
        double[][] frame = new double[rows][];
        for (int row = 0; row < rows; row++) {
            if (values[row].length != columns) {
                throw new IllegalArgumentException("Row " + row + " of the frame has " + values[row].length
                        + " columns, and not " + columns + ".");
            }
            frame[row] = values[row].clone();
            for (int column = 0; column < columns; column++) {
                finite(frame[row][column], "row " + row + ", column " + column + " of frame " + frames.size());
            }
        }
        frames.add(frame);
    }

    /// Gives a number its own color and name, such as 1 for "Ill" in red. The legend counts the cells with each number.
    /// Numbers without a color are gray.
    public void setColor(double value, Color color, String name) {
        notShownYet();
        groups.put(finite(value, name), new Group(color, name));
    }

    /// For a heat map: the numbers that are dark blue and red. Without it, the lowest and the highest number of the first
    /// grid. Numbers outside this range get the color of its end.
    public void setRange(double lowest, double highest) {
        notShownYet();
        if (!(lowest < highest) || !Double.isFinite(lowest) || !Double.isFinite(highest)) {
            throw new IllegalArgumentException("The range of the colors needs a lowest number below the highest, not "
                    + lowest + " and " + highest + ".");
        }
        this.lowest = lowest;
        this.highest = highest;
    }

    /// How many steps you see in one second on the screen. It is 10 if you don't set it.
    public void setStepsPerSecond(double stepsPerSecond) {
        notShownYet();
        if (!(stepsPerSecond > 0) || stepsPerSecond > 1000) {
            throw new IllegalArgumentException("The steps per second must be more than 0 and at most 1000, not "
                    + stepsPerSecond + ".");
        }
        this.stepsPerSecond = stepsPerSecond;
    }

    /// How much time one step is in reality, such as one day. Then the clock shows that time, and not only the steps.
    public void setTimePerStep(Duration time) {
        notShownYet();
        if (!(time.si > 0) || !Double.isFinite(time.si)) {
            throw new IllegalArgumentException("A step needs a time of more than 0, not " + time + ".");
        }
        this.secondsPerStep = time.si;
    }

    /// Stops after this many steps. With a rule, it goes on until you close the window if you don't set it.
    public void setSteps(int steps) {
        notShownYet();
        if (steps < 0) {
            throw new IllegalArgumentException("The number of steps can't be below 0, and " + steps + " is.");
        }
        this.steps = steps;
    }

    /// The number of every cell outside the grid, for [Cells#get] and the neighbors at the edge. It is 0 if you don't
    /// set it.
    public void setOutside(double value) {
        notShownYet();
        this.outside = finite(value, "outside the grid");
    }

    /// Gives [Cells#random] the same numbers in every run, so you can repeat what happened. Without it, every run is
    /// different.
    public void setSeed(long seed) {
        notShownYet();
        this.seed = seed;
    }

    /// Adds a slider below the grid. Read its value in your rule: a change works at once. You can add 2 sliders.
    ///
    /// @param name  what it changes, such as "Vaccinated"
    /// @param from  the value at the left side
    /// @param to    the value at the right side
    /// @param start the value at the start
    /// @param unit  the unit after the value, such as "%", or an empty text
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

    private static double finite(double value, String where) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("The grid can't show " + value + " at " + where
                    + ". Is there a division by 0 in your program?");
        }
        return value;
    }

    /// Opens a window, and plays the animation. When all windows are closed and your main method is done, the program stops.
    ///
    /// Add everything before this. After it, the animation doesn't change anymore, so a change is an
    /// [IllegalStateException].
    public void show() {
        if (rule != null && !frames.isEmpty()) {
            throw new IllegalStateException("Give the grid a rule or frames, but not both.");
        }
        shown = true;
        SwingUtilities.invokeLater(() -> {
            Stage stage = new Stage(new Model(), 1);
            Windows.open(title, stage.inside(sliders), 1024, 768);
            stage.play();
        });
    }

    /// A number with its own color.
    private record Group(Color color, String name) {
    }

    /// The grid while it plays.
    class Model implements Stage.Scene {

        double[][] now = new double[rows][columns];
        private double[][] next = new double[rows][columns];
        int step;
        private Random random = new Random();
        /// The lowest and the highest number of the first grid, or of all frames. They don't change after show().
        private double[] range;

        @Override
        public void restart() {
            random = seed == null ? new Random() : new Random(seed);
            step = 0;
            double[][] first = frames.isEmpty() ? start : frames.getFirst();
            for (int row = 0; row < rows; row++) {
                System.arraycopy(first[row], 0, now[row], 0, columns);
            }
            if (startRule != null) {
                apply(startRule);
            }
        }

        @Override
        public void advance(double seconds) {
            int wanted = (int) Math.min(lastStep(), Math.floor(seconds * stepsPerSecond + 1e-9));
            if (!frames.isEmpty()) {
                step = wanted;
                double[][] frame = frames.get(step);
                for (int row = 0; row < rows; row++) {
                    System.arraycopy(frame[row], 0, now[row], 0, columns);
                }
                return;
            }
            for (int i = 0; i < MOST_STEPS_PER_PICTURE && step < wanted; i++) {
                nextStep();
            }
        }

        /// Makes the next grid with the rule.
        void nextStep() {
            apply(rule);
            step++;
        }

        private void apply(Rule someRule) {
            Cells cells = new Cells(now, outside, random, step);
            for (int row = 0; row < rows; row++) {
                for (int column = 0; column < columns; column++) {
                    double value = someRule.next(cells, row, column);
                    if (!Double.isFinite(value)) {
                        throw new IllegalArgumentException("The rule gives " + value + " for row " + row + ", column "
                                + column + " in step " + step + ". Is there a division by 0 in your program?");
                    }
                    next[row][column] = value;
                }
            }
            double[][] old = now;
            now = next;
            next = old;
        }

        /// The last step, or the largest number if it goes on until the window closes.
        private double lastStep() {
            if (!frames.isEmpty()) {
                return steps >= 0 ? Math.min(steps, frames.size() - 1) : frames.size() - 1;
            }
            if (rule == null) {
                return 0;
            }
            return steps >= 0 ? steps : Double.POSITIVE_INFINITY;
        }

        @Override
        public double end() {
            return lastStep() / stepsPerSecond;
        }

        @Override
        public void draw(Graphics2D g, int width, int height) {
            Stage.begin(g, width, height);
            String clock = secondsPerStep > 0 ? Stage.clock(step * secondsPerStep) : "Step " + step;
            String rest = (secondsPerStep > 0 ? "step " + step + ", " : "")
                    + Stage.number(stepsPerSecond) + (stepsPerSecond == 1 ? " step" : " steps") + " per second";
            Stage.header(g, clock, rest);

            int areaWidth = width - 2 * Stage.MARGIN - LEGEND_WIDTH;
            int areaHeight = height - 60 - 30;
            double cell = Math.max(0.1, Math.min((double) areaWidth / columns, (double) areaHeight / rows));
            int gridWidth = (int) Math.round(cell * columns);
            int gridHeight = (int) Math.round(cell * rows);
            int left = Stage.MARGIN + (areaWidth - gridWidth) / 2;
            int top = 60 + (areaHeight - gridHeight) / 2;

            Graphics2D picture = (Graphics2D) g.create();
            picture.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            picture.drawImage(image(), left, top, gridWidth, gridHeight, null);
            picture.dispose();
            if (cell >= 12) {
                g.setColor(new Color(255, 255, 255, 120));
                g.setStroke(new BasicStroke(1));
                for (int row = 0; row <= rows; row++) {
                    int y = top + (int) Math.round(row * cell);
                    g.drawLine(left, y, left + gridWidth, y);
                }
                for (int column = 0; column <= columns; column++) {
                    int x = left + (int) Math.round(column * cell);
                    g.drawLine(x, top, x, top + gridHeight);
                }
            }
            g.setColor(Color.GRAY);
            g.drawRect(left, top, gridWidth, gridHeight);

            int legendLeft = width - Stage.MARGIN - LEGEND_WIDTH + 30;
            if (groups.isEmpty()) {
                drawHeatLegend(g, legendLeft, top);
            } else {
                drawGroups(g, legendLeft, top);
            }
        }

        /// A picture with one pixel for every cell.
        BufferedImage image() {
            BufferedImage image = new BufferedImage(columns, rows, BufferedImage.TYPE_INT_RGB);
            double low = low();
            double high = high();
            for (int row = 0; row < rows; row++) {
                for (int column = 0; column < columns; column++) {
                    image.setRGB(column, row, color(now[row][column], low, high).getRGB());
                }
            }
            return image;
        }

        private Color color(double value, double low, double high) {
            if (!groups.isEmpty()) {
                Group group = groups.get(value == 0 ? 0.0 : value);
                return group == null ? OTHER : group.color();
            }
            return heat((value - low) / (high - low));
        }

        private void drawGroups(Graphics2D g, int left, int top) {
            Map<Double, Integer> counts = new LinkedHashMap<>();
            groups.keySet().forEach(value -> counts.put(value, 0));
            int others = 0;
            for (double[] row : now) {
                for (double value : row) {
                    Integer count = counts.get(value == 0 ? 0.0 : value);
                    if (count == null) {
                        others++;
                    } else {
                        counts.put(value == 0 ? 0.0 : value, count + 1);
                    }
                }
            }
            int y = top + 12;
            for (Map.Entry<Double, Group> entry : groups.entrySet()) {
                drawGroup(g, left, y, entry.getValue().color(), entry.getValue().name(), counts.get(entry.getKey()));
                y += 26;
            }
            if (others > 0) {
                drawGroup(g, left, y, OTHER, "Other", others);
            }
        }

        private static void drawGroup(Graphics2D g, int left, int y, Color color, String name, int count) {
            g.setColor(color);
            g.fillRect(left, y - 13, 16, 16);
            g.setColor(Color.GRAY);
            g.drawRect(left, y - 13, 16, 16);
            g.setColor(Color.DARK_GRAY);
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 15f));
            g.drawString(name + ": " + count, left + 26, y);
        }

        private void drawHeatLegend(Graphics2D g, int left, int top) {
            int barHeight = 240;
            for (int y = 0; y < barHeight; y++) {
                g.setColor(heat(1 - (double) y / (barHeight - 1)));
                g.fillRect(left, top + y, 22, 1);
            }
            g.setColor(Color.GRAY);
            g.drawRect(left, top, 22, barHeight);
            g.setColor(Color.DARK_GRAY);
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 14f));
            g.drawString(Stage.number(high()), left + 32, top + 10);
            g.drawString(Stage.number(low()), left + 32, top + barHeight);
        }

        private double low() {
            if (!Double.isNaN(lowest)) {
                return lowest;
            }
            return range()[0];
        }

        private double high() {
            if (!Double.isNaN(highest)) {
                return highest;
            }
            return range()[1];
        }

        /// The lowest and the highest number of the first grid, or of all frames.
        private double[] range() {
            if (range != null) {
                return range;
            }
            double low = Double.POSITIVE_INFINITY;
            double high = Double.NEGATIVE_INFINITY;
            List<double[][]> grids = frames.isEmpty() ? List.<double[][]>of(start) : frames;
            for (double[][] grid : grids) {
                for (double[] row : grid) {
                    for (double value : row) {
                        low = Math.min(low, value);
                        high = Math.max(high, value);
                    }
                }
            }
            range = high > low ? new double[] {low, high} : new double[] {low, low + 1};
            return range;
        }
    }

    /// The color of a heat map, for a part from 0 (dark blue) to 1 (red).
    static Color heat(double part) {
        double place = Math.clamp(part, 0, 1) * (HEAT.length - 1);
        int below = Math.min(HEAT.length - 2, (int) place);
        double between = place - below;
        Color from = HEAT[below];
        Color to = HEAT[below + 1];
        return new Color((int) Math.round(from.getRed() + between * (to.getRed() - from.getRed())),
                (int) Math.round(from.getGreen() + between * (to.getGreen() - from.getGreen())),
                (int) Math.round(from.getBlue() + between * (to.getBlue() - from.getBlue())));
    }
}
