package jquanta.common.charts;

import org.djunits.quantity.Angle;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.*;

/// Shows how things move in three directions. It works like [PlanetaryAnimation], but every place is a vector.
///
/// ```
/// Animation3D animation = new Animation3D("My animation");
/// animation.addPoint("Satellite", time, Vector3.Col.of(x, y, z));
/// animation.show();
/// ```
///
/// The z-axis points up. What is far away is smaller, and things can hide behind each other. The camera slowly goes around, because
/// that's how you see what is in front. You can also drag the picture with your mouse to look from another side, zoom with the
/// scroll wheel, and move the picture if you drag it with the right mouse button or with Shift. The keys +, - and 0, the arrow
/// keys and the buttons below the picture zoom and move it too.
///
/// The map of the Earth is a smaller version of the Blue Marble of NASA Earth Observatory. It is in the public domain.
public final class Animation3D {

    private static final Color LINE = new Color(0x6F86C9);
    private static final int TAIL_PIECES = 400;
    private static final int STEPS_PER_PIECE = 15;
    /// How far away the camera is. 1 is the edge of everything that you can see.
    private static final double CAMERA_DISTANCE = 4;
    private static final double DEGREES_PER_PIXEL = 0.4;
    /// How much larger one click of the scroll wheel makes it.
    private static final double ZOOM_PER_CLICK = 1.15;
    private static final double LEAST_ZOOM = 0.2;
    private static final double MOST_ZOOM = 50;
    /// A map on a ball is drawn at most this many pixels wide, and made larger if the ball is larger. That keeps it fast, and the
    /// map of the Earth has no more detail anyway.
    private static final int MOST_MAP_PIXELS = 512;

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final Map<String, List<Snapshot>> bodies = new LinkedHashMap<>();
    private final Map<String, Double> radii = new HashMap<>();
    private final Map<String, Color> colors = new HashMap<>();
    private final List<Line> lines = new ArrayList<>();
    private final Map<String, BufferedImage> maps = new HashMap<>();
    private final Map<String, Double> dayLengths = new HashMap<>();
    private double playingSeconds = 20;
    private double tailSeconds = Double.POSITIVE_INFINITY;
    private double around = Math.toRadians(-60);
    private double above = Math.toRadians(20);
    private double turn = Math.toRadians(90);
    private double zoom = 1;
    private double panRight;
    private double panDown;
    private Scene scene;

