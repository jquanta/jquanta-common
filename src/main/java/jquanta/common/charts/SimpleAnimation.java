package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.swing.*;

/// Shows how things move, in three steps: create it, add points, show it. It works like [SimpleChart].
///
/// ```
/// SimpleAnimation animation = new SimpleAnimation("My animation");
/// animation.addPoint("Name of the ball", time, height);
/// animation.show();
/// ```
///
/// A second in your program takes a second on the screen. Every ball draws a thin line, with a mark at equal moments. So if
/// the marks are further apart, the ball goes faster.
///
/// With [#allowZoom()], you can look closer: zoom with the scroll wheel, and drag the picture with the mouse. With
/// [#setPicture(String, BufferedImage, Length)], a ball can look like a rocket, a car or a lander. With [#showStars()], it
/// happens in space or on the Moon, below a sky full of stars, and with [#showSky()] on the Earth, below a blue sky that
/// gets dark high up.
public final class SimpleAnimation {

    private static final int MARGIN = 70;
    private static final int BALL_RADIUS = 12;
    /// A picture is never narrower than this, so you can always see it.
    static final int LEAST_PICTURE_PIXELS = 64;
    private static final int MARK_RADIUS = 4;
    private static final int MOST_MARKS = 15;
    private static final int MOST_LINES = 8;
    private static final int PIXELS_PER_LINE = 25;
    /// A distance at the edge counts, also when the computer rounds it to just outside the edge.
    private static final double ROUNDING = 1e-6;
    /// Room for a distance below the ground, so that they do not overlap.
    private static final int PIXELS_PER_DISTANCE = 70;
    private static final int MILLISECONDS_PER_PICTURE = 16;
    private static final Color GROUND = new Color(0x5E9C5A);
    /// Below the stars, the ground is grey: there is no grass on the Moon.
    private static final Color MOON_GROUND = new Color(0xA9A9B0);
    private static final Color MOON_SURFACE = new Color(0x2B2B31);
    private static final Color NIGHT_LINE = new Color(0x262C40);
    /// Below the sky, the ground is sand and earth.
    private static final Color EARTH = new Color(0x8A7A5C);
    private static final Color HORIZON = new Color(0xC4DCF0);
    private static final Color BLUE_SKY = new Color(0x3F7FC8);
    /// How high the air gets thinner by a factor e, about 8 km on the Earth.
    static final double AIR_SCALE_HEIGHT = 8000;
    private static final Color SKY_LINE = new Color(255, 255, 255, 70);
    private static final Color SHADOW = new Color(0, 0, 0, 110);
    private static final DecimalFormat NUMBER =
            new DecimalFormat("0.######", DecimalFormatSymbols.getInstance(Locale.ENGLISH));

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final Map<String, List<Snapshot>> balls = new LinkedHashMap<>();
    private boolean sideways;
    private double pace = 1;
    private boolean zoomable;
    private Background background = Background.WHITE;
    final Starfield starfield = new Starfield();
    /// The pictures that balls show instead of a dot, by the second from which they show them.
    private final Map<String, TreeMap<Double, Picture>> pictures = new HashMap<>();
    /// How far you zoomed in and moved the picture.
    final PanZoom panZoom = new PanZoom();

