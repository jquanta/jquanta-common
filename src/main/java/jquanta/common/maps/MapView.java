package jquanta.common.maps;

import org.jxmapviewer.JXMapViewer;
import org.jxmapviewer.cache.LocalCache;
import org.jxmapviewer.input.PanMouseInputListener;
import org.jxmapviewer.viewer.DefaultTileFactory;
import org.jxmapviewer.viewer.GeoPosition;
import org.jxmapviewer.viewer.Tile;
import org.jxmapviewer.viewer.TileFactoryInfo;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/// The map itself, without anything around it: the tiles, and the lines and zones on top of them. You can drag it, and
/// zoom with the wheel or a double click.
///
/// JXMapViewer2 does the hard part. The zoom level 0 is the closest one, and a larger number is farther away.
class MapView extends JXMapViewer {

    /// JXMapViewer2 writes a page of text for every tile that doesn't come. Our own window has a clear message.
    private static final Logger QUIET = Logger.getLogger("org.jxmapviewer");

    static {
        QUIET.setLevel(Level.OFF);
    }

    /// Something to draw. The shape is in the coordinates of Mercator, or of another projection on a [WorldMap].
    ///
    /// @param shape the line, the zone, the place, or the line around an area or a grid
    /// @param fill  what to fill for an area, see [ProjectedShapes#area]. For something else, it is null
    /// @param grid  the cells of a grid, or null for something else
    record Layer(String name, Path2D shape, Color color, Kind kind, Path2D fill, GridPainter grid) {

        Layer(String name, Path2D shape, Color color, Kind kind) {
            this(name, shape, color, kind, null, null);
        }

        static Layer area(String name, GeoPolygon area, Color color, ProjectedShapes shapes) {
            return new Layer(name, shapes.border(area), color, Kind.AREA, shapes.area(area), null);
        }

        /// One of many areas next to each other.
        static Layer region(String name, GeoPolygon area, Color color, ProjectedShapes shapes) {
            return new Layer(name, shapes.border(area), color, Kind.REGION, shapes.area(area), null);
        }
    }

    /// A line is drawn, a zone is filled, an area is filled and has a line around it, a region has a stronger color and a
    /// thin line, a grid has a color for every cell, and a place is a dot with its name next to it. Something that moves is
    /// drawn by the [Overlay]: its layer only gives it a place in the legend, and the room that it needs when the map starts.
    enum Kind { LINE, ZONE, AREA, REGION, GRID, PLACE, MOVING }

    /// Draws what moves, on top of the layers. [MapAnimation] sets it.
    interface Overlay {

        /// Draws it, with this transform from the coordinates of Mercator to pixels on the screen.
        void draw(Graphics2D g, AffineTransform toScreen);
    }

    /// The size of the dot of a place, in pixels.
    static final int PLACE_RADIUS = 6;

    /// With this border, nothing is under the texts and the buttons.
    private static final int BORDER = 60;
    /// Don't start closer than this. Otherwise you see one street, and don't know where you are.
    private static final int CLOSEST_START = 3;
    private static final Color EMPTY = new Color(0xEEECE8);

    private final List<Layer> layers;
    private Overlay overlay;
    private double wheel;
    private long lastWheelZoom;