    /// A new, empty animation. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    public Animation3D(String title) {
        this.title = title;
    }

    /// Adds a moment to the body with this name. The first time you use a name, a new body is created. A body with only one point
    /// stands still.
    public void addPoint(String bodyName, Duration time, Vector3.Col<Length> position) {
        notShownYet();
        Place place = Place.of(position);
        if (!Double.isFinite(time.si) || !Double.isFinite(place.x()) || !Double.isFinite(place.y())
                || !Double.isFinite(place.z())) {
            throw new IllegalArgumentException("The animation can't show " + bodyName + " at " + position + " after " + time
                    + ". Is there a division by 0 in your program?");
        }
        List<Snapshot> snapshots = bodies.computeIfAbsent(bodyName, name -> new ArrayList<>());
        if (!snapshots.isEmpty() && time.si < snapshots.getLast().seconds) {
            throw new IllegalArgumentException("The time of " + bodyName + " goes back from "
                    + PlanetaryAnimation.NUMBER.format(snapshots.getLast().seconds) + " s to "
                    + PlanetaryAnimation.NUMBER.format(time.si) + " s. Does another body have the same name?");
        }
        snapshots.add(new Snapshot(time.si, place));
        colors.putIfAbsent(bodyName, PlanetaryAnimation.COLORS[(bodies.size() - 1) % PlanetaryAnimation.COLORS.length]);
        scene = null;
    }

    /// Draws a thin line that stands still, from point to point.
    public void addLine(List<Vector3.Col<Length>> points) {
        notShownYet();
        addLine(points, LINE);
    }

    /// Draws a thin line in this color, from point to point.
    public void addLine(List<Vector3.Col<Length>> points, Color color) {
        notShownYet();
        if (points.size() < 2) {
            throw new IllegalArgumentException("A line needs at least 2 points, and not " + points.size() + ".");
        }
        lines.add(new Line(points.stream().map(Place::of).toList(), color));
        scene = null;
    }

    /// Draws a map on a body, for example [#earthMap()]. The map shows the whole world, from 180 degrees west on the left to
    /// 180 degrees east on the right, and from the North Pole at the top to the South Pole at the bottom. The North Pole is on the
    /// z-axis, and the x-axis goes through 0 degrees.
    public void setMap(String bodyName, BufferedImage map) {
        notShownYet();
        if (map.getWidth() != 2 * map.getHeight()) {
            throw new IllegalArgumentException("A map of the whole world is twice as wide as it is high, and not "
                    + map.getWidth() + " by " + map.getHeight() + " pixels.");
        }
        maps.put(bodyName, map);
    }

    /// Lets a body turn around its z-axis, once in this time. For the Earth, that is one day. Without this, it stands still.
    public void setDayLength(String bodyName, Duration oneTurn) {
        notShownYet();
        if (!oneTurn.gt0()) {
            throw new IllegalArgumentException("A day must be longer than 0, and not " + oneTurn + ".");
        }
        dayLengths.put(bodyName, oneTurn.si);
    }

    /// A map of the Earth, made from photos by satellites: the Blue Marble of NASA.
    public static BufferedImage earthMap() {
        try (InputStream file = Animation3D.class.getResourceAsStream("earth.jpg")) {
            return ImageIO.read(file);
        } catch (IOException e) {
            throw new UncheckedIOException("The map of the Earth is missing", e);
        }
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
        scene = null;
    }

    /// How long you want to look at the whole animation. Without this, it takes 20 seconds.
    public void setPlayingTime(Duration playingTime) {
        notShownYet();
        if (!playingTime.gt0()) {
            throw new IllegalArgumentException("The playing time must be more than 0, and not " + playingTime + ".");
        }
        playingSeconds = playingTime.si;
    }

    /// Shows only the last part of the way that a body has gone, for example the last 100 seconds.
    public void setTail(Duration tail) {
        notShownYet();
        if (!tail.gt0()) {
            throw new IllegalArgumentException("The tail must be more than 0, and not " + tail + ".");
        }
        tailSeconds = tail.si;
    }

    /// Where the camera is at the start. The first angle goes around the z-axis, and is 0 above the x-axis. The second tells how
    /// high the camera is: 90 degrees looks straight down.
    public void lookFrom(Angle around, Angle above) {
        notShownYet();
        this.around = around.si;
        this.above = straightUpAtMost(above.si);
    }

    /// How far the camera goes around during the animation. Without this, it's 90 degrees. With 0, it stands still.
    public void turnCamera(Angle turn) {
        notShownYet();
        this.turn = turn.si;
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
        buttons.setBackground(PlanetaryAnimation.SPACE);
        buttons.add(again);
        Zoomable target = zoomTarget();
        PanZoom.addKeys(player, target);
        PanZoom.buttons(player, target).forEach(buttons::add);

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
        return Math.min(1, nanoseconds / 1e9 / playingSeconds) * end();
    }

    /// Goes around if you drag the picture to the left or the right, and up or down if you drag it down or up.
    void drag(int pixelsRight, int pixelsDown) {
        around -= Math.toRadians(pixelsRight * DEGREES_PER_PIXEL);
        above = straightUpAtMost(above + Math.toRadians(pixelsDown * DEGREES_PER_PIXEL));
    }

    /// Makes everything larger, around the middle of the window. Less than 1 makes it smaller.
    void zoom(double factor) {
        double before = zoom;
        zoom = Math.clamp(zoom * factor, LEAST_ZOOM, MOST_ZOOM);
        // What is in the middle of the window stays there
        panRight *= zoom / before;
        panDown *= zoom / before;
    }

    /// Moves the picture, as far as you dragged it.
    void pan(int pixelsRight, int pixelsDown) {
        panRight += pixelsRight;
        panDown += pixelsDown;
    }

    /// Back to the zoom and the place of the start. The camera stays where you turned it.
    void resetZoom() {
        zoom = 1;
        panRight = 0;
        panDown = 0;
    }

    /// The keys and the buttons for zooming and moving. They zoom around the middle of the window, like the scroll wheel.
    private Zoomable zoomTarget() {
        return new Zoomable() {
            @Override
            public void zoom(double factor, Point2D toward) {
                Animation3D.this.zoom(factor);
            }

            @Override
            public void pan(double pixelsRight, double pixelsDown) {
                Animation3D.this.pan((int) pixelsRight, (int) pixelsDown);
            }

            @Override
            public void reset() {
                resetZoom();
            }
        };
    }

    private static double straightUpAtMost(double angle) {
        return Math.clamp(angle, -Math.PI / 2, Math.PI / 2);
    }

    /// Where a body is at this time. Between two points, it goes in a straight line from one to the other.
    Place positionAt(String bodyName, double seconds) {
        List<Snapshot> snapshots = bodies.get(bodyName);
        if (seconds <= snapshots.getFirst().seconds) {
            return snapshots.getFirst().place;
        }
        if (seconds >= snapshots.getLast().seconds) {
            return snapshots.getLast().place;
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
        return from.place.towards(to.place, (seconds - from.seconds) / (to.seconds - from.seconds));
    }

    /// Draws one moment of the animation: first what is far away, and then what is in front of it.
    void draw(Graphics2D g, int width, int height, double seconds) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        PlanetaryAnimation.drawSky(g, width, height);

        View view = new View(width, height, seconds);
        List<Piece> pieces = new ArrayList<>();
        for (Line line : lines) {
            for (int i = 1; i < line.places.size(); i++) {
                pieces.add(stroke(view, List.of(line.places.get(i - 1), line.places.get(i)), line.color, 0.6, 1));
            }
        }
        for (String name : bodies.keySet()) {
            addTail(pieces, view, name, seconds);
            Dot dot = view.dot(positionAt(name, seconds));
            double radius = view.radius(name, dot);
            pieces.add(new Piece(dot.near, () -> {
                PlanetaryAnimation.drawBody(g, dot.pixel, radius, colors.get(name));
                if (maps.containsKey(name) && radius > PlanetaryAnimation.DOT_RADIUS) {
                    drawMap(g, view, name, dot.pixel, radius, seconds);
                }
            }));
        }
        pieces.sort(Comparator.comparingDouble(Piece::near));
        for (Piece piece : pieces) {
            if (piece.path == null) {
                piece.body.run();
            } else {
                g.setColor(piece.color);
                g.setStroke(piece.stroke);
                g.draw(piece.path);
            }
        }

        // A body with a map needs no name: you see what it is
        PlanetaryAnimation.drawNames(g, width, bodies.keySet().stream()
                .filter(name -> !maps.containsKey(name) && !view.isHidden(name, seconds))
                .map(name -> {
                    Dot dot = view.dot(positionAt(name, seconds));
                    return new PlanetaryAnimation.Spot(name, colors.get(name), dot.pixel, view.radius(name, dot));
                }).toList());
        PlanetaryAnimation.drawClock(g, PlanetaryAnimation.Clock.bestFor(end()).text(seconds), end() / playingSeconds);
        PlanetaryAnimation.drawScale(g, width, height, view.pixelsPerMeter);
    }

    /// Draws the map on the ball, with light from the top left, like [PlanetaryAnimation#drawBody]. For every pixel, it
    /// looks up where on the ball it is, and which place on the map that is.
    private void drawMap(Graphics2D g, View view, String name, Point2D middle, double radius, double seconds) {
        BufferedImage map = maps.get(name);
        int size = (int) Math.min(Math.ceil(2 * radius), MOST_MAP_PIXELS);
        BufferedImage picture = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        double turned = dayLengths.containsKey(name) ? 2 * Math.PI * seconds / dayLengths.get(name) : 0;
        double[] right = view.right();
        double[] up = view.up();
        double[] toCamera = view.toCamera();
        for (int row = 0; row < size; row++) {
            double v = 1 - 2 * (row + 0.5) / size;
            for (int column = 0; column < size; column++) {
                double u = 2 * (column + 0.5) / size - 1;
                double w2 = 1 - u * u - v * v;
                if (w2 <= 0) {
                    continue;
                }
                double w = Math.sqrt(w2);
                // The same place, in the directions of x, y and z
                double x = u * right[0] + v * up[0] + w * toCamera[0];
                double y = u * right[1] + v * up[1] + w * toCamera[1];
                double z = u * right[2] + v * up[2] + w * toCamera[2];
                double longitude = Math.atan2(y, x) - turned;
                double latitude = Math.asin(Math.clamp(z, -1, 1));
                int color = mapColor(map, latitude, longitude);
                // Light from the top left, and the edge fades into the glow
                double light = Math.clamp(0.25 + 0.95 * (-0.45 * u + 0.45 * v + 0.77 * w), 0.12, 1.1);
                int alpha = (int) Math.clamp(255 * (1 - Math.sqrt(u * u + v * v)) * 12, 0, 255);
                picture.setRGB(column, row, alpha << 24 | shade(color >> 16, light) << 16 | shade(color >> 8, light) << 8
                        | shade(color, light));
            }
        }
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(picture, (int) Math.round(middle.getX() - radius), (int) Math.round(middle.getY() - radius),
                (int) Math.round(2 * radius), (int) Math.round(2 * radius), null);
    }

    /// The color of the map at this latitude and longitude, in radians.
    static int mapColor(BufferedImage map, double latitude, double longitude) {
        double east = (longitude / (2 * Math.PI) + 0.5) % 1;
        int column = (int) ((east < 0 ? east + 1 : east) * map.getWidth()) % map.getWidth();
        int row = (int) Math.clamp((0.5 - latitude / Math.PI) * map.getHeight(), 0, map.getHeight() - 1);
        return map.getRGB(column, row);
    }

    private static int shade(int color, double light) {
        return (int) Math.clamp((color & 0xFF) * light, 0, 255);
    }

    /// In pieces, from old to new. An old piece is thinner, and you can almost look through it.
    private void addTail(List<Piece> pieces, View view, String name, double seconds) {
        double first = bodies.get(name).getFirst().seconds;
        double start = Math.max(first, seconds - tailSeconds);
        double stop = Math.min(bodies.get(name).getLast().seconds, seconds);
        double length = Math.min(tailSeconds, end() - first);
        // If you want to see the whole way, the oldest part stays visible
        double oldest = Double.isInfinite(tailSeconds) ? 0.3 : 0;
        for (int piece = 0; piece < TAIL_PIECES; piece++) {
            double from = Math.max(start, seconds - length * (TAIL_PIECES - piece) / TAIL_PIECES);
            double to = Math.min(stop, seconds - length * (TAIL_PIECES - piece - 1) / TAIL_PIECES);
            if (from >= to) {
                continue;
            }
            List<Place> places = new ArrayList<>();
            for (int i = 0; i <= STEPS_PER_PIECE; i++) {
                places.add(positionAt(name, from + (to - from) * i / STEPS_PER_PIECE));
            }
            double young = (piece + 1.0) / TAIL_PIECES;
            pieces.add(stroke(view, places, colors.get(name), oldest + (1 - oldest) * Math.pow(young, 1.4), 0.8 + 2.2 * young));
        }
    }

    /// A bit weaker and thinner if it's far away.
    private Piece stroke(View view, List<Place> places, Color color, double light, double thickness) {
        Path2D path = new Path2D.Double();
        for (int i = 0; i < places.size(); i++) {
            Point2D pixel = view.dot(places.get(i)).pixel;
            if (i == 0) {
                path.moveTo(pixel.getX(), pixel.getY());
            } else {
                path.lineTo(pixel.getX(), pixel.getY());
            }
        }
        Dot middle = view.dot(places.get(places.size() / 2));
        double part = (middle.near / view.scene.radius + 1) / 2;
        return new Piece(middle.near, path,
                PlanetaryAnimation.transparent(color, (int) (230 * light * Math.clamp(0.4 + 0.6 * part, 0, 1))),
                new BasicStroke((float) (thickness * middle.zoom), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND), null);
    }

    /// A place in space, in meters.
    record Place(double x, double y, double z) {

        static Place of(Vector3.Col<Length> position) {
            return new Place(position.x().si, position.y().si, position.z().si);
        }

        Place towards(Place other, double part) {
            return new Place(x + part * (other.x - x), y + part * (other.y - y), z + part * (other.z - z));
        }

        double distanceTo(Place other) {
            return Math.hypot(Math.hypot(other.x - x, other.y - y), other.z - z);
        }
    }

    private record Snapshot(double seconds, Place place) {
    }

    private record Line(List<Place> places, Color color) {
    }

    /// Where you see a place on the screen, how many meters it is closer than the middle, and how much larger that makes it.
    record Dot(Point2D pixel, double near, double zoom) {
    }

    /// Something to draw: a part of a line, or a body.
    private record Piece(double near, Path2D path, Color color, Stroke stroke, Runnable body) {

        Piece(double near, Runnable body) {
            this(near, null, null, null, body);
        }
    }

    /// A ball around everything, also around the places where something will come later. It fits on the screen from every side.
    private record Scene(Place middle, double radius) {
    }

    private Scene scene() {
        List<Place> all = new ArrayList<>();
        lines.forEach(line -> all.addAll(line.places));
        bodies.values().forEach(snapshots -> snapshots.forEach(snapshot -> all.add(snapshot.place)));
        double[] x = all.stream().mapToDouble(Place::x).toArray();
        double[] y = all.stream().mapToDouble(Place::y).toArray();
        double[] z = all.stream().mapToDouble(Place::z).toArray();
        Place middle = new Place(middle(x), middle(y), middle(z));

        double radius = all.stream().mapToDouble(middle::distanceTo).max().orElse(0);
        for (String name : bodies.keySet()) {
            for (Snapshot snapshot : bodies.get(name)) {
                radius = Math.max(radius, middle.distanceTo(snapshot.place) + radii.getOrDefault(name, 0.0));
            }
        }
        // One meter if everything is in the same place
        return new Scene(middle, radius > 0 ? radius : 1);
    }

    private static double middle(double[] values) {
        double lowest = Double.POSITIVE_INFINITY;
        double highest = Double.NEGATIVE_INFINITY;
        for (double value : values) {
            lowest = Math.min(lowest, value);
            highest = Math.max(highest, value);
        }
        return (lowest + highest) / 2;
    }

    /// Translates places in space to places on the screen, for where the camera is now.
    class View {

        private final int width;
        private final int height;
        private final Scene scene;
        private final double around;
        private final double pixelsPerMeter;

        View(int width, int height, double seconds) {
            if (Animation3D.this.scene == null) {
                Animation3D.this.scene = scene();
            }
            this.width = width;
            this.height = height;
            scene = Animation3D.this.scene;
            around = Animation3D.this.around + (end() == 0 ? 0 : turn * seconds / end());
            // You see a bit less than half of a ball, so it looks larger than a flat circle in the middle
            double largerBall = CAMERA_DISTANCE / Math.sqrt(CAMERA_DISTANCE * CAMERA_DISTANCE - 1);
            pixelsPerMeter = 0.46 * Math.min(width, height) / scene.radius / largerBall * zoom;
        }

        Dot dot(Place place) {
            double x = place.x - scene.middle.x;
            double y = place.y - scene.middle.y;
            double z = place.z - scene.middle.z;
            double right = y * Math.cos(around) - x * Math.sin(around);
            double outward = x * Math.cos(around) + y * Math.sin(around);
            double up = z * Math.cos(above) - outward * Math.sin(above);
            double near = outward * Math.cos(above) + z * Math.sin(above);
            double zoom = CAMERA_DISTANCE / (CAMERA_DISTANCE - near / scene.radius);
            return new Dot(new Point2D.Double(width / 2.0 + panRight + right * pixelsPerMeter * zoom,
                    height / 2.0 + panDown - up * pixelsPerMeter * zoom), near, zoom);
        }

        /// The direction to the right on the screen, as x, y and z.
        double[] right() {
            return new double[] {-Math.sin(around), Math.cos(around), 0};
        }

        /// The direction up on the screen.
        double[] up() {
            return new double[] {-Math.cos(around) * Math.sin(above), -Math.sin(around) * Math.sin(above), Math.cos(above)};
        }

        /// The direction to the camera.
        double[] toCamera() {
            return new double[] {Math.cos(around) * Math.cos(above), Math.sin(around) * Math.cos(above), Math.sin(above)};
        }

        /// How large a body is on the screen.
        double radius(String name, Dot dot) {
            return Math.max(PlanetaryAnimation.DOT_RADIUS, radii.getOrDefault(name, 0.0) * pixelsPerMeter * dot.zoom);
        }

        /// If a larger body is in front of it.
        boolean isHidden(String name, double seconds) {
            Dot dot = dot(positionAt(name, seconds));
            return bodies.keySet().stream().anyMatch(other -> {
                Dot front = dot(positionAt(other, seconds));
                return front.near > dot.near && front.pixel.distance(dot.pixel) < radius(other, front)
                        && radius(other, front) > radius(name, dot);
            });
        }
    }

    /// Shows the moment that belongs to the time on a real clock, so a slow computer doesn't make the bodies go slower.
    class Player extends JPanel {

        final Timer timer = new Timer(PlanetaryAnimation.MILLISECONDS_PER_PICTURE, tick -> next(System.nanoTime()));
        long start;
        double seconds;

        Player() {
            MouseAdapter mouse = new MouseAdapter() {
                private Point last;

                @Override
                public void mousePressed(MouseEvent event) {
                    last = event.getPoint();
                }

                @Override
                public void mouseDragged(MouseEvent event) {
                    if (event.isShiftDown() || SwingUtilities.isRightMouseButton(event)) {
                        pan(event.getX() - last.x, event.getY() - last.y);
                    } else {
                        drag(event.getX() - last.x, event.getY() - last.y);
                    }
                    last = event.getPoint();
                    repaint();
                }

                @Override
                public void mouseWheelMoved(MouseWheelEvent event) {
                    zoom(Math.pow(ZOOM_PER_CLICK, -event.getPreciseWheelRotation()));
                    repaint();
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
            addMouseWheelListener(mouse);
        }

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
