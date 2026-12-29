package jquanta.common.charts;

import jquanta.common.atoms.Crystal;
import org.djunits.quantity.Angle;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.*;

/// Atoms in space: a molecule, a crystal, or the cloud of an electron. You start between the atoms, and fly out until you see
/// everything.
///
/// ```
/// AtomAnimation salt = new AtomAnimation("Salt");
/// salt.addCrystal(Crystal.salt(), 7, 7, 7);
/// salt.show();
/// ```
///
/// You can also build your own molecule or crystal: tell with [#setKind] how large the atoms are, and add them one by one. In a
/// crystal, the same small block comes back again and again. So add the atoms of one block, and let [#repeat] do the rest.
/// With [#addBonds], atoms that are close together get a stick between them.
///
/// The z-axis points up. Drag the picture with your mouse to look from another side, and zoom with the scroll wheel. The keys
/// +, - and 0, the arrow keys and the buttons below the picture work too.
public final class AtomAnimation {

    private static final int MOST_ATOMS = 60_000;
    /// How wide you can see: this times the distance is half the height of the window.
    private static final double HALF_VIEW = 0.42;
    /// What is this many times closer than the middle is not sharp anymore, and disappears when it's even closer.
    private static final double SHARP_FROM = 0.45;
    private static final double GONE_FROM = 0.12;
    private static final int BLURS = 6;
    private static final double MOST_FOG = 0.9;
    private static final double DEGREES_PER_PIXEL = 0.4;
    private static final double ZOOM_PER_CLICK = 1.15;
    private static final double LEAST_ZOOM = 0.1;
    private static final double MOST_ZOOM = 50;
    private static final Color BACK = new Color(0x070A14);
    private static final Color MIDDLE = new Color(0x16203A);

    private static final Map<String, Color> ELEMENTS = Map.of("Hydrogen", new Color(0xE8EEFF), "Carbon", new Color(0x8FB8FF),
            "Oxygen", new Color(0xFF6B5E), "Sodium", new Color(0xFFB454), "Chlorine", new Color(0x5AD6A0));
    private static final Color OTHER_ELEMENT = new Color(0xB79CFF);

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final Map<String, Kind> kinds = new LinkedHashMap<>();
    private final List<Atom> atoms = new ArrayList<>();
    private final List<Bonds> bonds = new ArrayList<>();
    private final Map<String, Cloud> clouds = new LinkedHashMap<>();
    private double flyingSeconds = 14;
    private double around = Math.toRadians(-60);
    private double above = Math.toRadians(18);
    private double turnPerSecond = Math.toRadians(5);
    private double zoom = 1;
    private double panRight;
    private double panDown;

