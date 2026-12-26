package jquanta.common.maps;

import jquanta.common.charts.Slider;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.quantity.Speed;
import org.jxmapviewer.cache.LocalCache;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import javax.swing.*;

/// A map on which things move, in three steps: create it, add what moves, show it. It works like [SimpleMap].
///
/// ```
/// MapAnimation map = new MapAnimation("A ship");
/// map.addPoint("Ship", Duration.ofSi(0), new GeoPlace(52.0, 3.0));
/// map.addPoint("Ship", new Duration(6, Duration.Unit.h), new GeoPlace(52.5, 4.5));
/// map.show();
/// ```
///
/// There are three kinds of things that move:
///
/// - [#addPoint] gives a place at a time, such as the positions of a ship. Between two times, it goes in a straight line.
/// - [#addMover] gives a formula that tells where something is at every time, such as a boat that drifts with the
///   current. A slider in the formula changes it while it plays.
/// - [#addRing] is a ring that grows from a place with a fixed speed, such as the waves of an earthquake.
///
/// Everything that moves leaves a thin line behind it. Routes, zones and places that stay where they are come from
/// [#addCorridor], [#addBuffer] and [#addPlace], like on a [SimpleMap].
///
/// The whole animation plays in 20 seconds, however long it takes in reality. Use [#setPlayingTime] for another time.
public final class MapAnimation {

    private static final int MILLISECONDS_PER_PICTURE = 16;
    /// A formula is followed with this many points, for its line and for the place where the map starts.
    private static final int SAMPLES = 300;

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final List<MapView.Layer> zones = new ArrayList<>();
    private final List<MapView.Layer> lines = new ArrayList<>();
    private final List<MapView.Layer> places = new ArrayList<>();
    private int colorCount;
    /// The color of every thing that moves, by its name.
    private final Map<String, Color> colors = new LinkedHashMap<>();
    private final Map<String, List<Moment>> tracks = new LinkedHashMap<>();
    private final Map<String, Function<Duration, GeoPlace>> movers = new LinkedHashMap<>();
    private final List<Ring> rings = new ArrayList<>();
    private double duration = Double.NaN;
    private double playingSeconds = 20;
    private final List<Slider> sliders = new ArrayList<>();

