package jquanta.common.charts;

import org.djunits.quantity.Duration;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/// A field of arrows, with particles that follow them, in three steps: create it, add a field and particles, show it.
///
/// ```
/// VectorFieldAnimation animation = new VectorFieldAnimation("Growth", 0, 10, 0, 1.5);
/// animation.setField((x, y) -> new VectorFieldAnimation.Arrow(1, y * (1 - y)));
/// animation.addParticle("Small start", 0, 0.05);
/// animation.show();
/// ```
///
/// The field tells for every place in which direction to go: an arrow. You see the arrows on a grid. They all have the
/// same length, so you can see the direction everywhere, and a darker arrow is a stronger one.
///
/// A particle follows the arrows: the arrow is its speed. That is how you draw the solution of a slope field, or a field
/// line of a magnet. With [#fieldIsAcceleration], the arrow changes the speed instead, like gravity, and a particle can
/// have a start speed.
///
/// The numbers can mean anything, so they are plain numbers. Give the sides a name with [#setAxes].
public final class VectorFieldAnimation {

    /// The direction and the strength of the field at one place: how much to the right (x) and how much up (y).
    ///
    /// @param x how much to the right; negative is to the left
    /// @param y how much up; negative is down
    public record Arrow(double x, double y) {
    }

    /// What the field is at every place.
    @FunctionalInterface
    public interface Field {

        /// The arrow at this place.
        Arrow at(double x, double y);
    }

    /// One picture takes this part of a second, so 4 steps in a picture are enough for a smooth line.
    private static final double SECONDS_PER_STEP = 0.004;
    private static final int MOST_STEPS_PER_PICTURE = 2000;
    private static final int MOST_TRAIL = 3000;

    private final String title;
    private final double xFrom;
    private final double xTo;
    private final double yFrom;
    private final double yTo;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private Field field;
    private String xName = "x";
    private String yName = "y";
    private boolean acceleration;
    private final List<String> names = new ArrayList<>();
    private final List<double[]> starts = new ArrayList<>();
    private double pace = 1;
    private double duration = Double.POSITIVE_INFINITY;
    private int across = 25;
    private final List<Slider> sliders = new ArrayList<>();

    /// A new animation, without a field. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    /// @param xFrom the number at the left side
    /// @param xTo   the number at the right side
    /// @param yFrom the number at the bottom
    /// @param yTo   the number at the top
    public VectorFieldAnimation(String title, double xFrom, double xTo, double yFrom, double yTo) {
        if (!(xFrom < xTo) || !(yFrom < yTo) || !Double.isFinite(xTo - xFrom) || !Double.isFinite(yTo - yFrom)) {
            throw new IllegalArgumentException("The left side must be before the right side, and the bottom below the top, "
                    + "not x from " + xFrom + " to " + xTo + " and y from " + yFrom + " to " + yTo + ".");
        }
        this.title = title;
        this.xFrom = xFrom;
        this.xTo = xTo;
        this.yFrom = yFrom;
        this.yTo = yTo;
    }

    /// The field: an arrow for every place.
    public void setField(Field field) {
        notShownYet();
        this.field = field;
    }

    /// The names of the sides, such as "time (years)" and "population".
    public void setAxes(String xName, String yName) {
        notShownYet();
        this.xName = xName;
        this.yName = yName;
    }

    /// The arrow changes the speed of a particle, and not its place: it is an acceleration, like gravity. Without this,
    /// the arrow is the speed itself.
    public void fieldIsAcceleration() {
        notShownYet();
        this.acceleration = true;
    }

    /// Adds a particle at this place, that starts without speed.
    public void addParticle(String name, double x, double y) {
        addParticle(name, x, y, 0, 0);
    }

