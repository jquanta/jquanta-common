package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import javax.swing.*;

/// Shows how stars, planets, moons and satellites move. It works like [SimpleAnimation]: create it, add points, show it.
///
/// ```
/// PlanetaryAnimation animation = new PlanetaryAnimation("My animation");
/// animation.addPoint("Earth", Duration.ZERO, Length.ZERO, Length.ZERO);
/// animation.setRadius("Earth", SolarSystem.EARTH.radius());
/// animation.addPoint("Satellite", time, x, y);
/// animation.show();
/// ```
///
/// There is no ground and no up or down here. The clock and the scale choose their own units, from meters to the distance between
/// the Earth and the Sun. You can zoom in on the inner planets, or on a moon. [#noZoom()] turns that off.
public final class PlanetaryAnimation {

    static final Color SPACE = new Color(0x0B0E1A);
    static final Color TEXT = new Color(0xE6E9F2);
    static final Color SOFT_TEXT = new Color(0x9AA3B8);
    private static final Color GRID = new Color(0x262C40);
    static final Color[] COLORS = {new Color(0x5AA9F5), new Color(0xFF8A5C), new Color(0xFFD866),
            new Color(0x7EE0A8), new Color(0xF58AC0), new Color(0xB79CFF)};
    static final int DOT_RADIUS = 7;
    private static final int SKY_STARS = 170;
    /// With [#showStars()], one star for every so many pixels, so a larger window has more stars and not larger gaps.
    private static final int PIXELS_PER_STAR = 1000;
    /// And one speck of the Milky Way for every so many pixels.
    private static final int PIXELS_PER_SPECK = 60;
    /// Most stars are white or a little yellow; a few are blue, orange or red, as on a dark night.
    private static final Color[] STAR_COLORS = {new Color(0xF8F7FF), new Color(0xF8F7FF), new Color(0xFFF4EA),
            new Color(0xFFF4EA), new Color(0xCAD7FF), new Color(0x9BB0FF), new Color(0xFFD2A1), new Color(0xFFB070)};
    static final int MARGIN = 32;
    private static final int TAIL_PIECES = 90;
    private static final int STEPS_PER_PIECE = 20;
    private static final int MOST_GRID_LINES = 12;
    static final int MILLISECONDS_PER_PICTURE = 16;
    static final DecimalFormat NUMBER =
            new DecimalFormat("#,##0.######", DecimalFormatSymbols.getInstance(Locale.ENGLISH));

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final Map<String, List<Snapshot>> bodies = new LinkedHashMap<>();
    private final Map<String, Double> radii = new HashMap<>();
    private final Map<String, Color> colors = new HashMap<>();
    private final Map<String, Double> tails = new HashMap<>();
    private double playingSeconds = 20;
    private double tailSeconds = Double.POSITIVE_INFINITY;
    private boolean axes;
    private boolean following;
    private boolean squeezed;
    private boolean repeating;
    private boolean stars;
    /// The starry sky of the last picture, so it is drawn only once, and again only if the window gets another size.
    private BufferedImage starfield;
    private LocalDate startDate;
    private Camera camera;
    private boolean zoomable = true;
    /// How far you zoomed in and moved the picture, on top of the camera.
    final PanZoom panZoom = new PanZoom();