    /// A new, empty map. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    public MapAnimation(String title) {
        this.title = title;
    }

    /// Adds a route that stays where it is. It becomes a line on the map, and its name is in the legend.
    public void addCorridor(String name, GeoCorridor corridor) {
        notShownYet();
        lines.add(new MapView.Layer(name, Shapes.line(corridor), nextColor(), MapView.Kind.LINE));
    }

    /// Adds a zone that stays where it is: everything closer to the route than this distance.
    public void addBuffer(String name, GeoCorridor corridor, Length distance) {
        notShownYet();
        double meters = distance.si();
        if (!(meters > 0 && Double.isFinite(meters))) {
            throw new IllegalArgumentException("A zone needs a distance larger than 0, not " + distance);
        }
        zones.add(new MapView.Layer(name, Shapes.zone(corridor, meters), nextColor(), MapView.Kind.ZONE));
    }

    /// Adds a place that stays where it is: a dot, with its name next to it.
    public void addPlace(String name, GeoPlace place) {
        notShownYet();
        places.add(new MapView.Layer(name, Shapes.place(place), nextColor(), MapView.Kind.PLACE));
    }

    /// Adds a moment to the thing with this name: at this time, it is at this place. The first time you use a name, a new
    /// thing is created. Between two moments, it goes in a straight line, the short way around the Earth.
    public void addPoint(String name, Duration time, GeoPlace place) {
        notShownYet();
        if (!Double.isFinite(time.si)) {
            throw new IllegalArgumentException("The map can't show " + name + " after " + time
                    + ". Is there a division by 0 in your program?");
        }
        if (movers.containsKey(name)) {
            throw new IllegalArgumentException("There is a mover with the name " + name + " already.");
        }
        List<Moment> track = tracks.computeIfAbsent(name, _ -> new ArrayList<>());
        if (!track.isEmpty() && time.si < track.getLast().seconds()) {
            throw new IllegalArgumentException("The time of " + name + " goes back from " + seconds(track.getLast().seconds())
                    + " to " + seconds(time.si) + ". Does another thing have the same name?");
        }
        colors.computeIfAbsent(name, _ -> nextColor());
        track.add(new Moment(time.si, place));
    }

    /// Adds something that moves by a formula: it gets the time since the start, and gives the place at that time.
    public void addMover(String name, Function<Duration, GeoPlace> where) {
        notShownYet();
        if (tracks.containsKey(name) || movers.containsKey(name)) {
            throw new IllegalArgumentException("There is something with the name " + name + " already.");
        }
        colors.put(name, nextColor());
        movers.put(name, where);
    }

    /// Adds a ring that grows from the center with this speed, from the start time on. It is the edge of everything that
    /// the wave has reached, measured over the round Earth.
    public void addRing(String name, GeoPlace center, Duration start, Speed speed) {
        notShownYet();
        if (!(speed.si > 0) || !Double.isFinite(speed.si)) {
            throw new IllegalArgumentException("A ring needs a speed of more than 0, not " + speed + ".");
        }
        if (!Double.isFinite(start.si)) {
            throw new IllegalArgumentException("A ring can't start after " + start + ". Is there a division by 0 in your "
                    + "program?");
        }
        rings.add(new Ring(name, center, start.si, speed.si, nextColor()));
    }

    /// How long the animation takes in reality. Without it, it lasts until the last moment of [#addPoint]. With a mover
    /// or a ring, you need it.
    public void setDuration(Duration duration) {
        notShownYet();
        if (!(duration.si > 0) || !Double.isFinite(duration.si)) {
            throw new IllegalArgumentException("The duration must be more than 0, and not " + duration + ".");
        }
        this.duration = duration.si;
    }

    /// How long the whole animation plays on the screen. It is 20 seconds if you don't set it.
    public void setPlayingTime(Duration time) {
        notShownYet();
        if (!(time.si > 0) || !Double.isFinite(time.si)) {
            throw new IllegalArgumentException("The playing time must be more than 0, and not " + time + ".");
        }
        this.playingSeconds = time.si;
    }

    /// Adds a slider below the map. Read its value in a mover: a change works at once. You can add 2 sliders.
    ///
    /// @param name  what it changes, such as "Wind"
    /// @param from  the value at the left side
    /// @param to    the value at the right side
    /// @param start the value at the start
    /// @param unit  the unit after the value, such as "km/h", or an empty text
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

    /// The next color: every route, zone, place, ring and moving thing gets its own.
    private Color nextColor() {
        return SimpleMap.COLORS[colorCount++ % SimpleMap.COLORS.length];
    }

    /// Opens a window with the map, and plays the animation. When all windows are closed and your main method is done, the
    /// program stops.
    ///
    /// Add everything before this. After it, the animation doesn't change anymore, so a change is an
    /// [IllegalStateException].
    public void show() {
        check();
        shown = true;
        MapboxToken token = MapboxToken.find();
        SwingUtilities.invokeLater(() -> {
            JFrame window = window(token, TileStore.FOLDER);
            window.setVisible(true);
        });
    }

    private void check() {
        if (tracks.isEmpty() && movers.isEmpty() && rings.isEmpty()) {
            throw new IllegalStateException("There is nothing that moves yet. First add points, a mover or a ring.");
        }
        if (Double.isNaN(duration) && !(movers.isEmpty() && rings.isEmpty())) {
            throw new IllegalStateException("A mover or a ring can go on forever. Tell the map how long it plays, with "
                    + "setDuration.");
        }
    }

    /// The window with the map, before you see it. The tests give it another folder for the tiles.
    JFrame window(MapboxToken token, Path folder) {
        check();
        shown = true;
        Model model = new Model();
        MapPanel panel = new MapPanel(model.layers(), folder);
        panel.setPreferredSize(new Dimension(1000, 750));
        Player player = new Player(model, panel);
        JFrame window = new JFrame(title);
        window.add(panel);
        window.add(player.controls(), BorderLayout.SOUTH);
        window.pack();
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        window.setLocationRelativeTo(null);
        panel.start(token);
        player.play();
        return window;
    }

    /// For the tests: the map at this moment, without a window.
    MapPanel panel(int width, int height, MapSource source, LocalCache tiles, double seconds) {
        check();
        Model model = new Model();
        MapPanel panel = new MapPanel(model.layers());
        model.seconds = seconds;
        panel.map.setOverlay(model::draw);
        panel.start(source, tiles, width, height);
        return panel;
    }

    /// For the tests: a picture of it.
    BufferedImage createImage(int width, int height, MapSource source, LocalCache tiles, double seconds) {
        MapPanel panel = panel(width, height, source, tiles, seconds);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setClip(0, 0, width, height);
        panel.paint(graphics);
        graphics.dispose();
        return image;
    }

    /// For the tests.
    Model model() {
        check();
        return new Model();
    }

    private static String seconds(double seconds) {
        return String.format(Locale.ENGLISH, "%.6g s", seconds);
    }

    /// A place at a time.
    private record Moment(double seconds, GeoPlace place) {
    }

    /// A ring that grows from a center.
    private record Ring(String name, GeoPlace center, double start, double speed, Color color) {

        /// How far the wave has come at this time, in meters. Half the Earth around is as far as it can go.
        double radius(double seconds) {
            return Math.min(Math.PI * Mercator.EARTH_RADIUS * 0.999, Math.max(0, (seconds - start) * speed));
        }
    }

    /// Everything that moves, at one moment.
    class Model {

        double seconds;

        /// When it ends: the duration, or the last moment of all points.
        double end() {
            if (!Double.isNaN(duration)) {
                return duration;
            }
            return tracks.values().stream().mapToDouble(track -> track.getLast().seconds()).max().orElse(0);
        }

        /// Where the thing with this name is at this time.
        GeoPlace placeAt(String name, double time) {
            Function<Duration, GeoPlace> mover = movers.get(name);
            if (mover != null) {
                GeoPlace place = mover.apply(Duration.ofSi(time));
                if (place == null) {
                    throw new IllegalArgumentException("The mover " + name + " has no place after " + seconds(time) + ".");
                }
                return place;
            }
            List<Moment> track = tracks.get(name);
            Moment before = track.getFirst();
            for (Moment moment : track) {
                if (moment.seconds() > time) {
                    if (moment == before) {
                        return before.place();
                    }
                    double part = Math.max(0, (time - before.seconds()) / (moment.seconds() - before.seconds()));
                    return between(before.place(), moment.place(), part);
                }
                before = moment;
            }
            return before.place();
        }

        /// The layers of the map: what stays, and a place in the legend for what moves.
        List<MapView.Layer> layers() {
            List<MapView.Layer> layers = new ArrayList<>(zones);
            layers.addAll(lines);
            layers.addAll(places);
            for (String name : names()) {
                layers.add(new MapView.Layer(name, path(name, end()), colors.get(name), MapView.Kind.MOVING));
            }
            for (Ring ring : rings) {
                layers.add(new MapView.Layer(ring.name(), Shapes.ring(ring.center(), ring.radius(end())), ring.color(),
                        MapView.Kind.MOVING));
            }
            return layers;
        }

        private List<String> names() {
            List<String> names = new ArrayList<>(tracks.keySet());
            names.addAll(movers.keySet());
            return names;
        }

        /// The way that a thing has gone until this time, in the coordinates of Mercator.
        Path2D path(String name, double time) {
            List<Double> times = new ArrayList<>();
            List<Moment> track = tracks.get(name);
            if (track != null) {
                for (Moment moment : track) {
                    if (moment.seconds() < time) {
                        times.add(moment.seconds());
                    }
                }
            } else {
                double step = Math.max(end(), 1e-9) / SAMPLES;
                for (int i = 0; i * step < time; i++) {
                    times.add(i * step);
                }
            }
            times.add(time);
            Path2D path = new Path2D.Double();
            double previous = Double.NaN;
            for (double moment : times) {
                GeoPlace place = placeAt(name, moment);
                double x = Mercator.x(place.longitude());
                if (!Double.isNaN(previous)) {
                    // The short way around the Earth, also when that crosses the edge of the map
                    x -= Math.rint(x - previous);
                    path.lineTo(x, Mercator.y(place.latitude()));
                } else {
                    path.moveTo(x, Mercator.y(place.latitude()));
                }
                previous = x;
            }
            return path;
        }

        /// Draws everything that moves at this moment.
        void draw(Graphics2D g, AffineTransform toScreen) {
            for (Ring ring : rings) {
                double radius = ring.radius(seconds);
                if (seconds < ring.start() || radius == 0) {
                    continue;
                }
                Shape shape = toScreen.createTransformedShape(Shapes.ring(ring.center(), radius));
                if (!Shapes.aroundPole(ring.center(), radius)) {
                    g.setColor(MapView.withAlpha(ring.color(), 45));
                    g.fill(shape);
                }
                g.setColor(MapView.withAlpha(Color.WHITE, 200));
                g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(shape);
                g.setColor(ring.color());
                g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(shape);
            }
            for (String name : names()) {
                Color color = colors.get(name);
                Path2D path = path(name, seconds);
                g.setColor(MapView.withAlpha(color, 170));
                g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(toScreen.createTransformedShape(path));
                Point2D now = toScreen.transform(path.getCurrentPoint(), null);
                MapView.drawDot(g, now.getX(), now.getY(), color, 8);
                MapView.drawName(g, name, now.getX() + 13, now.getY() + 5);
            }
        }
    }

    /// The place at this part of the way from one place to another, the short way around the Earth.
    static GeoPlace between(GeoPlace from, GeoPlace to, double part) {
        double east = Math.IEEEremainder(to.longitude() - from.longitude(), 360);
        double longitude = Math.IEEEremainder(from.longitude() + part * east, 360);
        return new GeoPlace(from.latitude() + part * (to.latitude() - from.latitude()), longitude);
    }

    /// Plays the animation on the map: a moment for every picture, from the clock of the computer.
    final class Player {

        final Timer timer;
        private final Model model;
        private final MapPanel panel;
        final JLabel clock = new JLabel();
        final JButton pause = new JButton("Pause");
        long start;
        private double startSeconds;

        Player(Model model, MapPanel panel) {
            this.model = model;
            this.panel = panel;
            timer = new Timer(MILLISECONDS_PER_PICTURE, tick -> next(System.nanoTime()));
            panel.map.setOverlay(model::draw);
            pause.setFocusable(false);
            pause.addActionListener(click -> pauseOrGoOn());
            clock.setFont(clock.getFont().deriveFont(Font.BOLD, 16f));
            clock.setPreferredSize(new Dimension(150, 24));
        }

        /// The bar below the map: the clock, the buttons and the sliders.
        JPanel controls() {
            JButton again = new JButton("Again");
            again.setFocusable(false);
            again.addActionListener(click -> play());
            JPanel controls = new JPanel(new WrappingRow(FlowLayout.CENTER, 12, 6));
            controls.add(clock);
            controls.add(again);
            controls.add(pause);
            sliders.forEach(slider -> controls.add(slider.createControl()));
            return controls;
        }

        void play() {
            start = System.nanoTime();
            startSeconds = 0;
            show(0);
            pause.setText("Pause");
            timer.start();
        }

        void pauseOrGoOn() {
            if (timer.isRunning()) {
                timer.stop();
                pause.setText("Go on");
            } else if (model.seconds < model.end()) {
                startSeconds = model.seconds;
                start = System.nanoTime();
                pause.setText("Pause");
                timer.start();
            }
        }

        /// Goes to the moment that belongs to this time on the clock of the computer, in nanoseconds.
        void next(long now) {
            double pace = model.end() / playingSeconds;
            double seconds = Math.min(model.end(), startSeconds + (now - start) / 1e9 * pace);
            show(seconds);
            if (seconds >= model.end()) {
                timer.stop();
            }
        }

        private void show(double seconds) {
            model.seconds = seconds;
            clock.setText(clock(seconds));
            panel.map.repaint();
        }

        /// A moment in a unit that fits it: 12.50 s, 4 min 05 s, 3 h 20 min or 12.5 days.
        static String clock(double seconds) {
            if (seconds < 60) {
                return String.format(Locale.ENGLISH, "%.2f s", seconds);
            } else if (seconds < 3600) {
                return String.format(Locale.ENGLISH, "%d min %02d s", (long) (seconds / 60), (long) (seconds % 60));
            } else if (seconds < 2 * 86400) {
                return String.format(Locale.ENGLISH, "%d h %02d min", (long) (seconds / 3600), (long) (seconds % 3600 / 60));
            }
            return String.format(Locale.ENGLISH, "%.1f days", seconds / 86400);
        }
    }
}
