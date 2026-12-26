package jquanta.common.maps;

import jquanta.common.charts.Slider;
import org.djunits.quantity.Length;
import org.jxmapviewer.cache.LocalCache;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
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
/// on both sides of the route, and with [#addPlace] a dot with a name. [#addArea] fills a [GeoPolygon], such as a town, and
/// [#addGrid] gives every cell of a [GeoGrid] the color of its number.
///
/// The map begins where everything fits. You can drag it, and zoom with the wheel of your mouse, a double click or the
/// buttons. The keyboard works too: the arrows, + and -, and 0 to see everything again.
///
/// With [#addSlider], you change a grid or an information text while you look at the map.
///
/// With addInfo, you get a panel on the right side, with the numbers that belong to your map. With [#addSource], you thank the
/// makers of your data.
///
/// You need internet for the map behind the lines. Without a token, it is OpenStreetMap. With a token of Mapbox, it is
/// Mapbox Outdoors: put it in the environment variable MAPBOX_ACCESS_TOKEN, or in a file .env in the folder of your
/// project, as `MAPBOX_ACCESS_TOKEN=pk...`. The README of JQuanta Common tells how to get one:
/// https://github.com/jquanta/jquanta-common#maps.
public final class SimpleMap {

    static final Color[] COLORS = {
            new Color(0xC8452F), new Color(0x1F5FA8), new Color(0x2F8F4E), new Color(0x8E44AD), new Color(0xD98200), Color.DARK_GRAY
    };

    private static final ProjectedShapes MERCATOR = new ProjectedShapes(new MapProjection.Mercator());

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final List<MapView.Layer> grids = new ArrayList<>();
    private final List<MapView.Layer> areas = new ArrayList<>();
    private final List<MapView.Layer> zones = new ArrayList<>();
    private final List<MapView.Layer> lines = new ArrayList<>();
    private final List<MapView.Layer> places = new ArrayList<>();
    private final List<InfoPanel.Info> infos = new ArrayList<>();
    private final List<MapSource.Link> sources = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();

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

    /// Adds an area, with the next color. You can still read the map through it.
    public void addArea(String name, GeoPolygon area) {
        addArea(name, area, nextColor());
    }

    /// Adds an area with a color that you choose, such as the color of a party.
    public void addArea(String name, GeoPolygon area, Color color) {
        notShownYet();
        areas.add(MapView.Layer.area(name, area, color, MERCATOR));
    }

    /// Adds a grid: every cell gets the color of its number, and a cell without a number stays empty. The legend shows the
    /// scale.
    public void addGrid(String name, GeoGrid grid, ColorScale scale) {
        addGrid(name, () -> grid, scale);
    }

    /// Adds a grid that changes with a slider. The map asks for the grid at the start, and again after every change of a
    /// slider. The numbers can change, but the grid stays at the same place:
    ///
    /// ```
    /// Slider sea = map.addSlider("Sea", 0, 8, 2, "m");
    /// map.addGrid("Water", () -> water(sea.value()), scale);
    /// ```
    public void addGrid(String name, Supplier<GeoGrid> grid, ColorScale scale) {
        notShownYet();
        GridPainter painter = new GridPainter(grid, scale);
        grids.add(new MapView.Layer(name, painter.shape(), null, MapView.Kind.GRID, null, painter));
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

    /// Adds a piece of information that changes with a slider, such as the area that is under water.
    public void addInfo(String name, Supplier<String> text) {
        notShownYet();
        infos.add(new InfoPanel.Info(name, text));
    }

    /// Adds a slider below the map, for a grid or an information text that changes with it. You can add 2 sliders.
    ///
    /// @param name  what it changes, such as "Sea"
    /// @param from  the value at the left side
    /// @param to    the value at the right side
    /// @param start the value at the start
    /// @param unit  the unit after the value, such as "m", or an empty text
    public Slider addSlider(String name, double from, double to, double start, String unit) {
        notShownYet();
        if (sliders.size() == 2) {
            throw new IllegalStateException("A map has room for 2 sliders, and this one has 2 already.");
        }
        Slider slider = new Slider(name, from, to, start, unit);
        sliders.add(slider);
        return slider;
    }

    /// Thanks the makers of your data, at the bottom of the map. Many licenses ask for this. You can click on it. The makers of
    /// the map itself are always there already.
    ///
    /// @param text    such as "© CBS"
    /// @param address the page of the makers, such as "https://www.cbs.nl"
    public void addSource(String text, String address) {
        notShownYet();
        sources.add(MapSource.Link.toData(text, address));
    }

    private Color nextColor() {
        return COLORS[(areas.size() + lines.size() + zones.size() + places.size()) % COLORS.length];
    }

    /// The grids and areas come first, and then the zones, so that they never hide a line. The lines follow, and the places last, so that you can always see them.
    private List<MapView.Layer> layers() {
        List<MapView.Layer> layers = new ArrayList<>(grids);
        layers.addAll(areas);
        layers.addAll(zones);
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
        MapPanel panel = new MapPanel(layers(), folder, sources);
        panel.setPreferredSize(new Dimension(1000, 750));
        JFrame window = new JFrame(title);
        window.add(panel);
        InfoPanel information = new InfoPanel(infos);
        if (!infos.isEmpty()) {
            window.add(InfoPanel.withScrollBar(information), BorderLayout.EAST);
        }
        if (!sliders.isEmpty()) {
            JPanel controls = new JPanel(new WrappingRow(FlowLayout.CENTER, 24, 8));
            for (Slider slider : sliders) {
                controls.add(slider.createControl());
                slider.whenChanged(() -> {
                    grids.forEach(layer -> layer.grid().refresh());
                    information.refresh();
                    panel.repaint();
                });
            }
            window.add(controls, BorderLayout.SOUTH);
        }
        window.pack();
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        window.setLocationRelativeTo(null);
        panel.start(token);
        return window;
    }

    /// For the tests: the same map, without a window.
    MapPanel panel(int width, int height, MapSource source, LocalCache tiles) {
        MapPanel panel = new MapPanel(layers(), TileStore.FOLDER, sources);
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
