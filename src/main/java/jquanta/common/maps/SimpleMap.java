package jquanta.common.maps;

import org.djunits.quantity.Length;
import org.jxmapviewer.cache.LocalCache;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/// Makes a map in three steps: create it, add routes and places, show it. You don't need to know how it works to use it.
///
/// ```
/// SimpleMap map = new SimpleMap("My map");
/// map.addCorridor("My route", corridor);
/// map.addPlace("Start", new GeoPlace(52.09, 5.12));
/// map.show();
/// ```
///
/// A route is a [GeoCorridor]: a list of places, with [#addCorridor] it becomes a line. With [#addBuffer], you get a zone
/// on both sides of the route, and with [#addPlace] a dot with a name. The map begins where everything fits. You can
/// drag it, and zoom with the wheel of your mouse, a double click or the buttons. The keyboard works too: the arrows,
/// + and -, and 0 to see everything again.
///
/// With addInfo, you get a panel on the right side, with the numbers that belong to your map.
///
/// You need internet for the map behind the lines. Without a token, it is OpenStreetMap. With a token of Mapbox, it is
/// Mapbox Outdoors: put it in the environment variable MAPBOX_ACCESS_TOKEN, or in a file .env in the folder of your
/// project, as `MAPBOX_ACCESS_TOKEN=pk...`. The README of JQuanta Common tells how to get one:
/// https://github.com/jquanta/jquanta-common#maps.
public final class SimpleMap {

    static final Color[] COLORS = {
            new Color(0xC8452F), new Color(0x1F5FA8), new Color(0x2F8F4E), new Color(0x8E44AD), new Color(0xD98200), Color.DARK_GRAY
    };

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final List<MapView.Layer> zones = new ArrayList<>();
    private final List<MapView.Layer> lines = new ArrayList<>();
    private final List<MapView.Layer> places = new ArrayList<>();
    private final List<InfoPanel.Info> infos = new ArrayList<>();

    /// A new, empty map. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    public SimpleMap(String title) {
        this.title = title;
    }

    /// Adds a route. It becomes a line on the map, and its name is in the legend.
    public void addCorridor(String name, GeoCorridor corridor) {
        notShownYet();
        lines.add(new MapView.Layer(name, Shapes.line(corridor), nextColor(), MapView.Kind.LINE));
    }

    /// Adds a zone: everything closer to the route than this distance, on both sides and around the ends.
    public void addBuffer(String name, GeoCorridor corridor, Length distance) {
        notShownYet();
        double meters = distance.si();
        if (!(meters > 0 && Double.isFinite(meters))) {
            throw new IllegalArgumentException("A zone needs a distance larger than 0, not " + distance);
        }
        zones.add(new MapView.Layer(name, Shapes.zone(corridor, meters), nextColor(), MapView.Kind.ZONE));
    }

    /// Adds a place: a dot, with its name next to it.
    public void addPlace(String name, GeoPlace place) {
        notShownYet();
        places.add(new MapView.Layer(name, Shapes.place(place), nextColor(), MapView.Kind.PLACE));
    }

    /// Adds a piece of information to the panel on the right side, such as "Length" with "26.2 km". Without any
    /// information, there is no panel.
    public void addInfo(String name, String text) {
        notShownYet();
        infos.add(new InfoPanel.Info(name, text));
    }

    private Color nextColor() {
        return COLORS[(lines.size() + zones.size() + places.size()) % COLORS.length];
    }

    /// The zones come first, so that they never hide a line, and the places last, so that you can always see them.
    private List<MapView.Layer> layers() {
        List<MapView.Layer> layers = new ArrayList<>(zones);
        layers.addAll(lines);
        layers.addAll(places);
        return layers;
    }

    private void notShownYet() {
        if (shown) {
            throw new IllegalStateException("This map is shown already, so it can't change anymore. "
                    + "Add everything before show().");
        }
    }

    /// Opens a window with the map. When all windows are closed and your main method is done, the program stops.
    ///
    /// Add everything before this. After it, the map doesn't change anymore, so a change is an
    /// [IllegalStateException].
    public void show() {
        shown = true;
        MapboxToken token = MapboxToken.find();
        SwingUtilities.invokeLater(() -> window(token, TileStore.FOLDER).setVisible(true));
    }

    /// The window with the map, before you see it. The tests give it another folder for the tiles.
    JFrame window(MapboxToken token, Path folder) {
        shown = true;
        MapPanel panel = new MapPanel(layers(), folder);
        panel.setPreferredSize(new Dimension(1000, 750));
        JFrame window = new JFrame(title);
        window.add(panel);
        if (!infos.isEmpty()) {
            window.add(InfoPanel.withScrollBar(infos), BorderLayout.EAST);
        }
        window.pack();
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        window.setLocationRelativeTo(null);
        panel.start(token);
        return window;
    }

    /// For the tests: the same map, without a window.
    MapPanel panel(int width, int height, MapSource source, LocalCache tiles) {
        MapPanel panel = new MapPanel(layers());
        panel.start(source, tiles, width, height);
        return panel;
    }

    /// For the tests: a picture of it.
    BufferedImage createImage(int width, int height, MapSource source, LocalCache tiles) {
        MapPanel panel = panel(width, height, source, tiles);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setClip(0, 0, width, height);
        panel.paint(graphics);
        graphics.dispose();
        return image;
    }
}
