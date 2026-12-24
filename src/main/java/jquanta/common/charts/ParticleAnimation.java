package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.quantity.Mass;
import org.djunits.quantity.Speed;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.DoubleSupplier;
import javax.swing.*;

/// Particles that fly through a box and bounce, in three steps: create it, add particles, show it.
///
/// ```
/// ParticleAnimation box = new ParticleAnimation("A gas", Length.ofSi(1), Length.ofSi(0.6));
/// box.addParticles("Gas", 200, Speed.ofSi(0.3));
/// box.show();
/// ```
///
/// The particles fly in straight lines, and bounce off the sides of the box, off walls and off each other. A bounce is
/// elastic: together the particles keep all their energy and momentum. With [#addWall], you can put walls in the box, and
/// a gap between two walls is a slit.
///
/// With [#addReaction], two particles that bump into each other can become one new particle, such as A and B that become
/// AB. The legend counts the particles of every kind, and a small chart shows how the counts change.
///
/// The animation plays at a pace where a particle crosses the box in about 4 seconds. Use [#setPace] for another pace.
public final class ParticleAnimation {

    /// A particle never moves more than this part of its radius in one step, so it can't jump through another.
    private static final double MOST_PART_OF_RADIUS = 0.4;
    private static final int MOST_STEPS_PER_PICTURE = 4000;
    private static final int MOST_HISTORY = 2000;
    private static final int SIDE_WIDTH = 230;
    private static final double SECONDS_TO_CROSS = 4;
    private static final Color WALL = new Color(0x444444);

    private final String title;
    private final double width;
    private final double height;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final Map<String, Kind> kinds = new LinkedHashMap<>();
    private final List<Start> starts = new ArrayList<>();
    private final List<Group> groups = new ArrayList<>();
    private final List<Wall> walls = new ArrayList<>();
    private final List<Reaction> reactions = new ArrayList<>();
    private Long seed;
    private double pace;
    private double duration = Double.POSITIVE_INFINITY;
    private final List<Slider> sliders = new ArrayList<>();

    /// A new, empty box. Nothing is shown until you call [#show()].
    ///
    /// @param title  the title of the window
    /// @param width  how wide the box is
    /// @param height how high the box is
    public ParticleAnimation(String title, Length width, Length height) {
        if (!(width.si > 0) || !(height.si > 0) || !Double.isFinite(width.si) || !Double.isFinite(height.si)) {
            throw new IllegalArgumentException("A box needs a width and a height of more than 0, not " + width + " and "
                    + height + ".");
        }
        this.title = title;
        this.width = width.si;
        this.height = height.si;
    }

    /// Gives a kind of particle its mass and size. A heavy particle pushes a light one away, and hardly moves itself.
    /// Without it, all particles have the same mass, and a radius of 1/100 of the box.
    public void setKind(String kind, Mass mass, Length radius) {
        notShownYet();
        if (!(mass.si > 0) || !Double.isFinite(mass.si)) {
            throw new IllegalArgumentException("The mass of " + kind + " must be more than 0, not " + mass + ".");
        }
        if (!(radius.si > 0) || !(radius.si < Math.min(width, height) / 4)) {
            throw new IllegalArgumentException("The radius of " + kind + " must be more than 0 and less than a quarter of the "
                    + "box, not " + radius + ".");
        }
        Kind old = kinds.get(kind);
        kinds.put(kind, new Kind(kind, mass.si, radius.si, old == null ? Stage.color(kinds.size()) : old.color(), true));
    }

    /// Adds particles of this kind at random places in the box, each in a random direction, all with this speed.
    public void addParticles(String kind, int count, Speed speed) {
        addParticles(kind, count, speed, Length.ofSi(0), Length.ofSi(width));
    }

    /// Adds particles of this kind at random places between two distances from the left side, such as the left half of
    /// the box. Each goes in a random direction, and all have this speed.
    public void addParticles(String kind, int count, Speed speed, Length fromLeft, Length toLeft) {
        notShownYet();
        if (count < 0 || count > 20_000) {
            throw new IllegalArgumentException("The number of particles must be 0 to 20000, not " + count + ".");
        }
        checkSpeed(kind, speed.si);
        if (!(fromLeft.si >= 0 && fromLeft.si < toLeft.si && toLeft.si <= width)) {
            throw new IllegalArgumentException("The particles must start inside the box, from 0 m to " + Stage.number(width)
                    + " m, not from " + fromLeft + " to " + toLeft + ".");
        }
        kind(kind);
        groups.add(new Group(kind, count, speed.si, fromLeft.si, toLeft.si));
    }

