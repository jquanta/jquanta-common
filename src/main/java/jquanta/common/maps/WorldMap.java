package jquanta.common.maps;

import org.djunits.quantity.Length;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;
import javax.swing.*;

/// A map of the whole world, with buttons to change the [MapProjection] while you look. So you see what each way to make the
/// round Earth flat does with the same land. It works without internet.
///
/// ```
/// WorldMap map = new WorldMap("How large is Greenland?");
/// map.setLand(GeoPolygon.fromResource("/areas/land.csv"));
/// map.addArea("Greenland", greenland);
/// map.addPlace("Utrecht", new GeoPlace(52.09, 5.12));
/// map.show();
/// ```
///
/// It has no coastlines of its own: give them with [#setLand]. Without land, you see only the lines of latitude and longitude,
/// one for every 30 degrees.
///
/// A [SimpleMap] shows roads and towns, and you can zoom in. But it only knows the projection of Mercator.
public final class WorldMap {

    /// Something on the map. Its shape is another one in every projection.
    private record Item(MapView.Kind kind, Function<ProjectedShapes, MapView.Layer> layer) {
    }

    private final String title;
    private boolean shown;
    private GeoPolygon land;
    /// The part of the Earth that you see, or null for all of it.
    private GeoBounds view;
    /// The projection that you see first.
    private String start = "Mercator";
    private final Map<String, MapProjection> projections = new LinkedHashMap<>();
    private final List<Item> items = new ArrayList<>();
    private final List<InfoPanel.Info> infos = new ArrayList<>();
    private final List<MapSource.Link> sources = new ArrayList<>();

    /// A new map with buttons for the projections of Mercator, equal area and equirectangular. Nothing is shown until you call
    /// [#show()].
    ///
    /// @param title the title of the window
    public WorldMap(String title) {
        this.title = title;
        projections.put("Mercator", new MapProjection.Mercator());
        projections.put("Equal area", new MapProjection.EqualArea());
        projections.put("Equirectangular", new MapProjection.Equirectangular());
    }

    /// Adds a button for another projection, such as a map with your own town in the middle:
    ///
    /// ```
    /// map.addProjection("From Utrecht", new MapProjection.AzimuthalEquidistant(new GeoPlace(52.09, 5.12)));
    /// ```
    ///
    /// @param name the text on the button
    /// @throws IllegalArgumentException if there is a button with this name already
    public void addProjection(String name, MapProjection projection) {
        notShownYet();
        if (projections.putIfAbsent(name, projection) != null) {
            throw new IllegalArgumentException("There is a button with the name \"" + name + "\" already");
        }
    }

    /// The projection that you see first, before you press a button. Without this, it is Mercator.
    ///
    /// @param name the text on the button
    /// @throws IllegalArgumentException if there is no button with this name
    public void startWith(String name) {
        notShownYet();
        if (!projections.containsKey(name)) {
            throw new IllegalArgumentException("There is no button with the name \"" + name + "\". There are: "
                    + String.join(", ", projections.keySet()));
        }
        start = name;
    }

    /// Shows only a part of the Earth, as large as possible, such as one country:
    ///
    /// ```
    /// map.setView(country.bounds());
    /// ```
    public void setView(GeoBounds view) {
        notShownYet();
        this.view = view;
    }

    /// The land of the Earth, behind everything else.
    public void setLand(GeoPolygon land) {
        notShownYet();
        this.land = land;
    }

    /// Adds a route. Between two places of it, the line goes the shortest way over the round Earth.
    public void addCorridor(String name, GeoCorridor corridor) {
        add(MapView.Kind.LINE, (shapes, color) ->
                new MapView.Layer(name, shapes.line(corridor.places()), color, MapView.Kind.LINE));
    }

    /// Adds an area. You can still see the land through it.
    public void addArea(String name, GeoPolygon area) {
        add(MapView.Kind.AREA, (shapes, color) -> MapView.Layer.area(name, area, color, shapes));
    }

    /// Adds an area with a color that you choose, such as the color of the party that won there. With this, you can color every
    /// town or county of a country: areas with the same name and the same color have one line in the legend.
    public void addArea(String name, GeoPolygon area, Color color) {
        notShownYet();
        items.add(new Item(MapView.Kind.REGION, shapes -> MapView.Layer.region(name, area, color, shapes)));
    }