    /// Adds a particle at this place, with this start speed. A start speed only works with [#fieldIsAcceleration].
    public void addParticle(String name, double x, double y, double vx, double vy) {
        notShownYet();
        for (double value : new double[] {x, y, vx, vy}) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("The particle " + name + " can't start with " + value
                        + ". Is there a division by 0 in your program?");
            }
        }
        names.add(name);
        starts.add(new double[] {x, y, vx, vy});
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

    /// How many arrows there are from the left to the right. It is 25 if you don't set it.
    public void setArrows(int across) {
        notShownYet();
        if (across < 2 || across > 100) {
            throw new IllegalArgumentException("There must be 2 to 100 arrows from left to right, not " + across + ".");
        }
        this.across = across;
    }

    /// Adds a slider below the field. Read its value in your field: a change works at once. You can add 2 sliders.
    ///
    /// @param name  what it changes, such as "Growth rate"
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
            Stage stage = new Stage(model, pace);
            Windows.open(title, stage.inside(sliders), 1024, 768);
            stage.play();
        });
    }

    /// Checks that there is something to show, and makes the animation that plays.
    Model model() {
        if (field == null) {
            throw new IllegalStateException("There is nothing to show yet. First give the animation a field.");
        }
        if (!acceleration && starts.stream().anyMatch(start -> start[2] != 0 || start[3] != 0)) {
            throw new IllegalStateException("A particle follows the arrows, so a start speed does nothing. Leave it out, or "
                    + "use fieldIsAcceleration().");
        }
        return new Model();
    }

    /// The particles while they move.
    class Model implements Stage.Scene {

        /// For every particle: x, y, vx, vy.
        final double[][] particles = new double[starts.size()][4];
        /// A particle stops where the field has no direction, such as at a division by 0, or when it is far away.
        final boolean[] stopped = new boolean[starts.size()];
        final List<List<double[]>> trails = new ArrayList<>();
        double seconds;

        @Override
        public void restart() {
            seconds = 0;
            trails.clear();
            for (int i = 0; i < starts.size(); i++) {
                particles[i] = starts.get(i).clone();
                stopped[i] = false;
                List<double[]> trail = new ArrayList<>();
                trail.add(new double[] {particles[i][0], particles[i][1]});
                trails.add(trail);
            }
        }

        @Override
        public void advance(double moment) {
            double longest = SECONDS_PER_STEP * pace;
            for (int steps = 0; seconds < moment && steps < MOST_STEPS_PER_PICTURE; steps++) {
                double dt = Math.min(longest, moment - seconds);
                for (int i = 0; i < particles.length; i++) {
                    if (!stopped[i]) {
                        move(i, dt);
                    }
                }
                seconds += dt;
            }
            for (int i = 0; i < particles.length; i++) {
                List<double[]> trail = trails.get(i);
                trail.add(new double[] {particles[i][0], particles[i][1]});
                if (trail.size() > MOST_TRAIL) {
                    for (int p = trail.size() - 2; p > 0; p -= 2) {
                        trail.remove(p);
                    }
                }
            }
        }

        /// One step of Runge-Kutta: it looks at the field four times, so the particle stays on its curve.
        void move(int i, double dt) {
            double[] p = particles[i];
            double[] k1 = change(p);
            double[] k2 = change(plus(p, k1, dt / 2));
            double[] k3 = change(plus(p, k2, dt / 2));
            double[] k4 = change(plus(p, k3, dt));
            double[] next = new double[4];
            for (int c = 0; c < 4; c++) {
                next[c] = p[c] + dt / 6 * (k1[c] + 2 * k2[c] + 2 * k3[c] + k4[c]);
            }
            double width = xTo - xFrom;
            double height = yTo - yFrom;
            boolean far = next[0] < xFrom - 10 * width || next[0] > xTo + 10 * width
                    || next[1] < yFrom - 10 * height || next[1] > yTo + 10 * height;
            for (double value : next) {
                far |= !Double.isFinite(value);
            }
            if (far) {
                stopped[i] = true;
            } else {
                particles[i] = next;
            }
        }

        /// How the place and the speed change: {vx, vy, ax, ay}.
        private double[] change(double[] p) {
            Arrow arrow = field.at(p[0], p[1]);
            if (arrow == null) {
                return new double[] {Double.NaN, Double.NaN, Double.NaN, Double.NaN};
            }
            return acceleration ? new double[] {p[2], p[3], arrow.x(), arrow.y()}
                    : new double[] {arrow.x(), arrow.y(), 0, 0};
        }

        private static double[] plus(double[] p, double[] change, double dt) {
            double[] sum = new double[4];
            for (int c = 0; c < 4; c++) {
                sum[c] = p[c] + change[c] * dt;
            }
            return sum;
        }

        @Override
        public double end() {
            return duration;
        }

        @Override
        public void draw(Graphics2D g, int width, int height) {
            Stage.begin(g, width, height);
            Stage.header(g, Stage.clock(seconds), Stage.pace(pace));

            int left = Stage.MARGIN + 10;
            int right = width - Stage.MARGIN;
            // Room for the legend above the field
            int top = Math.max(70, 55 + 22 * (names.size() - 1));
            int bottom = height - 70;
            View view = new View(left, right, top, bottom);
            drawSides(g, view);
            drawArrows(g, view);

            Graphics2D inside = (Graphics2D) g.create();
            inside.clipRect(left, top, right - left, bottom - top);
            List<Color> colors = new ArrayList<>();
            for (int i = 0; i < particles.length; i++) {
                Color color = Stage.color(i + 1);
                colors.add(color);
                Path2D trail = new Path2D.Double();
                List<double[]> points = trails.get(i);
                for (int p = 0; p < points.size(); p++) {
                    double x = view.x(points.get(p)[0]);
                    double y = view.y(points.get(p)[1]);
                    if (p == 0) {
                        trail.moveTo(x, y);
                    } else {
                        trail.lineTo(x, y);
                    }
                }
                inside.setColor(color);
                inside.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                inside.draw(trail);
                double x = view.x(particles[i][0]);
                double y = view.y(particles[i][1]);
                inside.fill(new Ellipse2D.Double(x - 8, y - 8, 16, 16));
                inside.setColor(Color.WHITE);
                inside.setStroke(new BasicStroke(2));
                inside.draw(new Ellipse2D.Double(x - 8, y - 8, 16, 16));
            }
            inside.dispose();
            if (!names.isEmpty()) {
                Stage.legend(g, right, 30, names, colors);
            }
        }

        private void drawSides(Graphics2D g, View view) {
            g.setColor(Color.GRAY);
            g.setStroke(new BasicStroke(1));
            g.drawRect(view.left, view.top, view.right - view.left, view.bottom - view.top);
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 13f));
            double step = SimpleAnimation.niceStep(xTo - xFrom, 10);
            for (long i = Math.round(Math.ceil(xFrom / step)); i * step <= xTo + 1e-9 * (xTo - xFrom); i++) {
                String label = Stage.number(i * step);
                g.drawString(label, (float) view.x(i * step) - g.getFontMetrics().stringWidth(label) / 2f, view.bottom + 20);
            }
            step = SimpleAnimation.niceStep(yTo - yFrom, 8);
            for (long i = Math.round(Math.ceil(yFrom / step)); i * step <= yTo + 1e-9 * (yTo - yFrom); i++) {
                String label = Stage.number(i * step);
                g.drawString(label, view.left - 8 - g.getFontMetrics().stringWidth(label), (float) view.y(i * step) + 5);
            }
            g.setColor(Color.DARK_GRAY);
            g.setFont(g.getFont().deriveFont(Font.BOLD, 14f));
            g.drawString(xName, (view.left + view.right - g.getFontMetrics().stringWidth(xName)) / 2f, view.bottom + 44);
            g.drawString(yName, 12, view.top - 12);
        }

        /// All arrows have the same length, and the strongest is the darkest.
        private void drawArrows(Graphics2D g, View view) {
            double cell = (double) (view.right - view.left) / across;
            int rows = Math.max(2, (int) Math.round((view.bottom - view.top) / cell));
            double rowHeight = (double) (view.bottom - view.top) / rows;
            double[][] strength = new double[rows][across];
            double[][][] direction = new double[rows][across][];
            double strongest = 0;
            for (int row = 0; row < rows; row++) {
                for (int column = 0; column < across; column++) {
                    double px = view.left + (column + 0.5) * cell;
                    double py = view.top + (row + 0.5) * rowHeight;
                    Arrow arrow = field.at(view.xValue(px), view.yValue(py));
                    if (arrow == null || !Double.isFinite(arrow.x()) || !Double.isFinite(arrow.y())) {
                        continue;
                    }
                    // On the screen, up is a smaller y, and the two sides may have different scales
                    double sx = arrow.x() * view.xScale;
                    double sy = -arrow.y() * view.yScale;
                    double length = Math.hypot(sx, sy);
                    if (length == 0) {
                        continue;
                    }
                    direction[row][column] = new double[] {px, py, sx / length, sy / length};
                    strength[row][column] = Math.hypot(arrow.x(), arrow.y());
                    strongest = Math.max(strongest, strength[row][column]);
                }
            }
            double half = 0.4 * Math.min(cell, rowHeight);
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int row = 0; row < rows; row++) {
                for (int column = 0; column < across; column++) {
                    double[] d = direction[row][column];
                    if (d == null) {
                        continue;
                    }
                    // A field can be very strong close to a charge, so the shade follows the logarithm
                    double part = strongest == 0 ? 0 : Math.clamp(1 + Math.log10(strength[row][column] / strongest) / 2, 0, 1);
                    int shade = (int) Math.round(205 - 165 * part);
                    g.setColor(new Color(shade, shade, Math.min(255, shade + 40)));
                    double x1 = d[0] - d[2] * half;
                    double y1 = d[1] - d[3] * half;
                    double x2 = d[0] + d[2] * half;
                    double y2 = d[1] + d[3] * half;
                    g.draw(new Line2D.Double(x1, y1, x2, y2));
                    double head = half * 0.45;
                    Path2D tip = new Path2D.Double();
                    tip.moveTo(x2, y2);
                    tip.lineTo(x2 - d[2] * head - d[3] * head * 0.5, y2 - d[3] * head + d[2] * head * 0.5);
                    tip.lineTo(x2 - d[2] * head + d[3] * head * 0.5, y2 - d[3] * head - d[2] * head * 0.5);
                    tip.closePath();
                    g.fill(tip);
                }
            }
        }
    }

    /// Translates the numbers of the field to pixels on the screen, and back.
    final class View {

        final int left;
        final int right;
        final int top;
        final int bottom;
        final double xScale;
        final double yScale;

        View(int left, int right, int top, int bottom) {
            this.left = left;
            this.right = right;
            this.top = top;
            this.bottom = bottom;
            this.xScale = (right - left) / (xTo - xFrom);
            this.yScale = (bottom - top) / (yTo - yFrom);
        }

        double x(double value) {
            return left + (value - xFrom) * xScale;
        }

        double y(double value) {
            return bottom - (value - yFrom) * yScale;
        }

        double xValue(double pixel) {
            return xFrom + (pixel - left) / xScale;
        }

        double yValue(double pixel) {
            return yFrom + (bottom - pixel) / yScale;
        }
    }
}