    /// A new, empty animation. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    public AtomAnimation(String title) {
        this.title = title;
    }

    /// Tells how large the atoms of this kind are, and which color they get. Do this before you add them.
    public void setKind(String kind, Length radius, Color color) {
        notShownYet();
        if (!(radius.si > 0) || !Double.isFinite(radius.si)) {
            throw new IllegalArgumentException("The radius of " + kind + " must be more than 0, and not " + radius + ".");
        }
        kinds.put(kind, new Kind(radius.si, color));
    }

    /// Adds one atom of this kind, with its middle in this place.
    public void addAtom(String kind, Vector3.Col<Length> place) {
        notShownYet();
        if (!kinds.containsKey(kind)) {
            throw new IllegalArgumentException("How large is " + kind + "? First call setKind(\"" + kind + "\", ...).");
        }
        add(new Atom(kind, finite(kind, place)));
    }

    /// Repeats all atoms that you added so far, like bricks in a wall. This makes a crystal out of one small block.
    ///
    /// @param x      how wide the block is, in the direction of x
    /// @param y      how deep it is, in the direction of y
    /// @param z      how high it is, in the direction of z
    /// @param timesX how many blocks there are next to each other, in the direction of x
    /// @param timesY how many there are in the direction of y
    /// @param timesZ how many there are on top of each other
    public void repeat(Length x, Length y, Length z, int timesX, int timesY, int timesZ) {
        notShownYet();
        if (timesX < 1 || timesY < 1 || timesZ < 1) {
            throw new IllegalArgumentException("A crystal needs at least 1 block in every direction, not " + timesX + " by "
                    + timesY + " by " + timesZ + ".");
        }
        if (!(x.si > 0) || !(y.si > 0) || !(z.si > 0)) {
            throw new IllegalArgumentException("A block must be larger than 0 in every direction, and not " + x + " by " + y
                    + " by " + z + ".");
        }
        List<Atom> block = List.copyOf(atoms);
        for (int i = 0; i < timesX; i++) {
            for (int j = 0; j < timesY; j++) {
                for (int k = 0; k < timesZ; k++) {
                    if (i + j + k > 0) {
                        for (Atom atom : block) {
                            add(new Atom(atom.kind, atom.place.plus(i * x.si, j * y.si, k * z.si)));
                        }
                    }
                }
            }
        }
    }

    /// Adds a crystal, such as [Crystal#salt()], with so many blocks in every direction. Elements that have no color yet get a
    /// color of their own.
    public void addCrystal(Crystal crystal, int timesX, int timesY, int timesZ) {
        notShownYet();
        if (!atoms.isEmpty()) {
            throw new IllegalStateException("Add the crystal first, and other atoms after it.");
        }
        for (Crystal.Atom atom : crystal.atoms()) {
            addAtom(atom);
        }
        repeat(crystal.width(), crystal.depth(), crystal.height(), timesX, timesY, timesZ);
    }

    /// Adds one atom of a crystal. With this, you can choose which atoms you want, and give a crystal another shape.
    public void addAtom(Crystal.Atom atom) {
        notShownYet();
        if (!kinds.containsKey(atom.element())) {
            setKind(atom.element(), atom.radius(), ELEMENTS.getOrDefault(atom.element(), OTHER_ELEMENT));
        }
        addAtom(atom.element(), atom.place());
    }

    private void add(Atom atom) {
        if (atoms.size() == MOST_ATOMS) {
            throw new IllegalArgumentException("More than " + MOST_ATOMS + " atoms are too many to draw. Make a smaller crystal.");
        }
        atoms.add(atom);
    }

    /// Puts a stick between every atom of one kind and every atom of the other that is not farther away than this. The two kinds
    /// may be the same.
    public void addBonds(String kind, String otherKind, Length longest) {
        notShownYet();
        if (!(longest.si > 0) || !Double.isFinite(longest.si)) {
            throw new IllegalArgumentException("The longest bond must be more than 0, and not " + longest + ".");
        }
        bonds.add(new Bonds(kind, otherKind, longest.si));
    }

    /// Draws points as a cloud of light, such as the places where you could find an electron. Where more points are close together,
    /// the cloud is brighter. Use many points, for example 100,000.
    public void addCloud(String name, List<Vector3.Col<Length>> points, Color color) {
        notShownYet();
        if (points.isEmpty()) {
            throw new IllegalArgumentException("The cloud " + name + " has no points.");
        }
        clouds.put(name, new Cloud(glow(name, points), color));
    }

    static Glow glow(String name, List<Vector3.Col<Length>> points) {
        double[] x = new double[points.size()];
        double[] y = new double[points.size()];
        double[] z = new double[points.size()];
        for (int i = 0; i < x.length; i++) {
            Place place = finite(name, points.get(i));
            x[i] = place.x;
            y[i] = place.y;
            z[i] = place.z;
        }
        return new Glow(x, y, z);
    }

    /// How long it takes to fly from between the atoms to outside. Without this, it takes 14 seconds.
    public void setFlyingTime(Duration flyingTime) {
        notShownYet();
        if (!(flyingTime.si > 0) || !Double.isFinite(flyingTime.si)) {
            throw new IllegalArgumentException("The flying time must be more than 0, and not " + flyingTime + ".");
        }
        flyingSeconds = flyingTime.si;
    }

    /// Where the camera is at the start. The first angle goes around the z-axis, and is 0 above the x-axis. The second tells how
    /// high the camera is: 90 degrees looks straight down.
    public void lookFrom(Angle around, Angle above) {
        notShownYet();
        this.around = around.si;
        this.above = straightUpAtMost(above.si);
    }

    /// How far the camera goes around in every second. Without this, it's 5 degrees. With 0, it doesn't turn.
    public void turnCamera(Angle everySecond) {
        notShownYet();
        turnPerSecond = everySecond.si;
    }

    private void notShownYet() {
        if (shown) {
            throw new IllegalStateException("This animation is shown already, so it can't change anymore. "
                    + "Add everything before show().");
        }
    }

    private static Place finite(String name, Vector3.Col<Length> position) {
        Place place = new Place(position.x().si, position.y().si, position.z().si);
        if (!Double.isFinite(place.x + place.y + place.z)) {
            throw new IllegalArgumentException("The animation can't show " + name + " at " + position
                    + ". Is there a division by 0 in your program?");
        }
        return place;
    }

    /// Opens a window, and flies through the atoms. When all windows are closed and your main method is done, the program stops.
    ///
    /// Add everything before this. After it, the animation doesn't change anymore, so a change is an
    /// [IllegalStateException].
    public void show() {
        Flight flight = flight();
        shown = true;
        SwingUtilities.invokeLater(() -> {
            Stage stage = new Stage(flight, 1);
            Windows.open(title, inside(stage), 1200, 800);
            stage.play();
        });
    }

    /// Everything that the window plays.
    Flight flight() {
        if (atoms.isEmpty() && clouds.isEmpty()) {
            throw new IllegalStateException("There is nothing to show yet. First add atoms to the animation.");
        }
        return new Flight();
    }

    JPanel inside(Stage stage) {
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
                stage.repaint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent event) {
                zoom(Math.pow(ZOOM_PER_CLICK, -event.getPreciseWheelRotation()));
                stage.repaint();
            }
        };
        stage.addMouseListener(mouse);
        stage.addMouseMotionListener(mouse);
        stage.addMouseWheelListener(mouse);

        Zoomable target = new Zoomable() {
            @Override
            public void zoom(double factor, Point2D toward) {
                AtomAnimation.this.zoom(factor);
            }

            @Override
            public void pan(double pixelsRight, double pixelsDown) {
                AtomAnimation.this.pan(pixelsRight, pixelsDown);
            }

            @Override
            public void reset() {
                zoom = 1;
                panRight = 0;
                panDown = 0;
            }
        };
        PanZoom.addKeys(stage, target);
        JPanel inside = stage.inside(List.of());
        JPanel buttons = (JPanel) ((BorderLayout) inside.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
        PanZoom.buttons(stage, target).forEach(buttons::add);
        return inside;
    }

    /// Goes around if you drag the picture to the left or the right, and up or down if you drag it down or up.
    void drag(double pixelsRight, double pixelsDown) {
        around -= Math.toRadians(pixelsRight * DEGREES_PER_PIXEL);
        above = straightUpAtMost(above + Math.toRadians(pixelsDown * DEGREES_PER_PIXEL));
    }

    void zoom(double factor) {
        zoom = Math.clamp(zoom * factor, LEAST_ZOOM, MOST_ZOOM);
    }

    void pan(double pixelsRight, double pixelsDown) {
        panRight += pixelsRight;
        panDown += pixelsDown;
    }

    private static double straightUpAtMost(double angle) {
        return Math.clamp(angle, -Math.PI / 2, Math.PI / 2);
    }

    /// How large the atoms of one kind are, in meters, and their color.
    private record Kind(double radius, Color color) {
    }

    /// A place in space, in meters.
    record Place(double x, double y, double z) {

        Place plus(double moreX, double moreY, double moreZ) {
            return new Place(x + moreX, y + moreY, z + moreZ);
        }

        /// A place on the line to the other one. 0 is here, and 1 is there.
        Place towards(Place other, double part) {
            return new Place(x + part * (other.x - x), y + part * (other.y - y), z + part * (other.z - z));
        }

        double distanceTo(Place other) {
            return Math.hypot(Math.hypot(other.x - x, other.y - y), other.z - z);
        }
    }

    record Atom(String kind, Place place) {
    }

    private record Bonds(String kind, String otherKind, double longest) {
    }

    private record Cloud(Glow glow, Color color) {
    }

    /// Two atoms with a stick between them.
    record Bond(Atom from, Atom to) {
    }

    /// Something to draw, how far away it is, and the box around it on the screen.
    ///
    /// @param solid the radius of a ball that hides everything behind it, or 0
    private record Piece(double distance, Rectangle2D box, double solid, AtomPainter.Shape shape) {
    }

    /// Remembers which parts of the screen are full. In a crystal, most atoms are behind others, and drawing them would only take
    /// time.
    private static final class Hidden {

        private static final int TILE = 8;
        private final int columns;
        private final int rows;
        private final boolean[] full;

        Hidden(int width, int height) {
            columns = width / TILE + 1;
            rows = height / TILE + 1;
            full = new boolean[columns * rows];
        }

        /// Adds the next piece, from near to far.
        ///
        /// @return false if you can't see it
        boolean add(Piece piece) {
            Rectangle2D box = piece.box;
            int left = Math.max(0, (int) Math.floor(box.getMinX() / TILE));
            int right = Math.min(columns - 1, (int) Math.floor(box.getMaxX() / TILE));
            int top = Math.max(0, (int) Math.floor(box.getMinY() / TILE));
            int bottom = Math.min(rows - 1, (int) Math.floor(box.getMaxY() / TILE));
            boolean seen = false;
            for (int row = top; row <= bottom; row++) {
                for (int column = left; column <= right; column++) {
                    int at = row * columns + column;
                    if (!full[at]) {
                        seen = true;
                        full[at] = covers(piece, column * TILE, row * TILE);
                    }
                }
            }
            return seen;
        }

        /// If this ball covers the whole tile, also its farthest corner.
        private static boolean covers(Piece piece, double x, double y) {
            double farX = Math.max(Math.abs(x - piece.box.getCenterX()), Math.abs(x + TILE - piece.box.getCenterX()));
            double farY = Math.max(Math.abs(y - piece.box.getCenterY()), Math.abs(y + TILE - piece.box.getCenterY()));
            return piece.solid > 0 && Math.hypot(farX, farY) < piece.solid;
        }
    }

    /// Finds all atoms that are close enough together. It looks only in the neighborhood of every atom, because comparing all
    /// atoms with each other would take too long in a large crystal.
    List<Bond> findBonds() {
        List<Bond> found = new ArrayList<>();
        for (Bonds rule : bonds) {
            Map<List<Long>, List<Integer>> boxes = new HashMap<>();
            for (int i = 0; i < atoms.size(); i++) {
                if (atoms.get(i).kind.equals(rule.otherKind)) {
                    boxes.computeIfAbsent(box(atoms.get(i).place, rule.longest, 0, 0, 0), _ -> new ArrayList<>()).add(i);
                }
            }
            boolean same = rule.kind.equals(rule.otherKind);
            for (int i = 0; i < atoms.size(); i++) {
                Atom atom = atoms.get(i);
                if (!atom.kind.equals(rule.kind)) {
                    continue;
                }
                for (int near = 0; near < 27; near++) {
                    List<Long> box = box(atom.place, rule.longest, near / 9 - 1, near / 3 % 3 - 1, near % 3 - 1);
                    for (int other : boxes.getOrDefault(box, List.of())) {
                        if ((!same || other > i) && atom.place.distanceTo(atoms.get(other).place) <= rule.longest) {
                            found.add(new Bond(atom, atoms.get(other)));
                        }
                    }
                }
            }
        }
        return found;
    }

    private static List<Long> box(Place place, double size, int right, int back, int up) {
        return List.of((long) Math.floor(place.x / size) + right, (long) Math.floor(place.y / size) + back,
                (long) Math.floor(place.z / size) + up);
    }

    /// Flies from the middle to the outside, and keeps turning there.
    final class Flight implements Stage.Scene {

        private final List<Bond> sticks = findBonds();
        private final Map<String, Map<Integer, List<AtomPainter.Picture>>> balls = new HashMap<>();
        private final Map<String, int[]> shades = new HashMap<>();
        private final List<String> names = List.copyOf(kinds.keySet());
        private final Place middle;
        /// How far away the farthest thing is from the middle.
        private final double size;
        private BufferedImage background;
        private double seconds;

        private Flight() {
            double[] low = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
            double[] high = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
            for (Atom atom : atoms) {
                double[] place = {atom.place.x, atom.place.y, atom.place.z};
                for (int i = 0; i < 3; i++) {
                    low[i] = Math.min(low[i], place[i]);
                    high[i] = Math.max(high[i], place[i]);
                }
            }
            middle = atoms.isEmpty() ? new Place(0, 0, 0)
                    : new Place((low[0] + high[0]) / 2, (low[1] + high[1]) / 2, (low[2] + high[2]) / 2);
            double farthest = 0;
            for (Atom atom : atoms) {
                farthest = Math.max(farthest, middle.distanceTo(atom.place) + kinds.get(atom.kind).radius);
            }
            for (Cloud cloud : clouds.values()) {
                farthest = Math.max(farthest, middle.distanceTo(new Place(0, 0, 0)) + 1.1 * cloud.glow.radius);
            }
            size = farthest;
        }

        @Override
        public void restart() {
            seconds = 0;
        }

        @Override
        public void advance(double seconds) {
            this.seconds = seconds;
        }

        @Override
        public double end() {
            return Double.POSITIVE_INFINITY;
        }

        /// How far the camera is from the middle. Every second, it gets the same number of times as far away, with a soft start
        /// and a soft stop.
        double cameraDistance() {
            double outside = size / Math.sin(Math.atan(HALF_VIEW)) * 0.95;
            double inside = outside / 7;
            double part = Math.clamp(seconds / flyingSeconds, 0, 1);
            double soft = part * part * (3 - 2 * part);
            return inside * Math.pow(outside / inside, soft) / zoom;
        }

        @Override
        public void draw(Graphics2D g, int width, int height) {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            Camera camera = new Camera(this, width, height);
            List<Piece> pieces = new ArrayList<>();
            for (Bond stick : sticks) {
                addStick(camera, pieces, stick);
            }
            for (Atom atom : atoms) {
                addBall(camera, pieces, atom);
            }
            // From near to far, find out what you can see. Then draw that from far to near
            pieces.sort(Comparator.comparingDouble(Piece::distance));
            Hidden hidden = new Hidden(width, height);
            List<AtomPainter.Shape> visible = pieces.stream().filter(hidden::add).map(Piece::shape).toList();
            AtomPainter painter = new AtomPainter(width, height, Math.clamp(g.getTransform().getScaleX(), 1, 2), MIDDLE);
            Graphics2D behind = painter.background();
            behind.drawImage(background(width, height), 0, 0, null);
            behind.dispose();
            painter.paint(visible.reversed());
            painter.drawOn(g);

            for (Cloud cloud : clouds.values()) {
                cloud.glow.draw(g, width, height, camera, cloud.color, 1);
            }
            drawTexts(g, width, height, camera);
        }

        /// The background is always the same, so it is painted only once for every size of the window.
        private BufferedImage background(int width, int height) {
            if (background == null || background.getWidth() != width || background.getHeight() != height) {
                background = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = background.createGraphics();
                drawBackground(g, width, height);
                g.dispose();
            }
            return background;
        }

        private void addBall(Camera camera, List<Piece> pieces, Atom atom) {
            Seen seen = camera.look(atom.place);
            if (seen == null || seen.visible <= 0) {
                return;
            }
            double radius = kinds.get(atom.kind).radius * seen.pixelsPerMeter;
            int blur = (int) Math.round(seen.blur * (BLURS - 1));
            double soft = 0.45 * blur / (BLURS - 1.0);
            double edge = radius * (1.03 + soft);
            Rectangle2D box = new Rectangle2D.Double(seen.x - edge, seen.y - edge, 2 * edge, 2 * edge);
            double solid = seen.visible < 1 ? 0 : radius * (0.95 - soft);
            pieces.add(new Piece(seen.distance, box, solid, new AtomPainter.Ball(seen.x, seen.y, radius,
                    ball(atom.kind, blur), MOST_FOG * seen.fog, seen.visible)));
        }

        /// Half of the stick has the color of one atom, and the other half has the color of the other. You see only the part outside
        /// the balls.
        private void addStick(Camera camera, List<Piece> pieces, Bond stick) {
            Kind fromKind = kinds.get(stick.from.kind);
            Kind toKind = kinds.get(stick.to.kind);
            double length = stick.from.place.distanceTo(stick.to.place);
            double start = 0.9 * fromKind.radius / length;
            double stop = 1 - 0.9 * toKind.radius / length;
            if (start >= stop) {
                return;
            }
            Seen from = camera.look(stick.from.place.towards(stick.to.place, start));
            Seen middle = camera.look(stick.from.place.towards(stick.to.place, (start + stop) / 2));
            Seen to = camera.look(stick.from.place.towards(stick.to.place, stop));
            if (from == null || middle == null || to == null || Math.min(from.visible, to.visible) <= 0) {
                return;
            }
            double radius = 0.36 * Math.min(fromKind.radius, toKind.radius);
            addHalf(pieces, from, middle, radius, stick.from.kind);
            addHalf(pieces, to, middle, radius, stick.to.kind);
        }

        private void addHalf(List<Piece> pieces, Seen end, Seen middle, double radius, String kind) {
            double length = Math.hypot(middle.x - end.x, middle.y - end.y);
            double wide = radius * Math.max(end.pixelsPerMeter, middle.pixelsPerMeter) + 1;
            Rectangle2D box = new Rectangle2D.Double(Math.min(end.x, middle.x) - wide, Math.min(end.y, middle.y) - wide,
                    Math.abs(end.x - middle.x) + 2 * wide, Math.abs(end.y - middle.y) + 2 * wide);
            // If the stick comes toward you, its end is round
            double slope = Math.abs(end.distance - middle.distance);
            double round = radius * end.pixelsPerMeter * slope / Math.hypot(slope, length / end.pixelsPerMeter);
            pieces.add(new Piece((end.distance + middle.distance) / 2, box, 0, new AtomPainter.Stick(end.x, end.y,
                    radius * end.pixelsPerMeter, middle.x, middle.y, radius * middle.pixelsPerMeter, round,
                    shades.computeIfAbsent(kind, _ -> AtomPainter.stickShades(kinds.get(kind).color)), MOST_FOG * end.fog,
                    end.visible * (1 - 0.6 * end.blur))));
        }

        /// The pictures of a ball. They are made once for every kind, and then only made larger or smaller. That's why thousands of
        /// atoms can move.
        private List<AtomPainter.Picture> ball(String kind, int blur) {
            return balls.computeIfAbsent(kind, _ -> new HashMap<>())
                    .computeIfAbsent(blur, _ -> AtomPainter.ballPictures(kinds.get(kind).color, blur / (BLURS - 1.0)));
        }

        private void drawTexts(Graphics2D g, int width, int height, Camera camera) {
            // Darker at the top and at the bottom, so you can read the texts in front of the atoms
            Color clear = PlanetaryAnimation.transparent(BACK, 0);
            Color dark = PlanetaryAnimation.transparent(BACK, 200);
            int strip = height / 7;
            g.setPaint(new GradientPaint(0, 0, dark, 0, strip, clear));
            g.fillRect(0, 0, width, strip);
            g.setPaint(new GradientPaint(0, height - strip, clear, 0, height, dark));
            g.fillRect(0, height - strip, width, strip);
            g.setColor(PlanetaryAnimation.TEXT);
            g.setFont(PlanetaryAnimation.font(Font.PLAIN, 26));
            g.drawString(title, PlanetaryAnimation.MARGIN, PlanetaryAnimation.MARGIN + 16);
            if (!atoms.isEmpty()) {
                g.setColor(PlanetaryAnimation.SOFT_TEXT);
                g.setFont(PlanetaryAnimation.font(Font.PLAIN, 14));
                g.drawString(String.format(Locale.ENGLISH, atoms.size() == 1 ? "1 atom" : "%,d atoms", atoms.size()),
                        PlanetaryAnimation.MARGIN, PlanetaryAnimation.MARGIN + 40);
            }

            g.setFont(PlanetaryAnimation.font(Font.PLAIN, 15));
            FontMetrics metrics = g.getFontMetrics();
            List<String> legend = new ArrayList<>(names);
            legend.addAll(clouds.keySet());
            int widest = legend.stream().mapToInt(metrics::stringWidth).max().orElse(0);
            for (int i = 0; i < legend.size(); i++) {
                int x = width - PlanetaryAnimation.MARGIN - widest;
                int y = PlanetaryAnimation.MARGIN + 14 + 26 * i;
                String name = legend.get(i);
                if (kinds.containsKey(name)) {
                    PlanetaryAnimation.drawBody(g, new Point2D.Double(x - 21, y - 5), 7, kinds.get(name).color);
                } else {
                    g.setColor(clouds.get(name).color);
                    g.fill(new Ellipse2D.Double(x - 27, y - 11, 11, 11));
                }
                g.setColor(PlanetaryAnimation.TEXT);
                g.drawString(name, x, y);
            }
            drawScale(g, height, camera.pixelsPerMeter());
        }
    }

    /// A short line in the corner. It has the right length for what is in the middle.
    private static void drawScale(Graphics2D g, int height, double pixelsPerMeter) {
        double widest = 240 / pixelsPerMeter;
        Stage.LengthScale unit = Stage.LengthScale.of(widest);
        double length = SimpleAnimation.niceStep(widest / unit.meters(), 2) * unit.meters();
        double right = PlanetaryAnimation.MARGIN + length * pixelsPerMeter;
        int y = height - PlanetaryAnimation.MARGIN;
        g.setColor(PlanetaryAnimation.SOFT_TEXT);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new Line2D.Double(PlanetaryAnimation.MARGIN, y, right, y));
        g.draw(new Line2D.Double(PlanetaryAnimation.MARGIN, y - 5, PlanetaryAnimation.MARGIN, y + 5));
        g.draw(new Line2D.Double(right, y - 5, right, y + 5));
        g.setFont(PlanetaryAnimation.font(Font.PLAIN, 14));
        g.drawString(unit.text(length), PlanetaryAnimation.MARGIN, y - 12);
    }

    static void drawBackground(Graphics2D g, int width, int height) {
        g.setPaint(new RadialGradientPaint(width / 2f, height * 0.45f, Math.max(width, height) * 0.7f, new float[] {0, 1},
                new Color[] {MIDDLE, BACK}));
        g.fillRect(0, 0, width, height);
    }

    /// Where you see a place: its pixel, how far away it is, how large things are there, and how well you see it. Fog, blur and
    /// visible go from 0 to 1.
    record Seen(double x, double y, double distance, double pixelsPerMeter, double fog, double blur, double visible) {
    }

    /// Looks from outside or from between the atoms to the middle.
    final class Camera implements Glow.Eye {

        private final Flight flight;
        private final int width;
        private final int height;
        private final double far;
        private final double focus;
        private final double sinAround;
        private final double cosAround;
        private final double sinAbove = Math.sin(above);
        private final double cosAbove = Math.cos(above);

        Camera(Flight flight, int width, int height) {
            this.flight = flight;
            this.width = width;
            this.height = height;
            far = flight.cameraDistance();
            focus = Math.min(width, height) / 2.0 / HALF_VIEW;
            double angle = around + turnPerSecond * flight.seconds;
            sinAround = Math.sin(angle);
            cosAround = Math.cos(angle);
        }

        /// How large one meter is on the screen, for what is in the middle.
        double pixelsPerMeter() {
            return focus / far;
        }

        /// @return null if it is behind the camera
        Seen look(Place place) {
            double x = place.x - flight.middle.x;
            double y = place.y - flight.middle.y;
            double z = place.z - flight.middle.z;
            double outward = x * cosAround + y * sinAround;
            double distance = far - outward * cosAbove - z * sinAbove;
            if (distance <= GONE_FROM * far) {
                return null;
            }
            double pixels = focus / distance;
            double right = y * cosAround - x * sinAround;
            double up = z * cosAbove - outward * sinAbove;
            double close = distance / far;
            double fog = Math.clamp((distance - far + 0.3 * flight.size) / (1.3 * flight.size + 0.6 * far), 0, 1);
            double blur = Math.clamp((SHARP_FROM - close) / (SHARP_FROM - GONE_FROM), 0, 1);
            double visible = Math.clamp((close - GONE_FROM) / (0.3 * (SHARP_FROM - GONE_FROM)), 0, 1);
            return new Seen(width / 2.0 + panRight + right * pixels, height / 2.0 + panDown - up * pixels, distance, pixels, fog,
                    blur, visible);
        }

        @Override
        public boolean see(double x, double y, double z, double[] pixel) {
            Seen seen = look(new Place(x, y, z));
            if (seen == null) {
                return false;
            }
            pixel[0] = seen.x;
            pixel[1] = seen.y;
            return true;
        }
    }
}