    /// Adds circles all over the Earth, one for every 30 degrees of latitude and 60 degrees of longitude. On the real Earth, all
    /// of them are equally large, and round. So on the map, you see how it stretches every place. Nicolas Auguste Tissot
    /// thought of this in the 19th century.
    ///
    /// @param radius of each circle, at most 1500 km. 500 km is a good start
    /// @throws IllegalArgumentException if the radius is not larger than 0, or larger than 1500 km
    public void addCircles(String name, Length radius) {
        if (!(radius.si() > 0 && radius.si() <= 1_500_000)) {
            throw new IllegalArgumentException("The radius of the circles is between 0 and 1500 km, not " + radius);
        }
        addArea(name, IntStream.rangeClosed(-2, 2).boxed()
                .flatMap(row -> IntStream.range(0, 6).mapToObj(column -> new GeoPlace(30 * row, 60 * column - 150)))
                .map(center -> GeoPolygon.circle(center, radius)).reduce(GeoPolygon::and).orElseThrow());
    }

    /// Adds a place: a dot, with its name next to it.
    public void addPlace(String name, GeoPlace place) {
        add(MapView.Kind.PLACE, (shapes, color) ->
                new MapView.Layer(name, shapes.line(List.of(place, place)), color, MapView.Kind.PLACE));
    }

    /// Adds a piece of information to the panel on the right side, such as "Distance" with "7720 km".
    public void addInfo(String name, String text) {
        notShownYet();
        infos.add(new InfoPanel.Info(name, text));
    }

    /// Thanks the makers of your data, at the bottom of the window. Many licenses ask for this. You can click on it.
    ///
    /// @param text    such as "Made with Natural Earth"
    /// @param address the page of the makers, such as "https://www.naturalearthdata.com"
    public void addSource(String text, String address) {
        notShownYet();
        sources.add(MapSource.Link.toData(text, address));
    }

    private interface Maker {
        MapView.Layer layer(ProjectedShapes shapes, Color color);
    }

    private void add(MapView.Kind kind, Maker maker) {
        notShownYet();
        Color color = SimpleMap.COLORS[items.size() % SimpleMap.COLORS.length];
        items.add(new Item(kind, shapes -> maker.layer(shapes, color)));
    }

    private void notShownYet() {
        if (shown) {
            throw new IllegalStateException("This map is shown already, so it can't change anymore. "
                    + "Add everything before show().");
        }
    }

    /// Opens a window with the map. When all windows are closed and your main method is done, the program stops.
    ///
    /// Add everything before this. After it, the map doesn't change anymore, so a change is an [IllegalStateException].
    public void show() {
        shown = true;
        SwingUtilities.invokeLater(() -> window().setVisible(true));
    }

    /// The window with the map, before you see it.
    JFrame window() {
        shown = true;
        JFrame window = new JFrame(title);
        window.add(panel());
        if (!infos.isEmpty()) {
            window.add(InfoPanel.withScrollBar(infos), BorderLayout.EAST);
        }
        window.pack();
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        window.setLocationRelativeTo(null);
        return window;
    }

    WorldPanel panel() {
        // Areas first, so that they never hide a line, and the places last, so that you can always see them
        List<Function<ProjectedShapes, MapView.Layer>> layers = new ArrayList<>();
        for (MapView.Kind kind : List.of(MapView.Kind.REGION, MapView.Kind.AREA, MapView.Kind.LINE, MapView.Kind.PLACE)) {
            items.stream().filter(item -> item.kind == kind).forEach(item -> layers.add(item.layer));
        }
        return new WorldPanel(projections, start, view, land, layers, sources);
    }

    /// For the tests: a picture of only the map, in one of the projections.
    BufferedImage createImage(int width, int height, String projection) {
        WorldPanel panel = panel();
        panel.choose(projection);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setClip(0, 0, width, height);
        panel.map.setSize(width, height);
        panel.map.paint(graphics);
        graphics.dispose();
        return image;
    }
}