    /// Adds one particle, at this place, with this speed to the right (vx) and up (vy). The place is measured from the
    /// bottom left corner of the box.
    public void addParticle(String kind, Length x, Length y, Speed vx, Speed vy) {
        notShownYet();
        if (!(x.si >= 0 && x.si <= width && y.si >= 0 && y.si <= height)) {
            throw new IllegalArgumentException("The particle " + kind + " must start inside the box, not at " + x + ", " + y
                    + ".");
        }
        checkSpeed(kind, vx.si);
        checkSpeed(kind, vy.si);
        kind(kind);
        starts.add(new Start(kind, x.si, y.si, vx.si, vy.si));
    }

    private static void checkSpeed(String kind, double speed) {
        if (!Double.isFinite(speed)) {
            throw new IllegalArgumentException("The particles " + kind + " can't have a speed of " + speed
                    + " m/s. Is there a division by 0 in your program?");
        }
    }

    /// Adds a wall from one place to another, measured from the bottom left corner of the box. Particles bounce off it.
    /// Leave a gap between two walls, and you have a slit.
    public void addWall(Length x1, Length y1, Length x2, Length y2) {
        notShownYet();
        for (double value : new double[] {x1.si, y1.si, x2.si, y2.si}) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("A wall can't go to " + value + " m. Is there a division by 0 in your program?");
            }
        }
        walls.add(new Wall(x1.si, y1.si, x2.si, y2.si));
    }

    /// When a particle of kind a bumps into one of kind b, they become one particle of the product, with this chance.
    /// A chance of 1 is always, and 0.1 is one bump in ten. The product keeps their momentum.
    public void addReaction(String a, String b, String product, double chance) {
        if (!(chance >= 0 && chance <= 1)) {
            throw new IllegalArgumentException("A chance must be from 0 to 1, not " + chance + ".");
        }
        addReaction(a, b, product, () -> chance);
    }

    /// The same, with a chance that can change while it plays, such as a [Slider] from 0 to 1.
    public void addReaction(String a, String b, String product, DoubleSupplier chance) {
        notShownYet();
        kind(a);
        kind(b);
        kind(product);
        reactions.add(new Reaction(a, b, product, chance));
    }

    /// Gives every run the same random places and directions, so you can repeat what happened. Without it, every run
    /// is different.
    public void setSeed(long seed) {
        notShownYet();
        this.seed = seed;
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

    /// Adds a slider below the box. Read its value in your program, or give it to [#addReaction]: a change works at
    /// once. You can add 2 sliders.
    ///
    /// @param name  what it changes, such as "Chance"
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

    /// The kind with this name. The first time, it gets the next color, and the mass and size that every kind gets.
    private Kind kind(String name) {
        return kinds.computeIfAbsent(name, _ -> new Kind(name, 1, Math.min(width, height) / 100, Stage.color(kinds.size()),
                false));
    }

    /// Opens a window, and plays the animation. When all windows are closed and your main method is done, the program stops.
    ///
    /// Add everything before this. After it, the animation doesn't change anymore, so a change is an
    /// [IllegalStateException].
    public void show() {
        if (starts.isEmpty() && groups.stream().allMatch(group -> group.count() == 0)) {
            throw new IllegalStateException("There is nothing to show yet. First add particles to the box.");
        }
        shown = true;
        Model model = new Model();
        SwingUtilities.invokeLater(() -> {
            Stage stage = new Stage(model, pace());
            Windows.open(title, stage.inside(sliders), 1024, 768);
            stage.play();
        });
    }

    /// The pace of [#setPace], or the pace where a particle with the average speed crosses the box in about 4 seconds.
    double pace() {
        if (pace > 0) {
            return pace;
        }
        double sum = 0;
        int count = 0;
        for (Group group : groups) {
            sum += group.speed() * group.count();
            count += group.count();
        }
        for (Start start : starts) {
            sum += Math.hypot(start.vx(), start.vy());
            count++;
        }
        return sum > 0 ? width / (sum / count) / SECONDS_TO_CROSS : 1;
    }

    /// A kind of particle. A product without its own mass gets the mass of the two particles together.
    private record Kind(String name, double mass, double radius, Color color, boolean given) {
    }

    private record Start(String kind, double x, double y, double vx, double vy) {
    }

    private record Group(String kind, int count, double speed, double left, double right) {
    }

    private record Wall(double x1, double y1, double x2, double y2) {
    }

    private record Reaction(String a, String b, String product, DoubleSupplier chance) {

        boolean between(String one, String other) {
            return a.equals(one) && b.equals(other) || a.equals(other) && b.equals(one);
        }
    }

    /// The particles while they fly. The places are in meters from the bottom left corner, and the speeds in m/s.
    class Model implements Stage.Scene {

        private final List<Kind> kindList = new ArrayList<>();
        double[] x = new double[64];
        double[] y = new double[64];
        double[] vx = new double[64];
        double[] vy = new double[64];
        int[] kind = new int[64];
        int count;
        double seconds;
        private Random random = new Random();
        /// For the small chart: the time, and the count of every kind.
        final List<double[]> history = new ArrayList<>();
        private double historyStep;

        Model() {
            for (Kind someKind : kinds.values()) {
                kindList.add(someKind);
            }
            // A product without its own mass gets the mass of what made it, and the same surface
            for (Reaction reaction : reactions) {
                Kind product = kinds.get(reaction.product());
                if (!product.given()) {
                    Kind a = kinds.get(reaction.a());
                    Kind b = kinds.get(reaction.b());
                    Kind made = new Kind(product.name(), a.mass() + b.mass(), Math.hypot(a.radius(), b.radius()),
                            product.color(), true);
                    kindList.set(kindList.indexOf(product), made);
                }
            }
        }

        @Override
        public void restart() {
            random = seed == null ? new Random() : new Random(seed);
            count = 0;
            seconds = 0;
            history.clear();
            historyStep = 0;
            for (Start start : starts) {
                add(index(start.kind()), start.x(), start.y(), start.vx(), start.vy());
            }
            for (Group group : groups) {
                int number = index(group.kind());
                double radius = kindList.get(number).radius();
                for (int i = 0; i < group.count(); i++) {
                    double[] place = freePlace(radius, group.left(), group.right());
                    double angle = 2 * Math.PI * random.nextDouble();
                    add(number, place[0], place[1], group.speed() * Math.cos(angle), group.speed() * Math.sin(angle));
                }
            }
            remember();
        }

        private int index(String name) {
            for (int i = 0; i < kindList.size(); i++) {
                if (kindList.get(i).name().equals(name)) {
                    return i;
                }
            }
            throw new IllegalStateException("There is no kind " + name);
        }

        /// A random place where the particle doesn't touch a wall or another particle, if there is one.
        private double[] freePlace(double radius, double left, double right) {
            double low = Math.max(radius, left);
            double high = Math.min(width - radius, right);
            double[] place = new double[2];
            for (int attempt = 0; attempt < 200; attempt++) {
                place[0] = low < high ? low + (high - low) * random.nextDouble() : (left + right) / 2;
                place[1] = radius + (height - 2 * radius) * random.nextDouble();
                if (free(place[0], place[1], radius)) {
                    break;
                }
            }
            return place;
        }

        private boolean free(double px, double py, double radius) {
            for (Wall wall : walls) {
                if (distance(wall, px, py)[0] < radius) {
                    return false;
                }
            }
            for (int i = 0; i < count; i++) {
                if (Math.hypot(x[i] - px, y[i] - py) < radius + radius(i)) {
                    return false;
                }
            }
            return true;
        }

        private void add(int number, double px, double py, double speedX, double speedY) {
            if (count == x.length) {
                x = Arrays.copyOf(x, 2 * count);
                y = Arrays.copyOf(y, 2 * count);
                vx = Arrays.copyOf(vx, 2 * count);
                vy = Arrays.copyOf(vy, 2 * count);
                kind = Arrays.copyOf(kind, 2 * count);
            }
            x[count] = px;
            y[count] = py;
            vx[count] = speedX;
            vy[count] = speedY;
            kind[count] = number;
            count++;
        }

        private void remove(int i) {
            count--;
            x[i] = x[count];
            y[i] = y[count];
            vx[i] = vx[count];
            vy[i] = vy[count];
            kind[i] = kind[count];
        }

        double radius(int i) {
            return kindList.get(kind[i]).radius();
        }

        double mass(int i) {
            return kindList.get(kind[i]).mass();
        }

        @Override
        public void advance(double moment) {
            for (int steps = 0; seconds < moment && steps < MOST_STEPS_PER_PICTURE; steps++) {
                step(Math.min(moment - seconds, longestStep()));
            }
            remember();
        }

        /// A step in which no particle moves more than a part of its radius.
        private double longestStep() {
            double fastest = 0;
            double smallest = Double.POSITIVE_INFINITY;
            for (int i = 0; i < count; i++) {
                fastest = Math.max(fastest, Math.hypot(vx[i], vy[i]));
                smallest = Math.min(smallest, radius(i));
            }
            return fastest == 0 ? Double.POSITIVE_INFINITY : MOST_PART_OF_RADIUS * smallest / fastest;
        }

        /// Moves every particle on, and lets it bounce.
        void step(double dt) {
            for (int i = 0; i < count; i++) {
                x[i] += vx[i] * dt;
                y[i] += vy[i] * dt;
                bounceOffSides(i);
                for (Wall wall : walls) {
                    bounceOffWall(i, wall);
                }
            }
            bumpIntoEachOther();
            seconds += dt;
        }

        private void bounceOffSides(int i) {
            double r = radius(i);
            if (x[i] < r) {
                x[i] = Math.min(2 * r - x[i], width - r);
                vx[i] = Math.abs(vx[i]);
            } else if (x[i] > width - r) {
                x[i] = Math.max(2 * (width - r) - x[i], r);
                vx[i] = -Math.abs(vx[i]);
            }
            if (y[i] < r) {
                y[i] = Math.min(2 * r - y[i], height - r);
                vy[i] = Math.abs(vy[i]);
            } else if (y[i] > height - r) {
                y[i] = Math.max(2 * (height - r) - y[i], r);
                vy[i] = -Math.abs(vy[i]);
            }
        }

        private void bounceOffWall(int i, Wall wall) {
            double[] closest = distance(wall, x[i], y[i]);
            double r = radius(i);
            if (closest[0] >= r) {
                return;
            }
            // The direction from the wall to the particle
            double nx = x[i] - closest[1];
            double ny = y[i] - closest[2];
            double length = Math.hypot(nx, ny);
            if (length == 0) {
                nx = -(wall.y2() - wall.y1());
                ny = wall.x2() - wall.x1();
                length = Math.hypot(nx, ny);
                if (nx * vx[i] + ny * vy[i] > 0) {
                    nx = -nx;
                    ny = -ny;
                }
            }
            nx /= length;
            ny /= length;
            double towards = vx[i] * nx + vy[i] * ny;
            if (towards < 0) {
                vx[i] -= 2 * towards * nx;
                vy[i] -= 2 * towards * ny;
            }
            x[i] = closest[1] + nx * r;
            y[i] = closest[2] + ny * r;
        }

        /// Finds the pairs that touch, with a grid of squares: a particle can only touch the ones in the squares around it.
        private void bumpIntoEachOther() {
            double largest = 0;
            for (int i = 0; i < count; i++) {
                largest = Math.max(largest, radius(i));
            }
            double size = 2 * largest;
            int columns = Math.max(1, (int) Math.min(1000, width / size));
            int rows = Math.max(1, (int) Math.min(1000, height / size));
            int[] first = new int[columns * rows];
            Arrays.fill(first, -1);
            int[] next = new int[count];
            int[] square = new int[count];
            for (int i = 0; i < count; i++) {
                int column = Math.clamp((int) (x[i] / width * columns), 0, columns - 1);
                int row = Math.clamp((int) (y[i] / height * rows), 0, rows - 1);
                square[i] = row * columns + column;
                next[i] = first[square[i]];
                first[square[i]] = i;
            }
            boolean[] used = new boolean[count];
            List<int[]> reacting = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int column = square[i] % columns;
                int row = square[i] / columns;
                for (int down = -1; down <= 1; down++) {
                    for (int right = -1; right <= 1; right++) {
                        int c = column + right;
                        int r = row + down;
                        if (c < 0 || r < 0 || c >= columns || r >= rows) {
                            continue;
                        }
                        for (int j = first[r * columns + c]; j >= 0; j = next[j]) {
                            if (j > i && !used[i] && !used[j] && bump(i, j)) {
                                used[i] = true;
                                used[j] = true;
                                reacting.add(new int[] {i, j});
                            }
                        }
                    }
                }
            }
            react(reacting);
        }

        /// If these two touch, they bounce, or they react. True if they react.
        private boolean bump(int i, int j) {
            double dx = x[j] - x[i];
            double dy = y[j] - y[i];
            double distance = Math.hypot(dx, dy);
            double touch = radius(i) + radius(j);
            if (distance >= touch || distance == 0) {
                return false;
            }
            double nx = dx / distance;
            double ny = dy / distance;
            double closing = (vx[i] - vx[j]) * nx + (vy[i] - vy[j]) * ny;
            if (closing > 0) {
                Reaction reaction = reaction(i, j);
                if (reaction != null && random.nextDouble() < reaction.chance().getAsDouble()) {
                    return true;
                }
                double mi = mass(i);
                double mj = mass(j);
                double push = 2 * closing / (1 / mi + 1 / mj);
                vx[i] -= push / mi * nx;
                vy[i] -= push / mi * ny;
                vx[j] += push / mj * nx;
                vy[j] += push / mj * ny;
            }
            // Apart, so that they don't stick: the light one moves most
            double overlap = touch - distance;
            double partI = mass(j) / (mass(i) + mass(j));
            x[i] -= nx * overlap * partI;
            y[i] -= ny * overlap * partI;
            x[j] += nx * overlap * (1 - partI);
            y[j] += ny * overlap * (1 - partI);
            return false;
        }

        private Reaction reaction(int i, int j) {
            String a = kindList.get(kind[i]).name();
            String b = kindList.get(kind[j]).name();
            for (Reaction reaction : reactions) {
                if (reaction.between(a, b)) {
                    return reaction;
                }
            }
            return null;
        }

        /// Every pair becomes one product in the middle of the two, with the momentum of the two together.
        private void react(List<int[]> pairs) {
            List<Integer> gone = new ArrayList<>();
            for (int[] pair : pairs) {
                int i = pair[0];
                int j = pair[1];
                double mi = mass(i);
                double mj = mass(j);
                int product = index(reaction(i, j).product());
                double m = kindList.get(product).mass();
                double px = (mi * x[i] + mj * x[j]) / (mi + mj);
                double py = (mi * y[i] + mj * y[j]) / (mi + mj);
                add(product, px, py, (mi * vx[i] + mj * vx[j]) / m, (mi * vy[i] + mj * vy[j]) / m);
                gone.add(i);
                gone.add(j);
            }
            // From the last to the first, so that removing one doesn't move another that still has to go
            gone.sort((one, other) -> other - one);
            gone.forEach(this::remove);
        }

        /// The distance from a place to the wall, and the closest place on the wall: {distance, x, y}.
        private static double[] distance(Wall wall, double px, double py) {
            double dx = wall.x2() - wall.x1();
            double dy = wall.y2() - wall.y1();
            double lengthSquared = dx * dx + dy * dy;
            double part = lengthSquared == 0 ? 0
                    : Math.clamp(((px - wall.x1()) * dx + (py - wall.y1()) * dy) / lengthSquared, 0, 1);
            double cx = wall.x1() + part * dx;
            double cy = wall.y1() + part * dy;
            return new double[] {Math.hypot(px - cx, py - cy), cx, cy};
        }

        /// How many particles of each kind there are now.
        int[] counts() {
            int[] counts = new int[kindList.size()];
            for (int i = 0; i < count; i++) {
                counts[kind[i]]++;
            }
            return counts;
        }

        /// The kinetic energy of all particles together, in joules: the sum of 1/2 · m · v².
        double energy() {
            double energy = 0;
            for (int i = 0; i < count; i++) {
                energy += mass(i) * (vx[i] * vx[i] + vy[i] * vy[i]) / 2;
            }
            return energy;
        }

        /// Keeps the counts for the small chart. When the list is full, it keeps every second point.
        private void remember() {
            if (!history.isEmpty() && seconds - history.getLast()[0] < historyStep) {
                return;
            }
            int[] counts = counts();
            double[] point = new double[counts.length + 1];
            point[0] = seconds;
            for (int i = 0; i < counts.length; i++) {
                point[i + 1] = counts[i];
            }
            history.add(point);
            if (history.size() > MOST_HISTORY) {
                for (int i = history.size() - 1; i > 0; i -= 2) {
                    history.remove(i);
                }
                historyStep = history.getLast()[0] / history.size();
            }
        }

        @Override
        public double end() {
            return duration;
        }

        @Override
        public void draw(Graphics2D g, int panelWidth, int panelHeight) {
            Stage.begin(g, panelWidth, panelHeight);
            Stage.header(g, Stage.clock(seconds), Stage.pace(pace()));

            int areaWidth = panelWidth - 2 * Stage.MARGIN - SIDE_WIDTH;
            int areaHeight = panelHeight - 60 - 40;
            double scale = Math.min(areaWidth / width, areaHeight / height);
            double left = Stage.MARGIN + (areaWidth - width * scale) / 2;
            double bottom = 60 + (areaHeight + height * scale) / 2;

            Rectangle2D box = new Rectangle2D.Double(left, bottom - height * scale, width * scale, height * scale);
            g.setColor(new Color(0xF7F7F7));
            g.fill(box);
            g.setColor(WALL);
            g.setStroke(new BasicStroke(2));
            g.draw(box);
            g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (Wall wall : walls) {
                g.draw(new Line2D.Double(left + wall.x1() * scale, bottom - wall.y1() * scale,
                        left + wall.x2() * scale, bottom - wall.y2() * scale));
            }
            for (int i = 0; i < count; i++) {
                double r = Math.max(2, radius(i) * scale);
                g.setColor(kindList.get(kind[i]).color());
                g.fill(new Ellipse2D.Double(left + x[i] * scale - r, bottom - y[i] * scale - r, 2 * r, 2 * r));
            }
            g.setColor(Color.GRAY);
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 13f));
            Stage.LengthScale side = Stage.LengthScale.of(Math.max(width, height));
            String size = side.text(width) + " × " + side.text(height);
            g.drawString(size, (float) left, (float) bottom + 20);

            drawSide(g, panelWidth - Stage.MARGIN - SIDE_WIDTH + 30, 70);
        }

        /// The legend with the counts, and the small chart of the counts if particles react.
        private void drawSide(Graphics2D g, int left, int top) {
            int[] counts = counts();
            List<String> names = new ArrayList<>();
            List<Color> colors = new ArrayList<>();
            for (int i = 0; i < kindList.size(); i++) {
                names.add(kindList.get(i).name() + ": " + counts[i]);
                colors.add(kindList.get(i).color());
            }
            int widest = 0;
            g.setFont(g.getFont().deriveFont(Font.BOLD, 15f));
            for (String name : names) {
                widest = Math.max(widest, g.getFontMetrics().stringWidth(name));
            }
            Stage.legend(g, left + 24 + widest, top, names, colors);
            if (reactions.isEmpty() || history.size() < 2) {
                return;
            }
            int chartTop = top + 22 * names.size() + 30;
            int chartWidth = SIDE_WIDTH - 50;
            int chartHeight = 160;
            double most = 1;
            for (double[] point : history) {
                for (int i = 1; i < point.length; i++) {
                    most = Math.max(most, point[i]);
                }
            }
            double last = Math.max(history.getLast()[0], 1e-300);
            g.setColor(new Color(0xE4E4E4));
            g.setStroke(new BasicStroke(1));
            g.drawRect(left, chartTop, chartWidth, chartHeight);
            for (int number = 0; number < kindList.size(); number++) {
                Path2D line = new Path2D.Double();
                for (int p = 0; p < history.size(); p++) {
                    double[] point = history.get(p);
                    double px = left + point[0] / last * chartWidth;
                    double py = chartTop + chartHeight - point[number + 1] / most * chartHeight;
                    if (p == 0) {
                        line.moveTo(px, py);
                    } else {
                        line.lineTo(px, py);
                    }
                }
                g.setColor(kindList.get(number).color());
                g.setStroke(new BasicStroke(2));
                g.draw(line);
            }
            g.setColor(Color.GRAY);
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 12f));
            g.drawString("Count over time", left, chartTop - 8);
            g.drawString(String.valueOf(Math.round(most)), left + chartWidth + 4, chartTop + 10);
            g.drawString("0", left + chartWidth + 4, chartTop + chartHeight);
        }
    }
}
