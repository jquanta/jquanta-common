package jquanta.common.maps;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;
import javax.swing.*;

/// What is in the window of a [WorldMap]: a button for every projection, the map, the legend, and the thanks to the makers of
/// the data.
class WorldPanel extends JPanel {

    private static final Color SEA = new Color(0xE3EEF5);
    private static final Color LAND = new Color(0xCFCBB8);
    private static final Color COAST = new Color(0x8F8B78);
    private static final Color DEGREES = new Color(0x5B, 0x7B, 0x92, 90);
    private static final int BORDER = 16;
    private static final int WIDTH = 1000;
    private static final int MAP_HEIGHT = 700;

    final View map = new View();
    final JPanel buttons = new JPanel(new WrappingRow(FlowLayout.CENTER, 6, 8));
    final JPanel legend;
    private final JPanel links = new JPanel(new WrappingRow(FlowLayout.RIGHT, 10, 8));
    private final Map<String, MapProjection> projections;
    private final GeoBounds view;
    private final GeoPolygon land;
    private final List<Function<ProjectedShapes, MapView.Layer>> items;

    /// @param start the projection that you see first
    /// @param view  the part of the Earth that you see, or null for all of it
    WorldPanel(Map<String, MapProjection> projections, String start, GeoBounds view, GeoPolygon land,
            List<Function<ProjectedShapes, MapView.Layer>> items, List<MapSource.Link> sources) {
        super(null);
        this.projections = projections;
        this.view = view;
        this.land = land;
        this.items = items;
        setBackground(Color.WHITE);
        buttons.setOpaque(false);
        ButtonGroup group = new ButtonGroup();
        for (String name : projections.keySet()) {
            JToggleButton button = new JToggleButton(name, name.equals(start));
            button.addActionListener(_ -> choose(name));
            group.add(button);
            buttons.add(button);
        }
        choose(start);

        legend = MapPanel.legend(map.layers);
        legend.setLayout(new Columns());
        links.setOpaque(false);
        for (MapSource.Link source : sources) {
            links.add(MapPanel.link(source.text(), () -> MapPanel.open(source.address(),
                    address -> JOptionPane.showMessageDialog(this, "Look at " + address))));
        }
        for (JComponent part : List.of(buttons, map, legend, links)) {
            add(part);
        }
        setPreferredSize(new Dimension(WIDTH,
                MAP_HEIGHT + height(buttons, WIDTH) + height(legend, WIDTH) + height(links, WIDTH)));
    }

    /// The buttons at the top, and the legend and the thanks at the bottom, as high as they need to be. The map gets the rest.
    @Override
    public void doLayout() {
        int width = getWidth();
        int top = height(buttons, width);
        int legendHeight = height(legend, width);
        // On their own line, so a long name never hides a part of the legend
        int linksTop = getHeight() - height(links, width);
        buttons.setBounds(0, 0, width, top);
        links.setBounds(0, linksTop, width, getHeight() - linksTop);
        legend.setBounds(0, linksTop - legendHeight, Math.min(width, legend.getPreferredSize().width), legendHeight);
        map.setBounds(0, top, width, Math.max(0, linksTop - legendHeight - top));
    }

    /// How high this part is if it is this wide.
    private static int height(JComponent part, int width) {
        part.setSize(width, part.getHeight());
        return part.isVisible() ? part.getPreferredSize().height : 0;
    }

    /// The legend in three columns, or fewer if the window is too narrow.
    private static final class Columns extends GridLayout {

        private static final int MOST = 3;

        Columns() {
            super(0, MOST, 20, 0);
        }

        private void fit(Container legend) {
            int widest = 1;
            for (Component name : legend.getComponents()) {
                widest = Math.max(widest, name.getPreferredSize().width);
            }
            Insets border = legend.getInsets();
            int space = legend.getWidth() - border.left - border.right;
            setColumns(Math.clamp((space + getHgap()) / (widest + getHgap()), 1, MOST));
        }

        @Override
        public Dimension preferredLayoutSize(Container legend) {
            fit(legend);
            return super.preferredLayoutSize(legend);
        }

        @Override
        public void layoutContainer(Container legend) {
            fit(legend);
            super.layoutContainer(legend);
        }
    }

    /// Shows the same world in another projection.
    void choose(String name) {
        map.show(new ProjectedShapes(projections.get(name)));
    }

    /// The map itself.
    class View extends JComponent {

        private ProjectedShapes shapes;
        List<MapView.Layer> layers = List.of();
        private Path2D ground;
        private Path2D coast;
        private Path2D degrees;

        private void show(ProjectedShapes shapes) {
            this.shapes = shapes;
            layers = items.stream().map(item -> item.apply(shapes)).toList();
            ground = land == null ? new Path2D.Double() : shapes.area(land);
            coast = land == null ? new Path2D.Double() : shapes.border(land);
            degrees = new Path2D.Double();
            for (int latitude = -60; latitude <= 60; latitude += 30) {
                int north = latitude;
                degrees.append(shapes.degreesLine(IntStream.rangeClosed(-2, 2)
                        .mapToObj(i -> new GeoPlace(north, 90 * i)).toList()), false);
            }
            for (int longitude = -180; longitude < 180; longitude += 30) {
                degrees.append(shapes.degreesLine(List.of(new GeoPlace(-90, longitude), new GeoPlace(0, longitude),
                        new GeoPlace(90, longitude))), false);
            }
            repaint();
        }

        /// From the whole map as 1 by 1 to pixels: what you want to see as large as possible, in the middle.
        AffineTransform toScreen() {
            Rectangle2D part = view == null ? new Rectangle2D.Double(0, 0, 1, 1) : shapes.view(view);
            // How wide the whole map is, if this part fits
            double width = Math.max(1, Math.min((getWidth() - 2 * BORDER) / Math.max(part.getWidth(), 1e-6),
                    (getHeight() - 2 * BORDER) * shapes.ratio() / Math.max(part.getHeight(), 1e-6)));
            double height = width / shapes.ratio();
            return new AffineTransform(width, 0, 0, height, getWidth() / 2.0 - part.getCenterX() * width,
                    getHeight() / 2.0 - part.getCenterY() * height);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, getWidth(), getHeight());
            AffineTransform toScreen = toScreen();
            Shape outline = toScreen.createTransformedShape(shapes.outline());
            g.setColor(SEA);
            g.fill(outline);

            Graphics2D inside = (Graphics2D) g.create();
            inside.clip(outline);
            inside.setColor(LAND);
            inside.fill(toScreen.createTransformedShape(ground));
            MapView.forEachWorld(toScreen, shapes.repeats(), world -> {
                inside.setColor(COAST);
                inside.setStroke(new BasicStroke(0.8f));
                inside.draw(world.createTransformedShape(coast));
            });
            inside.setColor(DEGREES);
            inside.setStroke(new BasicStroke(1));
            inside.draw(toScreen.createTransformedShape(degrees));
            for (MapView.Layer layer : layers) {
                if (layer.kind() != MapView.Kind.PLACE) {
                    MapView.draw(inside, layer, toScreen, getBounds(), shapes.repeats());
                }
            }
            inside.dispose();

            g.setColor(COAST);
            g.setStroke(new BasicStroke(1.2f));
            g.draw(outline);
            for (MapView.Layer layer : layers) {
                if (layer.kind() == MapView.Kind.PLACE) {
                    MapView.draw(g, layer, toScreen, getBounds(), false);
                }
            }
            g.dispose();
        }
    }
}