    /// A new, empty animation. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    public SimpleAnimation(String title) {
        this.title = title;
    }

    /// Adds a moment to the ball with this name, for something that only goes up or down. The first time you use a name, a
    /// new ball is created. The balls are next to each other, so you can compare them.
    public void addPoint(String ballName, Duration time, Length height) {
        notShownYet();
        add(ballName, new Snapshot(time.si, 0, height.si), false);
    }

    /// Adds a moment to the ball with this name, for something that also goes sideways. A meter is equally long in both
    /// directions, so you see the real shape of its path.
    public void addPoint(String ballName, Duration time, Length distance, Length height) {
        notShownYet();
        add(ballName, new Snapshot(time.si, distance.si, height.si), true);
    }

    private void add(String ballName, Snapshot snapshot, boolean sideways) {
        if (!Double.isFinite(snapshot.seconds) || !Double.isFinite(snapshot.distance) || !Double.isFinite(snapshot.height)) {
            throw new IllegalArgumentException("The animation can't show " + ballName + " at " + NUMBER.format(snapshot.distance)
                    + " m, " + NUMBER.format(snapshot.height) + " m after " + NUMBER.format(snapshot.seconds)
                    + " s. Is there a division by 0 in your program?");
        }
        if (!balls.isEmpty() && this.sideways != sideways) {
            throw new IllegalArgumentException("Give all points of this animation a distance, or none of them.");
        }
        this.sideways = sideways;

        List<Snapshot> snapshots = balls.computeIfAbsent(ballName, name -> new ArrayList<>());
        if (!snapshots.isEmpty() && snapshot.seconds < snapshots.getLast().seconds) {
            throw new IllegalArgumentException("The time of " + ballName + " goes back from "
                    + NUMBER.format(snapshots.getLast().seconds) + " s to " + NUMBER.format(snapshot.seconds)
                    + " s. Does another ball have the same name?");
        }
        snapshots.add(snapshot);
    }

    /// Plays the animation faster or slower than in reality: 10 is ten times as fast, and 0.1 is ten times as slow.
    public void setPace(double pace) {
        notShownYet();
        if (!(pace > 0)) {
            throw new IllegalArgumentException("The pace must be more than 0, and not " + NUMBER.format(pace) + ".");
        }
        this.pace = pace;
    }

    /// Draws a picture instead of the ball, such as a rocket, a car or a lander. The ball is at the middle of the bottom of
    /// the picture, so a car stands on the ground. The picture has its real width, so it grows when you zoom in, but its
    /// longest side is never shorter than 64 pixels, so you can always see it. The line and the marks stay the same.
    ///
    /// ```
    /// animation.setPicture("rocket", ImageIO.read(new File("rocket.png")), new Length(3, Length.Unit.m));
    /// ```
    ///
    /// @param width how wide the thing in the picture really is
    /// @throws IllegalArgumentException if there is no picture, or the width is not more than 0
    public void setPicture(String ballName, BufferedImage picture, Length width) {
        notShownYet();
        addPicture(ballName, Double.NEGATIVE_INFINITY, picture, width, Length.ZERO);
    }

    /// Shows a picture from this time on, for example a lander without a flame when its engine stops. Before the first
    /// time that you give, the ball is a dot.
    ///
    /// @throws IllegalArgumentException if there is no picture, or the width is not more than 0
    public void setPicture(String ballName, Duration from, BufferedImage picture, Length width) {
        notShownYet();
        if (!Double.isFinite(from.si)) {
            throw new IllegalArgumentException("The picture of " + ballName + " can't start after " + from
                    + ". Is there a division by 0 in your program?");
        }
        addPicture(ballName, from.si, picture, width, Length.ZERO);
    }

    /// Shows a picture from this time on, that reaches below the ball, such as a rocket with a flame below its engines. The
    /// ball is then at the bottom of the rocket, and not at the end of the flame.
    ///
    /// @param below how far the picture reaches below the ball, really, so in the same scale as the width
    /// @throws IllegalArgumentException if there is no picture, the width is not more than 0, or below is less than 0
    public void setPicture(String ballName, Duration from, BufferedImage picture, Length width, Length below) {
        notShownYet();
        if (!Double.isFinite(from.si)) {
            throw new IllegalArgumentException("The picture of " + ballName + " can't start after " + from
                    + ". Is there a division by 0 in your program?");
        }
        addPicture(ballName, from.si, picture, width, below);
    }

    private void addPicture(String ballName, double from, BufferedImage picture, Length width, Length below) {
        if (picture == null) {
            throw new IllegalArgumentException("There is no picture for " + ballName
                    + ". If you read it from a file, is it a PNG, JPEG or GIF file?");
        }
        if (!width.gt0()) {
            throw new IllegalArgumentException("The width of the picture of " + ballName + " must be more than 0, and not "
                    + width + ".");
        }
        if (!(below.si >= 0) || !Double.isFinite(below.si)) {
            throw new IllegalArgumentException("The picture of " + ballName + " can reach 0 m or more below the ball, and not "
                    + below + ".");
        }
        pictures.computeIfAbsent(ballName, name -> new TreeMap<>()).put(from, new Picture(picture, width.si, below.si));
    }

    /// The picture that a ball shows at this time, or null for a dot.
    Picture pictureAt(String ballName, double seconds) {
        TreeMap<Double, Picture> times = pictures.get(ballName);
        Map.Entry<Double, Picture> now = times == null ? null : times.floorEntry(seconds);
        return now == null ? null : now.getValue();
    }

    /// Lets you zoom in and out with the scroll wheel, toward the mouse, and move the picture if you drag it. The keys +, - and
    /// 0, the arrow keys and the buttons below the picture do the same. Without this, the picture stays as it is, so that you
    /// can't lose the balls.
    public void allowZoom() {
        notShownYet();
        zoomable = true;
    }

    /// Shows a sky full of stars behind the balls, with grey ground below them, as on the Moon. The text and the lines are
    /// light then, and the balls a little lighter too. Without this, the background is white. The stars are so far away that
    /// they stand still, also when you zoom in or move the picture.
    ///
    /// This replaces [#showSky()], if you called that before.
    public void showStars() {
        notShownYet();
        background = Background.STARS;
    }

    /// Shows the sky of the Earth behind the balls, with sand and earth below the ground. Near the ground, the sky is light
    /// blue. Higher up, the air gets thinner, so the sky gets darker blue, and from about 30 km it is black, with stars. The
    /// sky moves with the picture when you zoom in, because it belongs to a height. Without this, the background is white.
    ///
    /// This replaces [#showStars()], if you called that before.
    public void showSky() {
        notShownYet();
        background = Background.SKY;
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
        if (balls.isEmpty()) {
            throw new IllegalStateException("There is nothing to show yet. First add points to the animation.");
        }
        for (String name : pictures.keySet()) {
            if (!balls.containsKey(name)) {
                throw new IllegalStateException("There is a picture for " + name + ", but no ball with that name. "
                        + "Is it the same name as in addPoint?");
            }
        }
        shown = true;
        SwingUtilities.invokeLater(() -> {
            Player player = new Player();
            Windows.open(title, inside(player), 1024, 768);
            player.play();
        });
    }

    /// What the window shows: the animation, with a button below it to play it again.
    JPanel inside(Player player) {
        JButton again = new JButton("Again");
        again.addActionListener(click -> player.play());
        JPanel buttons = new JPanel();
        if (background == Background.STARS) {
            buttons.setBackground(PlanetaryAnimation.SPACE);
        }
        buttons.add(again);
        if (zoomable) {
            panZoom.listenTo(player);
            PanZoom.buttons(player, panZoom).forEach(buttons::add);
        }

        JPanel inside = new JPanel(new BorderLayout());
        inside.add(player);
        inside.add(buttons, BorderLayout.SOUTH);
        return inside;
    }

    /// When the last ball stops.
    double end() {
        return balls.values().stream().mapToDouble(snapshots -> snapshots.getLast().seconds).max().orElse(0);
    }

    /// Which moment of the animation to show, if it has been playing for so many nanoseconds.
    double secondsAfter(long nanoseconds) {
        return Math.min(end(), nanoseconds / 1e9 * pace);
    }

    /// Where a ball is at this time, in meters. Between two points, it goes in a straight line from one to the other.
    Point2D positionAt(String ballName, double seconds) {
        List<Snapshot> snapshots = balls.get(ballName);
        Snapshot before = snapshots.getFirst();
        for (Snapshot snapshot : snapshots) {
            if (snapshot.seconds > seconds) {
                double part = Math.max(0, (seconds - before.seconds) / (snapshot.seconds - before.seconds));
                return snapshot == before ? before.position() : new Point2D.Double(
                        before.distance + part * (snapshot.distance - before.distance),
                        before.height + part * (snapshot.height - before.height));
            }
            before = snapshot;
        }
        return before.position();
    }

    /// Something that stands still, such as a tower, needs no marks and leaves no trail.
    private boolean moves(String ballName) {
        List<Snapshot> snapshots = balls.get(ballName);
        return snapshots.stream().anyMatch(snapshot -> !snapshot.position().equals(snapshots.getFirst().position()));
    }

    /// Draws one moment of the animation.
    void draw(Graphics2D g, int width, int height, double seconds) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        View view = new View(width, height);
        switch (background) {
            case STARS -> {
                g.drawImage(starfield.image(width, height), 0, 0, null);
                double ground = Math.max(0, view.y(0));
                if (ground < height) {
                    g.setColor(MOON_SURFACE);
                    g.fill(new Rectangle2D.Double(0, ground, width, height - ground));
                }
            }
            case SKY -> drawSky(g, view);
            case WHITE -> {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, width, height);
            }
        }
        drawLines(g, view);

        double markStep = niceStep(end(), MOST_MARKS);
        g.setColor(background == Background.WHITE ? Color.DARK_GRAY : PlanetaryAnimation.TEXT);
        g.setFont(g.getFont().deriveFont(Font.BOLD, 22f));
        write(g, clock(seconds), MARGIN, 36);
        int clockWidth = g.getFontMetrics().stringWidth(clock(end()));
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 14f));
        if (markStep > 0) {
            write(g, "A mark every " + NUMBER.format(markStep) + " s" + describePace(), MARGIN + clockWidth + 30, 35);
        }

        int number = 0;
        for (String name : balls.keySet()) {
            Color color = ballColor(number);
            boolean moves = moves(name);
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 120));
            g.setStroke(new BasicStroke(1.5f));
            if (moves) {
                g.draw(trail(view, number, name, seconds));
            }

            g.setColor(color);
            g.setStroke(new BasicStroke(2));
            double last = Math.min(seconds, balls.get(name).getLast().seconds);
            for (int i = 0; markStep > 0 && moves && i * markStep <= last; i++) {
                g.draw(circle(view.pixel(number, positionAt(name, i * markStep)), MARK_RADIUS));
            }
            Point2D now = view.pixel(number, positionAt(name, seconds));
            Picture picture = pictureAt(name, seconds);
            if (picture == null) {
                g.fill(circle(now, BALL_RADIUS));
            } else {
                drawPicture(g, view, picture, now);
            }
            drawName(g, view, number, name);
            number++;
        }
    }

    /// The color of a ball: lighter below the stars or the sky, so you see it well on a dark or blue background.
    Color ballColor(int number) {
        Color color = SimpleChart.COLORS[number % SimpleChart.COLORS.length];
        return background == Background.WHITE ? color : mix(color, Color.WHITE, 0.4);
    }

    /// Text, with a soft shadow on the sky, so you can read it on light blue and on black.
    private void write(Graphics2D g, String text, float x, float y) {
        if (background == Background.SKY) {
            Color color = g.getColor();
            g.setColor(SHADOW);
            g.drawString(text, x + 1, y + 1);
            g.setColor(color);
        }
        g.drawString(text, x, y);
    }

    /// One line of pixels at a time, from the color of the sky at its height.
    private void drawSky(Graphics2D g, View view) {
        g.drawImage(starfield.image(view.width, view.height), 0, 0, null);
        for (int y = 0; y < view.height; y++) {
            g.setColor(skyColor(view.metersAtY(y + 0.5)));
            g.fillRect(0, y, view.width, 1);
        }
    }

    /// The color of the sky at this height, over the stars. Where it is not quite dark yet, you see only the brightest stars.
    static Color skyColor(double meters) {
        if (meters < 0) {
            return EARTH;
        }
        double air = Math.exp(-meters / AIR_SCALE_HEIGHT);
        Color blue = mix(BLUE_SKY, HORIZON, Math.pow(air, 4));
        Color sky = mix(PlanetaryAnimation.SPACE, blue, Math.sqrt(air));
        int alpha = (int) Math.round(255 * Math.min(1, 3 * Math.sqrt(air)));
        return new Color(sky.getRed(), sky.getGreen(), sky.getBlue(), alpha);
    }

    private static Color mix(Color color, Color other, double part) {
        return new Color((int) Math.round(color.getRed() + part * (other.getRed() - color.getRed())),
                (int) Math.round(color.getGreen() + part * (other.getGreen() - color.getGreen())),
                (int) Math.round(color.getBlue() + part * (other.getBlue() - color.getBlue())));
    }

    /// With the middle of its bottom at this place, or lower if it reaches below the ball, in its real width, or large
    /// enough to see.
    private void drawPicture(Graphics2D g, View view, Picture picture, Point2D place) {
        double width = pictureWidth(view, picture);
        double scale = width / picture.image.getWidth();
        double below = picture.below / picture.width * width;
        Graphics2D copy = (Graphics2D) g.create();
        copy.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        copy.drawImage(picture.image, new AffineTransform(scale, 0, 0, scale, place.getX() - width / 2,
                place.getY() + below - scale * picture.image.getHeight()), null);
        copy.dispose();
    }

    /// How many pixels wide a picture is: its real width, but with its longest side at least 64 pixels.
    double pictureWidth(View view, Picture picture) {
        double longest = Math.max(picture.image.getWidth(), picture.image.getHeight());
        return Math.max(LEAST_PICTURE_PIXELS * picture.image.getWidth() / longest,
                picture.width * view.pixelsPerMeter * panZoom.zoom());
    }

    private static String clock(double seconds) {
        return String.format(Locale.ENGLISH, "%.2f s", seconds);
    }

    private String describePace() {
        if (pace == 1) {
            return "";
        }
        return pace > 1 ? ", " + NUMBER.format(pace) + " times as fast" : ", " + NUMBER.format(1 / pace) + " times as slow";
    }

    /// The way that a ball has gone until now.
    private Shape trail(View view, int number, String name, double seconds) {
        Path2D trail = new Path2D.Double();
        Point2D start = view.pixel(number, balls.get(name).getFirst().position());
        trail.moveTo(start.getX(), start.getY());
        for (Snapshot snapshot : balls.get(name)) {
            if (snapshot.seconds > seconds) {
                break;
            }
            Point2D place = view.pixel(number, snapshot.position());
            trail.lineTo(place.getX(), place.getY());
        }
        Point2D now = view.pixel(number, positionAt(name, seconds));
        trail.lineTo(now.getX(), now.getY());
        return trail;
    }

    /// Below its own column, or in a list in the corner if the balls also go sideways.
    private void drawName(Graphics2D g, View view, int number, String name) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, 16f));
        int textWidth = g.getFontMetrics().stringWidth(name);
        if (sideways) {
            write(g, name, view.width - MARGIN - textWidth, 36 + 22 * number);
        } else {
            write(g, name, (float) view.pixel(number, new Point2D.Double()).getX() - textWidth / 2f, view.height - 22);
        }
    }

    /// A line with a number for every few meters or kilometers, and a green one for the ground, or a grey one below the
    /// stars.
    private void drawLines(Graphics2D g, View view) {
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 13f));
        // Without zoom, only the heights that the balls reach; with zoom, all the heights that you see
        boolean zoomed = !panZoom.isReset();
        double bottom = zoomed ? view.metersAtY(view.height - MARGIN) : view.bottom;
        double top = zoomed ? view.metersAtY(MARGIN) : view.top;
        int lines = Math.clamp(Math.round((top - bottom) * view.pixelsPerMeter * panZoom.zoom() / PIXELS_PER_LINE), 1,
                MOST_LINES);
        double step = niceStep(top - bottom, lines);
        for (long i = Math.round(Math.ceil(bottom / step)); i * step <= top; i++) {
            double y = view.y(i * step);
            g.setColor(switch (background) {
                case STARS -> i == 0 ? MOON_GROUND : NIGHT_LINE;
                case SKY -> i == 0 ? GROUND : SKY_LINE;
                case WHITE -> i == 0 ? GROUND : new Color(0xE4E4E4);
            });
            g.setStroke(new BasicStroke(i == 0 ? 3 : 1));
            g.draw(new Line2D.Double(MARGIN, y, view.width - MARGIN, y));
            g.setColor(switch (background) {
                case STARS -> PlanetaryAnimation.SOFT_TEXT;
                case SKY -> PlanetaryAnimation.TEXT;
                case WHITE -> Color.GRAY;
            });
            String label = length(i * step, step);
            write(g, label, MARGIN - 8 - g.getFontMetrics().stringWidth(label), (float) y + 5);
        }
        double left = view.metersAtX(MARGIN);
        double right = view.metersAtX(view.width - MARGIN);
        int distances = Math.clamp((view.width - 2 * MARGIN) / PIXELS_PER_DISTANCE, 1, MOST_LINES);
        step = view.right > view.left ? niceStep(right - left, distances) : 0;
        // If everything goes straight up, there is no distance to show
        if (sideways && step > 0) {
            for (long i = Math.round(Math.ceil(left / step - ROUNDING)); i <= right / step + ROUNDING; i++) {
                String label = length(i * step, step);
                write(g, label, (float) view.x(i * step) - g.getFontMetrics().stringWidth(label) / 2f,
                        view.height - MARGIN + 24);
            }
        }
        g.setStroke(new BasicStroke(2));
    }

    /// In kilometers if the lines are a kilometer or more apart, and else in meters.
    static String length(double meters, double step) {
        return step >= 1000 ? NUMBER.format(meters / 1000) + " km" : NUMBER.format(meters) + " m";
    }

    private static Shape circle(Point2D middle, int radius) {
        return new Ellipse2D.Double(middle.getX() - radius, middle.getY() - radius, 2 * radius, 2 * radius);
    }

    /// The smallest step such as 1, 2, 5, 10, 20 or 0.5 that divides this range in at most so many parts.
    static double niceStep(double range, int mostParts) {
        if (range <= 0) {
            return 0;
        }
        double power = Math.pow(10, Math.floor(Math.log10(range / mostParts)));
        for (double step : new double[] {1, 2, 5}) {
            if (range / (step * power) <= mostParts) {
                return step * power;
            }
        }
        return 10 * power;
    }

    /// What a ball looks like, how wide that really is in meters, and how far it reaches below the ball.
    record Picture(BufferedImage image, double width, double below) {
    }

    /// What is behind the balls.
    private enum Background {
        WHITE, STARS, SKY
    }

    /// Where a ball is at one moment, in seconds and meters.
    private record Snapshot(double seconds, double distance, double height) {

        Point2D position() {
            return new Point2D.Double(distance, height);
        }
    }

    /// Translates meters to places on the screen. The ground is always visible, and a meter is as long sideways as up. A
    /// flight that is higher than wide is in the middle.
    class View {

        private final int width;
        private final int height;
        private double left = 0;
        private double right = 0;
        private double bottom = 0;
        private double top = 0;
        private final double pixelsPerMeter;
        /// The pixel of the point that is most to the left, without zooming.
        private final double start;

        View(int width, int height) {
            this.width = width;
            this.height = height;
            for (List<Snapshot> snapshots : balls.values()) {
                for (Snapshot snapshot : snapshots) {
                    left = Math.min(left, snapshot.distance);
                    right = Math.max(right, snapshot.distance);
                    bottom = Math.min(bottom, snapshot.height);
                    top = Math.max(top, snapshot.height);
                }
            }
            if (top == bottom) {
                top = bottom + Math.max(1, (right - left) / 10);
            }
            double vertical = (height - 2 * MARGIN) / (top - bottom);
            pixelsPerMeter = right > left ? Math.min(vertical, (width - 2 * MARGIN) / (right - left)) : vertical;
            start = (width - (right - left) * pixelsPerMeter) / 2;
        }

        double x(double distance) {
            return panZoom.x(start + (distance - left) * pixelsPerMeter);
        }

        double y(double meters) {
            return panZoom.y(height - MARGIN - (meters - bottom) * pixelsPerMeter);
        }

        /// The other way around: the distance at this pixel.
        double metersAtX(double x) {
            return left + (panZoom.unzoomedX(x) - start) / pixelsPerMeter;
        }

        /// The height at this pixel.
        double metersAtY(double y) {
            return bottom + (height - MARGIN - panZoom.unzoomedY(y)) / pixelsPerMeter;
        }

        /// Balls that only go up and down each have their own column.
        Point2D pixel(int number, Point2D position) {
            double column = panZoom.x(MARGIN + (width - 2.0 * MARGIN) * (number + 1) / (balls.size() + 1));
            return new Point2D.Double(sideways ? x(position.getX()) : column, y(position.getY()));
        }
    }

    /// Shows the moment that belongs to the time on a real clock, so a slow computer doesn't make the ball fall slower.
    class Player extends JPanel {

        final Timer timer = new Timer(MILLISECONDS_PER_PICTURE, tick -> next(System.nanoTime()));
        long start;
        double seconds;

        void play() {
            start = System.nanoTime();
            timer.start();
        }

        /// Goes to the moment that belongs to this time on the clock of the computer, in nanoseconds.
        void next(long now) {
            seconds = secondsAfter(now - start);
            if (seconds == end()) {
                timer.stop();
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            draw((Graphics2D) g.create(), getWidth(), getHeight(), seconds);
        }

        /// The window closes, so stop. Otherwise the program would keep going.
        @Override
        public void removeNotify() {
            timer.stop();
            super.removeNotify();
        }
    }
}
