package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.*;

/// Shows waves that move, in three steps: create it, add waves, show it.
///
/// ```
/// WaveAnimation animation = new WaveAnimation("A guitar string", Length.ofSi(0), Length.ofSi(0.65));
/// animation.addWave("To the right", (x, t) -> ...);
/// animation.addWave("To the left", (x, t) -> ...);
/// animation.showSum("Together");
/// animation.show();
/// ```
///
/// A wave is a formula: how high it is at place x and time t. With [#showSum], you also see all waves added up. That is
/// superposition: waves don't bump into each other, they just add up. With [#showNodes], red dots mark the places that
/// stay still, the nodes of a standing wave.
///
/// A second in your program takes a second on the screen, so a fast wave needs [#setPace], such as 0.01 for a hundred
/// times as slow.
public final class WaveAnimation {

    /// How high a wave is, at a place and a time.
    @FunctionalInterface
    public interface Wave {

        /// How high the wave is at this place, at this time. Below the middle line is a negative length.
        Length at(Length x, Duration t);
    }

    /// The waves are measured at this many places.
    static final int PLACES = 401;
    /// The nodes are only known after the waves have moved for a while: this many pictures.
    private static final int PICTURES_BEFORE_NODES = 30;
    /// A place is a node if it never goes higher than this part of the highest place.
    private static final double NODE = 0.04;
    private static final Color SUM = new Color(0x222222);
    private static final Color NODES = new Color(0xD62728);

    private final String title;
    private final double from;
    private final double to;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final Map<String, Wave> waves = new LinkedHashMap<>();
    private String sumName;
    private boolean nodes;
    private double pace = 1;
    private double duration = Double.POSITIVE_INFINITY;
    private double fixedHeight;
    private final List<Slider> sliders = new ArrayList<>();

    /// A new animation without waves. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    /// @param from  the place at the left side
    /// @param to    the place at the right side
    public WaveAnimation(String title, Length from, Length to) {
        if (!(from.si < to.si) || !Double.isFinite(from.si) || !Double.isFinite(to.si)) {
            throw new IllegalArgumentException("The left side must be before the right side, not at " + from + " and " + to
                    + ".");
        }
        this.title = title;
        this.from = from.si;
        this.to = to.si;
    }

    /// Adds a wave. Every wave has its own color, and its name in the legend.
    public void addWave(String name, Wave wave) {
        notShownYet();
        if (waves.containsKey(name)) {
            throw new IllegalArgumentException("There is a wave with the name " + name + " already.");
        }
        waves.put(name, wave);
    }

    /// Also shows all waves added up, as a thick black line with this name.
    public void showSum(String name) {
        notShownYet();
        this.sumName = name;
    }

    /// Marks the places that stay still with red dots: the nodes. It looks at the sum, or at the only wave.
    public void showNodes() {
        notShownYet();
        this.nodes = true;
    }

    /// Plays the animation faster or slower than in reality: 10 is ten times as fast, and 0.1 is ten times as slow.
    public void setPace(double pace) {
        notShownYet();
        if (!(pace > 0) || !Double.isFinite(pace)) {
            throw new IllegalArgumentException("The pace must be more than 0, and not " + pace + ".");
        }
        this.pace = pace;
    }

    /// Stops at this time. Without it, it goes on until you close the window.
    public void setDuration(Duration duration) {
        notShownYet();
        if (!(duration.si > 0)) {
            throw new IllegalArgumentException("The duration must be more than 0, and not " + duration + ".");
        }
        this.duration = duration.si;
    }

    /// The highest point at the top of the window. Without it, the window grows with the highest wave that it has seen.
    public void setHeight(Length height) {
        notShownYet();
        if (!(height.si > 0) || !Double.isFinite(height.si)) {
            throw new IllegalArgumentException("The height must be more than 0, and not " + height + ".");
        }
        this.fixedHeight = height.si;
    }