    MapView(List<Layer> layers) {
        this.layers = layers;
        setBackground(EMPTY);
        setOverlayPainter((graphics, _, _, _) -> drawLayers(graphics));

        PanMouseInputListener drag = new PanMouseInputListener(this);
        addMouseListener(drag);
        addMouseMotionListener(drag);
        MouseAdapter zoom = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && event.getButton() == MouseEvent.BUTTON1) {
                    zoom(-1, event.getPoint());
                }
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent event) {
                turnWheel(event);
            }
        };
        addMouseListener(zoom);
        addMouseWheelListener(zoom);
    }

    /// Draws this on top of the layers, every time that the map is drawn.
    void setOverlay(Overlay overlay) {
        this.overlay = overlay;
    }

    /// Shows the map of this source. You keep looking at the same place.
    void show(MapSource source, LocalCache tiles) {
        TileFactoryInfo info = source.info();
        boolean first = getTileFactory().getInfo().getMaximumZoomLevel() != MapSource.FARTHEST;
        info.setDefaultZoomLevel(first ? MapSource.FARTHEST : getZoom());
        DefaultTileFactory factory = new DefaultTileFactory(info);
        factory.setLocalCache(tiles);
        setTileFactory(factory);
    }

    /// Goes to the place where all layers fit. Without layers, it shows the whole world.
    void fit() {
        Rectangle2D all = bounds(layers.stream().map(layer -> layer.shape().getBounds2D()).toList());
        int zoom = CLOSEST_START;
        while (zoom < MapSource.FARTHEST && (all.getWidth() * world(zoom) > getWidth() - 2 * BORDER
                || all.getHeight() * world(zoom) > getHeight() - 2 * BORDER)) {
            zoom++;
        }
        setZoom(zoom);
        setCenter(new Point2D.Double(all.getCenterX() * world(zoom), all.getCenterY() * world(zoom)));
    }

    /// The smallest rectangle around all these rectangles, in the coordinates of Mercator. Without rectangles, it is
    /// the whole world.
    ///
    /// The world repeats itself to the left and to the right, so a rectangle may also lie one or more whole worlds
    /// further. That matters at the line between 180 and -180 degrees. A place is always between x = 0 and x = 1, but a
    /// route goes the short way, and can go past x = 0 or x = 1 (see [Shapes]). Tokyo is at x = 0.89, and a flight from
    /// Vancouver (x = 0.16) to Tokyo ends at x = -0.11: the same place, one world to the left. The plain union of the
    /// two is the whole world. So each rectangle is moved by whole worlds, in the way that makes the union narrowest.
    ///
    /// The narrowest union begins at the left side of one of the rectangles. So for each of those left sides, every
    /// rectangle is moved to its first copy at or right of it. Then the first rectangle goes back to where it was. When
    /// the plain union is already the narrowest, that is the answer, as it always was.
    static Rectangle2D bounds(List<Rectangle2D> rectangles) {
        if (rectangles.isEmpty()) {
            return new Rectangle2D.Double(0, 0.1, 1, 0.8);
        }
        Rectangle2D best = rectangles.stream().reduce(Rectangle2D::createUnion).orElseThrow();
        for (Rectangle2D start : rectangles) {
            Rectangle2D union = null;
            for (Rectangle2D rectangle : rectangles) {
                double worlds = Math.ceil(start.getMinX() - rectangle.getMinX());
                Rectangle2D moved = moved(rectangle, worlds);
                union = union == null ? moved : union.createUnion(moved);
            }
            // Back, so that the first rectangle is where it was
            union = moved(union, -Math.ceil(start.getMinX() - rectangles.getFirst().getMinX()));
            // Only when it is really narrower: a tiny difference from rounding is no reason to move
            if (union.getWidth() < best.getWidth() - 1e-9) {
                best = union;
            }
        }
        return best;
    }

    private static Rectangle2D moved(Rectangle2D rectangle, double worlds) {
        return new Rectangle2D.Double(rectangle.getX() + worlds, rectangle.getY(), rectangle.getWidth(), rectangle.getHeight());
    }

    /// How many pixels wide the whole world is.
    private static double world(int zoom) {
        return MapSource.LARGEST_WORLD >> zoom;
    }

    void zoom(int steps) {
        zoom(steps, new Point(getWidth() / 2, getHeight() / 2));
    }

    /// Zooms, while the place under the mouse stays where it is.
    private void zoom(int steps, Point mouse) {
        int zoom = Math.clamp(getZoom() + steps, 0, MapSource.FARTHEST);
        double factor = world(zoom) / world(getZoom());
        double right = mouse.x - getWidth() / 2.0;
        double down = mouse.y - getHeight() / 2.0;
        double x = (getCenter().getX() + right) * factor - right;
        double y = (getCenter().getY() + down) * factor - down;
        setZoom(zoom);
        setCenter(new Point2D.Double(x, y));
    }

    /// A trackpad sends many small steps. Together they have to be one whole step, and not too many after each other.
    private void turnWheel(MouseWheelEvent event) {
        wheel += event.getPreciseWheelRotation();
        if (Math.abs(wheel) >= 1 && event.getWhen() - lastWheelZoom > 120) {
            zoom(wheel > 0 ? 1 : -1, event.getPoint());
            wheel = 0;
            lastWheelZoom = event.getWhen();
        }
    }

    /// Moves your view. One step is a quarter of the window.
    void pan(int right, int down) {
        setCenter(new Point2D.Double(getCenter().getX() + right * getWidth() / 4.0, getCenter().getY() + down * getHeight() / 4.0));
    }

    /// The place in the middle.
    GeoPlace place() {
        GeoPosition middle = getCenterPosition();
        return new GeoPlace(Math.clamp(middle.getLatitude(), -90, 90), Math.IEEEremainder(middle.getLongitude(), 360));
    }

    /// Draws the tiles. The tiles of Mapbox have twice as many pixels as their size on the screen, so they are sharp on a
    /// good screen. JXMapViewer2 itself would draw them twice as large.
    @Override
    protected void drawMapTiles(Graphics graphics, int zoom, Rectangle view) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int size = getTileFactory().getTileSize(zoom);
        int rows = getTileFactory().getMapSize(zoom).height;
        for (int row = Math.max(0, Math.floorDiv(view.y, size)); row < rows && row * size < view.y + view.height; row++) {
            for (int column = Math.floorDiv(view.x, size); column * size < view.x + view.width; column++) {
                Rectangle place = new Rectangle(column * size - view.x, row * size - view.y, size, size);
                if (place.intersects(graphics.getClipBounds())) {
                    drawTile(g, column, row, zoom, place);
                }
            }
        }
        g.dispose();
    }

    private void drawTile(Graphics2D graphics, int column, int row, int zoom, Rectangle place) {
        BufferedImage image = image(column, row, zoom);
        if (image != null) {
            graphics.drawImage(image, place.x, place.y, place.width, place.height, null);
        } else if (zoom < MapSource.FARTHEST) {
            // As long as the tile isn't there, a quarter of the tile that is one step farther away is better than nothing
            BufferedImage farther = image(Math.floorDiv(column, 2), row / 2, zoom + 1);
            if (farther != null) {
                int half = farther.getWidth() / 2;
                int left = Math.floorMod(column, 2) * half;
                int top = row % 2 * half;
                graphics.drawImage(farther, place.x, place.y, place.x + place.width, place.y + place.height,
                        left, top, left + half, top + half, null);
            }
        }
    }

    private BufferedImage image(int column, int row, int zoom) {
        // The world repeats itself, to the left and to the right
        Tile tile = getTileFactory().getTile(Math.floorMod(column, getTileFactory().getMapSize(zoom).width), row, zoom);
        return tile.isLoaded() ? tile.getImage() : null;
    }

    private void drawLayers(Graphics2D graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        Rectangle view = getViewportBounds();
        double world = world(getZoom());
        AffineTransform toScreen = new AffineTransform(world, 0, 0, world, -view.x, -view.y);
        for (Layer layer : layers) {
            draw(g, layer, toScreen, new Rectangle(getSize()), true);
        }
        if (overlay != null) {
            forEachWorld(toScreen, true, shifted -> overlay.draw(g, shifted));
        }
        g.dispose();
    }

    /// The world repeats itself, so a line can be visible one world to the left or to the right.
    static void forEachWorld(AffineTransform toScreen, boolean repeats, Consumer<AffineTransform> draw) {
        for (int shift = repeats ? -1 : 0; shift <= (repeats ? 1 : 0); shift++) {
            AffineTransform shifted = new AffineTransform(toScreen);
            shifted.translate(shift, 0);
            draw.accept(shifted);
        }
    }

    /// Draws one layer.
    ///
    /// @param toScreen from the coordinates of the shape to pixels on the screen
    /// @param window   the part of the screen that you see
    /// @param repeats  true if the world repeats itself to the left and to the right
    static void draw(Graphics2D g, Layer layer, AffineTransform toScreen, Rectangle window, boolean repeats) {
        if (layer.kind() == Kind.AREA) {
            // This has all worlds already
            g.setColor(withAlpha(layer.color(), 90));
            g.fill(toScreen.createTransformedShape(layer.fill()));
        }
        if (layer.kind() == Kind.REGION) {
            g.setColor(withAlpha(layer.color(), 200));
            g.fill(toScreen.createTransformedShape(layer.fill()));
        }
        forEachWorld(toScreen, repeats, shifted -> drawInOneWorld(g, layer, shifted, window));
    }

    private static void drawInOneWorld(Graphics2D g, Layer layer, AffineTransform toScreen, Rectangle window) {
        Shape shape = toScreen.createTransformedShape(layer.shape());
        switch (layer.kind()) {
            case MOVING -> {
                // The overlay draws it
            }
            case PLACE -> drawPlace(g, layer, shape.getBounds2D());
            case GRID -> layer.grid().draw(g, layer.shape(), toScreen, window);
            case ZONE -> {
                g.setColor(withAlpha(layer.color(), 90));
                g.fill(shape);
            }
            case AREA -> {
                g.setColor(layer.color());
                g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(shape);
            }
            case REGION -> {
                g.setColor(layer.color().darker());
                g.setStroke(new BasicStroke(0.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(shape);
            }
            case LINE -> {
                g.setColor(withAlpha(Color.WHITE, 220));
                g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(shape);
                g.setColor(layer.color());
                g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(shape);
            }
        }
    }

    /// A dot with a white edge, and the name next to it, so you can read it on every map.
    private static void drawPlace(Graphics2D g, Layer layer, Rectangle2D where) {
        drawDot(g, where.getCenterX(), where.getCenterY(), layer.color(), PLACE_RADIUS);
        drawName(g, layer.name(), where.getCenterX() + PLACE_RADIUS + 5, where.getCenterY() + 5);
    }

    /// A dot with a white edge, so you can see it on every map.
    static void drawDot(Graphics2D g, double x, double y, Color color, int r) {
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(x - r - 2, y - r - 2, 2 * r + 4, 2 * r + 4));
        g.setColor(color);
        g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    }

    /// A name in black with a white edge, so you can read it on every map.
    static void drawName(Graphics2D g, String name, double x, double y) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        float textX = (float) x;
        float textY = (float) y;
        g.setColor(withAlpha(Color.WHITE, 220));
        for (int right = -1; right <= 1; right++) {
            for (int down = -1; down <= 1; down++) {
                g.drawString(name, textX + right, textY + down);
            }
        }
        g.setColor(Color.BLACK);
        g.drawString(name, textX, textY);
    }

    static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }
}