    /// A new, empty animation. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    public PlanetaryAnimation(String title) {
        this.title = title;
    }

    /// Adds a moment to the body with this name. The first time you use a name, a new body is created. A body with only one point
    /// stands still. The animation starts at time 0. Points before that only give the body a tail at the start.
    public void addPoint(String bodyName, Duration time, Length x, Length y) {
        notShownYet();
        if (!Double.isFinite(time.si) || !Double.isFinite(x.si) || !Double.isFinite(y.si)) {
            throw new IllegalArgumentException("The animation can't show " + bodyName + " at " + x + ", " + y + " after " + time
                    + ". Is there a division by 0 in your program?");
        }
        List<Snapshot> snapshots = bodies.computeIfAbsent(bodyName, name -> new ArrayList<>());
        if (!snapshots.isEmpty() && time.si < snapshots.getLast().seconds) {
            throw new IllegalArgumentException("The time of " + bodyName + " goes back from "
                    + NUMBER.format(snapshots.getLast().seconds) + " s to " + NUMBER.format(time.si)
                    + " s. Does another body have the same name?");
        }
        snapshots.add(new Snapshot(time.si, x.si, y.si));
        colors.putIfAbsent(bodyName, COLORS[(bodies.size() - 1) % COLORS.length]);
        camera = null;
    }

    /// Draws a body in this color. Without this, it gets one that the others don't have yet.
    public void setColor(String bodyName, Color color) {
        notShownYet();
        colors.put(bodyName, color);
    }

    /// Draws a body in its real size. Without this, or if it would be too small to see, it is a dot.
    public void setRadius(String bodyName, Length radius) {
        notShownYet();
        if (!radius.gt0()) {
            throw new IllegalArgumentException("The radius of " + bodyName + " must be more than 0, and not " + radius + ".");
        }
        radii.put(bodyName, radius.si);
        camera = null;
    }

    /// How long you want to look at the whole animation. Without this, it takes 20 seconds.
    public void setPlayingTime(Duration playingTime) {
        notShownYet();
        if (!playingTime.gt0()) {
            throw new IllegalArgumentException("The playing time must be more than 0, and not " + playingTime + ".");
        }
        playingSeconds = playingTime.si;
    }

    /// Shows only the last part of the way that a body has gone, for example the last 100 days.
    public void setTail(Duration tail) {
        notShownYet();
        if (!tail.gt0()) {
            throw new IllegalArgumentException("The tail must be more than 0, and not " + tail + ".");
        }
        tailSeconds = tail.si;
    }

    /// Does the same for one body. With the time of one round, you see the whole orbit of a planet.
    public void setTail(String bodyName, Duration tail) {
        notShownYet();
        if (!tail.gt0()) {
            throw new IllegalArgumentException("The tail of " + bodyName + " must be more than 0, and not " + tail + ".");
        }
        tails.put(bodyName, tail.si);
    }

    /// Shows lines with the distance to the middle. Normally, there is only a small scale in the corner.
    public void showAxes() {
        notShownYet();
        axes = true;
        checkDistances();
    }

    /// Draws everything closer to the point (0, 0), and what is far away the most. Something that is 4 times as far, looks only 2
    /// times as far. So you can see all planets at once, but the distances and the sizes are not real anymore.
    public void squeezeDistances() {
        notShownYet();
        squeezed = true;
        camera = null;
        checkDistances();
    }

    private void checkDistances() {
        if (axes && squeezed) {
            throw new IllegalStateException("The axes show real distances, so you can't squeeze the distances as well.");
        }
    }

    /// Shows a date instead of a clock. The animation starts at the beginning of this day.
    public void setStartDate(LocalDate date) {
        notShownYet();
        startDate = date;
    }

    /// Starts again at the end, until you close the window.
    public void repeat() {
        notShownYet();
        repeating = true;
    }

    /// Shows a sky full of stars behind the bodies: many faint ones and a few bright ones, white, blue, yellow and red ones,
    /// and the band of the Milky Way. Without this, there are only a few faint stars. The stars are so far away that they
    /// stand still, also when you zoom in or move the picture.
    public void showStars() {
        notShownYet();
        stars = true;
    }

    /// Zooms in and out, so you see where the bodies are now. Normally, you see everywhere that they will go.
    public void followBodies() {
        notShownYet();
        following = true;
        camera = null;
    }

    /// Always shows what the animation chooses. Without this, you can zoom in and out with the scroll wheel, toward the
    /// mouse, and move the picture if you drag it. The keys +, - and 0, the arrow keys and the buttons below the picture do
    /// the same.
    ///
    /// The animation still chooses what you see, also with [#followBodies()]. Your zoom comes on top of that, and Reset
    /// goes back to it. The scale in the corner shows the real distance, also after you zoom. If the distances are
    /// squeezed, it still says that they are not real.
    public void noZoom() {
        notShownYet();
        zoomable = false;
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
        if (bodies.isEmpty()) {
            throw new IllegalStateException("There is nothing to show yet. First add points to the animation.");
        }
        shown = true;
        SwingUtilities.invokeLater(() -> {
            Player player = new Player();
            Windows.open(title, inside(player), 1200, 800);
            player.play();
        });
    }

    /// What the window shows: the animation, with a button below it to play it again.
    JPanel inside(Player player) {
        JButton again = new JButton("Again");
        again.addActionListener(click -> player.play());
        JPanel buttons = new JPanel();
        buttons.setBackground(SPACE);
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

    /// When the last body stops.
    double end() {
        return bodies.values().stream().mapToDouble(snapshots -> snapshots.getLast().seconds).max().orElse(0);
    }

    /// Which moment of the animation to show, if it has been playing for so many nanoseconds.
    double secondsAfter(long nanoseconds) {
        double part = nanoseconds / 1e9 / playingSeconds;
        return (repeating ? part % 1 : Math.min(1, part)) * end();
    }

    /// Where a body is at this time, in meters. Between two points, it goes in a straight line from one to the other.
    Point2D positionAt(String bodyName, double seconds) {
        List<Snapshot> snapshots = bodies.get(bodyName);
        if (seconds <= snapshots.getFirst().seconds) {
            return snapshots.getFirst().position();
        }
        if (seconds >= snapshots.getLast().seconds) {
            return snapshots.getLast().position();
        }
        // The body is between these two. Look in the middle, and forget the half where it is not
        int before = 0;
        int after = snapshots.size() - 1;
        while (after - before > 1) {
            int middle = (before + after) / 2;
            if (snapshots.get(middle).seconds <= seconds) {
                before = middle;
            } else {
                after = middle;
            }
        }
        Snapshot from = snapshots.get(before);
        Snapshot to = snapshots.get(after);
        double part = (seconds - from.seconds) / (to.seconds - from.seconds);
        return new Point2D.Double(from.x + part * (to.x - from.x), from.y + part * (to.y - from.y));
    }

    /// Where to draw a body: in its real place, or closer to the middle.
    Point2D placeAt(String bodyName, double seconds) {
        return place(positionAt(bodyName, seconds));
    }

    /// In meters. If the distances are not real, the size isn't either, and then everything is a dot.
    private double realRadius(String bodyName) {
        return squeezed ? 0 : radii.getOrDefault(bodyName, 0.0);
    }

    private Point2D place(Point2D position) {
        double distance = Math.hypot(position.getX(), position.getY());
        if (!squeezed || distance == 0) {
            return position;
        }
        double part = 1 / Math.sqrt(distance);
        return new Point2D.Double(position.getX() * part, position.getY() * part);
    }

    /// Draws one moment of the animation.
    void draw(Graphics2D g, int width, int height, double seconds) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        if (stars) {
            g.drawImage(starfield(width, height), 0, 0, null);
        } else {
            drawSky(g, width, height);
        }

        View view = new View(width, height, seconds);
        if (axes) {
            drawGrid(g, view);
        }
        for (String name : bodies.keySet()) {
            drawTail(g, view, name, colors.get(name), seconds);
        }
        for (String name : bodies.keySet()) {
            drawBody(g, view.pixel(placeAt(name, seconds)), view.radius(name), colors.get(name));
        }
        drawNames(g, width, bodies.keySet().stream()
                .map(name -> new Spot(name, colors.get(name), view.pixel(placeAt(name, seconds)), view.radius(name))).toList());
        double perSecond = end() / playingSeconds;
        drawClock(g, startDate == null ? Clock.bestFor(end()).text(seconds) : dateText(seconds, perSecond), perSecond);
        if (squeezed) {
            g.setColor(SOFT_TEXT);
            g.setFont(font(Font.PLAIN, 14));
            g.drawString("The distances are not real", MARGIN, height - MARGIN);
        } else {
            drawScale(g, width, height, view.pixelsPerMeter);
        }
    }

    /// The same stars every time, so they stand still.
    static void drawSky(Graphics2D g, int width, int height) {
        g.setColor(SPACE);
        g.fillRect(0, 0, width, height);
        Random random = new Random(1586);
        for (int i = 0; i < SKY_STARS; i++) {
            int light = 45 + random.nextInt(90);
            double size = 0.8 + random.nextDouble();
            g.setColor(new Color(light, light, light + 20));
            g.fill(new Ellipse2D.Double(random.nextDouble() * width, random.nextDouble() * height, size, size));
        }
    }

    /// The sky full of stars for a window of this size, the same as for the last picture if the size is the same.
    BufferedImage starfield(int width, int height) {
        if (starfield == null || starfield.getWidth() != width || starfield.getHeight() != height) {
            starfield = drawStarfield(Math.max(1, width), Math.max(1, height));
        }
        return starfield;
    }

    /// The same stars every time: a faint band of the Milky Way from the bottom left to the top right, and stars, more of
    /// them in the band.
    static BufferedImage drawStarfield(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(SPACE);
        g.fillRect(0, 0, width, height);
        Random random = new Random(1969);
        Band band = new Band(width, height);
        // The Milky Way: so many stars so far away that you only see a soft light
        for (int i = 0; i < width * height / PIXELS_PER_SPECK; i++) {
            Point2D speck = band.somewhere(random);
            g.setColor(new Color(190, 200, 255, 12 + random.nextInt(30)));
            g.fill(new Rectangle2D.Double(speck.getX(), speck.getY(), 1.2, 1.2));
        }
        for (int i = 0; i < width * height / PIXELS_PER_STAR; i++) {
            Point2D star = random.nextDouble() < 0.4 ? band.somewhere(random)
                    : new Point2D.Double(random.nextDouble() * width, random.nextDouble() * height);
            // Most stars are faint, and only a few are bright
            double brightness = Math.pow(random.nextDouble(), 4);
            Color color = STAR_COLORS[random.nextInt(STAR_COLORS.length)];
            double size = 0.7 + 2.2 * brightness;
            // Only the brightest stars shine a little, and less than the bodies, so you don't take them for planets
            if (brightness > 0.93) {
                float glow = (float) (2.5 * size);
                g.setPaint(new RadialGradientPaint(star, glow, new float[] {0, 1}, new Color[] {
                        new Color(color.getRed(), color.getGreen(), color.getBlue(), 55),
                        new Color(color.getRed(), color.getGreen(), color.getBlue(), 0)}));
                g.fill(new Ellipse2D.Double(star.getX() - glow, star.getY() - glow, 2 * glow, 2 * glow));
            }
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (70 + 185 * brightness)));
            g.fill(new Ellipse2D.Double(star.getX() - size / 2, star.getY() - size / 2, size, size));
        }
        g.dispose();
        return image;
    }

    /// The band of the Milky Way, slanting across the window.
    private record Band(double middleX, double middleY, double length, double thickness) {

        private static final double ANGLE = Math.toRadians(-28);

        Band(int width, int height) {
            this(width / 2.0, height / 2.0, Math.hypot(width, height), 0.08 * Math.hypot(width, height));
        }

        /// A place in the band: anywhere along it, and mostly near its middle line.
        Point2D somewhere(Random random) {
            double along = (random.nextDouble() - 0.5) * length;
            double across = random.nextGaussian() * thickness;
            return new Point2D.Double(middleX + along * Math.cos(ANGLE) - across * Math.sin(ANGLE),
                    middleY + along * Math.sin(ANGLE) + across * Math.cos(ANGLE));
        }
    }

    private static void drawGrid(Graphics2D g, View view) {
        Distance unit = Distance.bestFor(view.width / view.pixelsPerMeter);
        double step = SimpleAnimation.niceStep(view.width / view.pixelsPerMeter / unit.meters, MOST_GRID_LINES) * unit.meters;
        g.setFont(font(Font.PLAIN, 12));
        g.setStroke(new BasicStroke(1));
        for (long i = (long) Math.ceil(view.left() / step); i * step <= view.right(); i++) {
            double x = view.x(i * step);
            g.setColor(GRID);
            g.draw(new Line2D.Double(x, 0, x, view.height));
            String number = NUMBER.format(i * step / unit.meters);
            if (x + 4 + g.getFontMetrics().stringWidth(number) < view.width) {
                g.setColor(SOFT_TEXT);
                g.drawString(number, (float) x + 4, view.height - 8);
            }
        }
        for (long i = (long) Math.ceil(view.bottom() / step); i * step <= view.top(); i++) {
            double y = view.y(i * step);
            g.setColor(GRID);
            g.draw(new Line2D.Double(0, y, view.width, y));
            g.setColor(SOFT_TEXT);
            g.drawString(NUMBER.format(i * step / unit.meters), 6, (float) y - 4);
        }
    }

    /// In pieces, from old to new. An old piece is thinner, and almost as dark as space.
    private void drawTail(Graphics2D g, View view, String name, Color color, double seconds) {
        double tail = tails.getOrDefault(name, tailSeconds);
        double first = bodies.get(name).getFirst().seconds;
        double start = Math.max(first, seconds - tail);
        double stop = Math.min(bodies.get(name).getLast().seconds, seconds);
        double length = Math.min(tail, end() - first);
        for (int piece = 0; piece < TAIL_PIECES; piece++) {
            double from = Math.max(start, seconds - length * (TAIL_PIECES - piece) / TAIL_PIECES);
            double to = Math.min(stop, seconds - length * (TAIL_PIECES - piece - 1) / TAIL_PIECES);
            if (from >= to) {
                continue;
            }
            Path2D path = new Path2D.Double();
            for (int i = 0; i <= STEPS_PER_PIECE; i++) {
                Point2D place = view.pixel(placeAt(name, from + (to - from) * i / STEPS_PER_PIECE));
                if (i == 0) {
                    path.moveTo(place.getX(), place.getY());
                } else {
                    path.lineTo(place.getX(), place.getY());
                }
            }
            double young = (piece + 1.0) / TAIL_PIECES;
            // If you want to see the whole way, the oldest part stays visible
            double oldest = Double.isInfinite(tail) ? 0.3 : 0;
            g.setColor(mix(color, SPACE, 0.9 * (oldest + (1 - oldest) * Math.pow(young, 1.4))));
            g.setStroke(new BasicStroke((float) (0.8 + 2.2 * young), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(path);
        }
    }

    /// A ball with light on one side, and a glow around it.
    static void drawBody(Graphics2D g, Point2D place, double radius, Color color) {
        double glow = radius + Math.clamp(radius * 0.2, 22, 60);
        float edge = (float) (radius / glow);
        g.setPaint(new RadialGradientPaint(place, (float) glow, new float[] {0, edge, (1 + edge) / 2, 1},
                new Color[] {transparent(color, 150), transparent(color, 110), transparent(color, 35), transparent(color, 0)}));
        g.fill(circle(place, glow));

        boolean large = radius > 3 * DOT_RADIUS;
        Point2D light = new Point2D.Double(place.getX() - radius * 0.3, place.getY() - radius * 0.3);
        g.setPaint(new RadialGradientPaint(light, (float) (radius * 1.4), new float[] {0, 1},
                new Color[] {mix(Color.WHITE, color, 0.25), large ? mix(color, SPACE, 0.45) : color}));
        g.fill(circle(place, radius));
    }

    /// Next to a dot, or inside a large body. If there is already another name or dot, it moves up or down.
    static void drawNames(Graphics2D g, int width, List<Spot> spots) {
        g.setFont(font(Font.PLAIN, 15));
        FontMetrics metrics = g.getFontMetrics();
        List<Rectangle2D> taken = new ArrayList<>();
        for (Spot spot : spots) {
            if (spot.radius == DOT_RADIUS) {
                taken.add(circle(spot.place, DOT_RADIUS).getBounds2D());
            }
        }
        for (Spot spot : spots) {
            Point2D place = spot.place;
            double radius = spot.radius;
            int textWidth = metrics.stringWidth(spot.name);
            int lineHeight = metrics.getHeight();

            boolean inside = textWidth < 1.6 * radius;
            boolean fitsOnTheRight = place.getX() + radius + 8 + textWidth < width;
            double x = inside ? place.getX() - textWidth / 2.0
                    : fitsOnTheRight ? place.getX() + radius + 8 : place.getX() - radius - 8 - textWidth;
            double y = place.getY() - lineHeight / 2.0;
            Rectangle2D box = new Rectangle2D.Double(x, y, textWidth, lineHeight);
            for (int i = 1; overlaps(box, taken); i++) {
                int lines = i % 2 == 1 ? -(i + 1) / 2 : i / 2;
                box = new Rectangle2D.Double(x, y + lines * lineHeight, textWidth, lineHeight);
            }
            taken.add(box);
            g.setColor(inside ? Color.WHITE : mix(spot.color, Color.WHITE, 0.4));
            g.drawString(spot.name, (float) x, (float) box.getY() + metrics.getAscent());
        }
    }

    private static boolean overlaps(Rectangle2D box, List<Rectangle2D> others) {
        return others.stream().anyMatch(box::intersects);
    }

    static void drawClock(Graphics2D g, String time, double perSecond) {
        g.setColor(TEXT);
        g.setFont(font(Font.PLAIN, 26));
        g.drawString(time, MARGIN, MARGIN + 16);

        if (perSecond > 0) {
            g.setColor(SOFT_TEXT);
            g.setFont(font(Font.PLAIN, 14));
            g.drawString("Every second, you see " + Clock.bestFor(perSecond).text(perSecond), MARGIN, MARGIN + 40);
        }
    }

    /// If the days go by too quickly to read, you only see the month, or even only the year.
    String dateText(double seconds, double perSecond) {
        String pattern = perSecond > Clock.YEARS.seconds ? "yyyy" : perSecond > 30 * Clock.DAYS.seconds ? "MMMM yyyy" : "d MMMM yyyy";
        return startDate.plusDays((long) Math.floor(seconds / Clock.DAYS.seconds))
                .format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    /// A short line in the corner, with its length in reality.
    static void drawScale(Graphics2D g, int width, int height, double pixelsPerMeter) {
        double widest = width / pixelsPerMeter / 4;
        Distance unit = Distance.bestFor(widest);
        double length = SimpleAnimation.niceStep(widest / unit.meters, 2) * unit.meters;
        double right = MARGIN + length * pixelsPerMeter;
        // Above the numbers of the axes
        int y = height - MARGIN - 8;
        g.setColor(SOFT_TEXT);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new Line2D.Double(MARGIN, y, right, y));
        g.draw(new Line2D.Double(MARGIN, y - 5, MARGIN, y + 5));
        g.draw(new Line2D.Double(right, y - 5, right, y + 5));
        g.setFont(font(Font.PLAIN, 14));
        g.drawString(unit.text(length), MARGIN, y - 12);
    }

    static Font font(int style, int size) {
        return new Font(Font.SANS_SERIF, style, size);
    }

    static Shape circle(Point2D middle, double radius) {
        return new Ellipse2D.Double(middle.getX() - radius, middle.getY() - radius, 2 * radius, 2 * radius);
    }

    static Color transparent(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    /// A part of the first color, and the rest of the second.
    static Color mix(Color first, Color second, double part) {
        return new Color((int) (first.getRed() * part + second.getRed() * (1 - part)),
                (int) (first.getGreen() * part + second.getGreen() * (1 - part)),
                (int) (first.getBlue() * part + second.getBlue() * (1 - part)));
    }

    /// Where a body is on the screen, and how large it is there.
    record Spot(String name, Color color, Point2D place, double radius) {
    }

    /// Where a body is at one moment, in seconds and meters.
    private record Snapshot(double seconds, double x, double y) {

        Point2D position() {
            return new Point2D.Double(x, y);
        }
    }

    /// The units of the clock. It uses the same one during the whole animation.
    enum Clock {
        SECONDS(1, "second"), MINUTES(60, "minute"), HOURS(3600, "hour"), DAYS(86_400, "day"), YEARS(365.25 * 86_400, "year");

        private final double seconds;
        private final String name;

        Clock(double seconds, String name) {
            this.seconds = seconds;
            this.name = name;
        }

        /// The largest unit that fits at least three times.
        static Clock bestFor(double seconds) {
            Clock best = SECONDS;
            for (Clock unit : values()) {
                if (seconds >= 3 * unit.seconds) {
                    best = unit;
                }
            }
            return best;
        }

        String text(double time) {
            return String.format(Locale.ENGLISH, "%,.1f %ss", time / seconds, name);
        }
    }

    /// The units of the scale and the axes.
    enum Distance {
        METER(1, "m"), KILOMETER(1e3, "km"), MILLION_KILOMETERS(1e9, "million km"),
        EARTH_TO_SUN(149_597_870_700.0, "times the distance from the Earth to the Sun");

        private final double meters;
        private final String name;

        Distance(double meters, String name) {
            this.meters = meters;
            this.name = name;
        }

        /// The largest unit that fits, but a half is also good.
        static Distance bestFor(double meters) {
            Distance best = METER;
            for (Distance unit : values()) {
                if (meters >= unit.meters / 2) {
                    best = unit;
                }
            }
            return best;
        }

        String text(double length) {
            String number = NUMBER.format(length / meters);
            return this == EARTH_TO_SUN && number.equals("1") ? "The distance from the Earth to the Sun" : number + " " + name;
        }
    }

    /// Decides which part of space you see. If it follows the bodies, it looks a bit ahead and back. So it moves slowly, and never
    /// loses anybody.
    private class Camera {

        private static final int SAMPLES = 1200;
        private static final int SMOOTH = SAMPLES / 25;

        private final double[] middleX = new double[SAMPLES + 1];
        private final double[] middleY = new double[SAMPLES + 1];
        private final double[] halfWidth = new double[SAMPLES + 1];
        private final double[] halfHeight = new double[SAMPLES + 1];

        Camera() {
            Rectangle2D[] boxes = new Rectangle2D[SAMPLES + 1];
            for (int i = 0; i <= SAMPLES; i++) {
                boxes[i] = following ? boxAt(end() * i / SAMPLES) : i == 0 ? boxOfEverything() : boxes[0];
                middleX[i] = boxes[i].getCenterX();
                middleY[i] = boxes[i].getCenterY();
            }
            smooth(middleX);
            smooth(middleY);
            for (int i = 0; i <= SAMPLES; i++) {
                halfWidth[i] = Math.max(boxes[i].getMaxX() - middleX[i], middleX[i] - boxes[i].getMinX());
                halfHeight[i] = Math.max(boxes[i].getMaxY() - middleY[i], middleY[i] - boxes[i].getMinY());
            }
            // The widest of the moments around it, so it is still wide enough after smoothing
            widest(halfWidth);
            widest(halfHeight);
            smooth(halfWidth);
            smooth(halfHeight);
        }

        private Rectangle2D boxAt(double seconds) {
            Rectangle2D box = null;
            for (String name : bodies.keySet()) {
                box = union(box, name, placeAt(name, seconds));
            }
            return box;
        }

        private Rectangle2D boxOfEverything() {
            Rectangle2D box = null;
            for (String name : bodies.keySet()) {
                for (Snapshot snapshot : bodies.get(name)) {
                    box = union(box, name, place(snapshot.position()));
                }
            }
            return box;
        }

        private Rectangle2D union(Rectangle2D box, String name, Point2D place) {
            double radius = realRadius(name);
            Rectangle2D body = new Rectangle2D.Double(place.getX() - radius, place.getY() - radius, 2 * radius, 2 * radius);
            return box == null ? body : box.createUnion(body);
        }

        private static void widest(double[] values) {
            double[] old = values.clone();
            for (int i = 0; i <= SAMPLES; i++) {
                for (int j = Math.max(0, i - SMOOTH); j <= Math.min(SAMPLES, i + SMOOTH); j++) {
                    values[i] = Math.max(values[i], old[j]);
                }
            }
        }

        /// Every value becomes the average of the values around it.
        private static void smooth(double[] values) {
            double[] old = values.clone();
            for (int i = 0; i <= SAMPLES; i++) {
                double sum = 0;
                double weights = 0;
                for (int j = -SMOOTH; j <= SMOOTH; j++) {
                    double weight = 1 + Math.cos(Math.PI * j / (SMOOTH + 1));
                    sum += weight * old[Math.clamp(i + j, 0, SAMPLES)];
                    weights += weight;
                }
                values[i] = sum / weights;
            }
        }

        private double at(double[] values, double seconds) {
            double place = end() == 0 ? 0 : Math.clamp(seconds / end(), 0, 1) * SAMPLES;
            int before = Math.min(SAMPLES - 1, (int) place);
            return values[before] + (place - before) * (values[before + 1] - values[before]);
        }
    }

    /// Translates meters to places on the screen. A meter is equally long in both directions.
    class View {

        private final int width;
        private final int height;
        private final double middleX;
        private final double middleY;
        private final double pixelsPerMeter;
        /// Where the middle of the camera is on the screen. Without zooming, it is the middle of the window.
        private final double originX;
        private final double originY;

        View(int width, int height, double seconds) {
            if (camera == null) {
                camera = new Camera();
            }
            this.width = width;
            this.height = height;
            middleX = camera.at(camera.middleX, seconds);
            middleY = camera.at(camera.middleY, seconds);
            double halfWidth = camera.at(camera.halfWidth, seconds);
            double halfHeight = camera.at(camera.halfHeight, seconds);
            // Some space around it, and one meter if everything is in the same place
            double metersPerPixel = 1.3 * Math.max(2 * halfWidth / width, 2 * halfHeight / height);
            // Zooming makes the meters longer, and not the picture larger, so everything stays sharp
            pixelsPerMeter = (metersPerPixel > 0 ? 1 / metersPerPixel : height) * panZoom.zoom();
            originX = panZoom.x(width / 2.0);
            originY = panZoom.y(height / 2.0);
        }

        double x(double meters) {
            return originX + (meters - middleX) * pixelsPerMeter;
        }

        double y(double meters) {
            return originY - (meters - middleY) * pixelsPerMeter;
        }

        Point2D pixel(Point2D position) {
            return new Point2D.Double(x(position.getX()), y(position.getY()));
        }

        /// How large a body is on the screen.
        double radius(String name) {
            return Math.max(DOT_RADIUS, realRadius(name) * pixelsPerMeter);
        }

        private double left() {
            return middleX - originX / pixelsPerMeter;
        }

        private double right() {
            return middleX + (width - originX) / pixelsPerMeter;
        }

        private double bottom() {
            return middleY - (height - originY) / pixelsPerMeter;
        }

        private double top() {
            return middleY + originY / pixelsPerMeter;
        }
    }

    /// Shows the moment that belongs to the time on a real clock, so a slow computer doesn't make the planets go slower.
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
            if (seconds == end() && !repeating) {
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