    /// Adds a slider below the waves. Read its value in your wave: a change works at once. You can add 2 sliders.
    ///
    /// @param name  what it changes, such as "Frequency"
    /// @param from  the value at the left side
    /// @param to    the value at the right side
    /// @param start the value at the start
    /// @param unit  the unit after the value, such as "Hz", or an empty text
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
        if (waves.isEmpty()) {
            throw new IllegalStateException("There is nothing to show yet. First add a wave to the animation.");
        }
        shown = true;
        Model model = new Model();
        SwingUtilities.invokeLater(() -> {
            Stage stage = new Stage(model, pace);
            Windows.open(title, stage.inside(sliders), 1024, 768);
            stage.play();
        });
    }

    /// The waves while they play.
    class Model implements Stage.Scene {

        final double[] places = new double[PLACES];
        final double[][] heights = new double[waves.size()][PLACES];
        final double[] sum = new double[PLACES];
        /// How far each place went from the middle line, since the start or the last change of a slider.
        final double[] farthest = new double[PLACES];
        private int pictures;
        private volatile boolean forget;
        double seconds;
        double height;

        Model() {
            for (int i = 0; i < PLACES; i++) {
                places[i] = from + (to - from) * i / (PLACES - 1);
            }
            sliders.forEach(slider -> slider.whenChanged(() -> forget = true));
        }

        @Override
        public void restart() {
            seconds = 0;
            height = fixedHeight;
            forget = true;
        }

        @Override
        public void advance(double moment) {
            seconds = moment;
            Duration t = Duration.ofSi(moment);
            java.util.Arrays.fill(sum, 0);
            int number = 0;
            for (Map.Entry<String, Wave> wave : waves.entrySet()) {
                for (int i = 0; i < PLACES; i++) {
                    double y = wave.getValue().at(Length.ofSi(places[i]), t).si;
                    if (!Double.isFinite(y)) {
                        throw new IllegalArgumentException("The wave " + wave.getKey() + " is " + y + " at "
                                + Stage.number(places[i]) + " m after " + Stage.number(moment)
                                + " s. Is there a division by 0 in your program?");
                    }
                    heights[number][i] = y;
                    sum[i] += y;
                }
                number++;
            }
            if (forget) {
                java.util.Arrays.fill(farthest, 0);
                pictures = 0;
                forget = false;
            }
            pictures++;
            double[] watched = watched();
            for (int i = 0; i < PLACES; i++) {
                farthest[i] = Math.max(farthest[i], Math.abs(watched[i]));
            }
            if (fixedHeight == 0) {
                for (double[] wave : heights) {
                    for (double y : wave) {
                        height = Math.max(height, Math.abs(y));
                    }
                }
                if (sumName != null) {
                    for (double y : sum) {
                        height = Math.max(height, Math.abs(y));
                    }
                }
            }
        }

        /// The sum, or the only wave.
        private double[] watched() {
            return sumName != null || waves.size() > 1 ? sum : heights[0];
        }

        /// The places that stay still. Empty until the waves have moved for a while.
        List<Double> nodes() {
            List<Double> found = new ArrayList<>();
            double most = 0;
            for (double far : farthest) {
                most = Math.max(most, far);
            }
            if (!nodes || pictures < PICTURES_BEFORE_NODES || most == 0) {
                return found;
            }
            for (int i = 0; i < PLACES; i++) {
                boolean lowest = (i == 0 || farthest[i] <= farthest[i - 1]) && (i == PLACES - 1 || farthest[i] < farthest[i + 1]);
                if (lowest && farthest[i] < NODE * most) {
                    found.add(places[i]);
                }
            }
            return found;
        }

        @Override
        public double end() {
            return duration;
        }

        @Override
        public void draw(Graphics2D g, int width, int height) {
            Stage.begin(g, width, height);
            Stage.header(g, Stage.clock(seconds), Stage.pace(pace));

            int left = Stage.MARGIN;
            int right = width - Stage.MARGIN;
            int top = 80;
            int bottom = height - 60;
            double middle = (top + bottom) / 2.0;
            double highest = this.height > 0 ? this.height * 1.1 : 1;
            double pixelsPerMeterUp = (bottom - top) / 2.0 / highest;

            // The lines and numbers along the sides
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 13f));
            double step = SimpleAnimation.niceStep(2 * highest, 8);
            Stage.LengthScale up = Stage.LengthScale.of(highest);
            for (long i = Math.round(Math.ceil(-highest / step)); i * step <= highest; i++) {
                double y = middle - i * step * pixelsPerMeterUp;
                g.setColor(i == 0 ? Color.GRAY : new Color(0xE4E4E4));
                g.setStroke(new BasicStroke(i == 0 ? 2 : 1));
                g.draw(new Line2D.Double(left, y, right, y));
                g.setColor(Color.GRAY);
                String label = up.text(i * step);
                g.drawString(label, left - 8 - g.getFontMetrics().stringWidth(label), (float) y + 5);
            }
            double sideStep = SimpleAnimation.niceStep(to - from, 10);
            Stage.LengthScale along = Stage.LengthScale.of(to - from);
            for (long i = Math.round(Math.ceil(from / sideStep)); i * sideStep <= to + 1e-12 * (to - from); i++) {
                double x = left + (i * sideStep - from) / (to - from) * (right - left);
                String label = along.text(i * sideStep);
                g.drawString(label, (float) x - g.getFontMetrics().stringWidth(label) / 2f, bottom + 24);
            }

            // The waves, then the sum on top of them
            List<String> names = new ArrayList<>(waves.keySet());
            List<Color> colors = new ArrayList<>();
            for (int number = 0; number < heights.length; number++) {
                Color color = Stage.color(number);
                colors.add(color);
                g.setColor(sumName != null ? Stage.withAlpha(color, 170) : color);
                g.setStroke(new BasicStroke(sumName != null ? 2 : 3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(curve(heights[number], left, right, middle, pixelsPerMeterUp));
            }
            if (sumName != null) {
                names.add(sumName);
                colors.add(SUM);
                g.setColor(SUM);
                g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(curve(sum, left, right, middle, pixelsPerMeterUp));
            }

            List<Double> still = nodes();
            g.setColor(NODES);
            for (double place : still) {
                double x = left + (place - from) / (to - from) * (right - left);
                g.fill(new Ellipse2D.Double(x - 7, middle - 7, 14, 14));
            }
            if (nodes) {
                names.add(still.isEmpty() ? "Nodes: not yet" : "Nodes: " + still.size());
                colors.add(NODES);
            }
            Stage.legend(g, right, 30, names, colors);
        }

        private Path2D curve(double[] values, double left, double right, double middle, double pixelsPerMeterUp) {
            Path2D curve = new Path2D.Double();
            for (int i = 0; i < PLACES; i++) {
                double x = left + (right - left) * i / (PLACES - 1);
                double y = middle - values[i] * pixelsPerMeterUp;
                if (i == 0) {
                    curve.moveTo(x, y);
                } else {
                    curve.lineTo(x, y);
                }
            }
            return curve;
        }
    }
}
