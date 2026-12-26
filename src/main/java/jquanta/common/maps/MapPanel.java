package jquanta.common.maps;

import org.jxmapviewer.cache.LocalCache;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.*;

/// The map with everything that lies on top of it: the legend, the buttons, a message if something is wrong, and the
/// thanks to the makers of the map. They ask for that, and you see it on every map on the web.
class MapPanel extends JPanel {

    private static final String NO_ANSWER = "There is no map right now. Is your internet on? Your own lines are still right.";
    private static final Color PAPER = new Color(255, 255, 255, 225);
    private static final int GAP = 10;

    final MapView map;
    private final JPanel legend;
    private final JPanel buttons = new JPanel(new GridLayout(0, 1, 0, 2));
    private final JPanel links = new Paper(new FlowLayout(FlowLayout.LEFT, 8, 3));
    /// Thanks to the makers of the data on the map, above the links of the map itself.
    private final JPanel data = new Paper(new FlowLayout(FlowLayout.LEFT, 8, 3));
    private final JLabel logo = new JLabel(new Logo());
    private final Paper message = new Paper(new FlowLayout(FlowLayout.CENTER, 10, 6));
    private final JLabel messageText = new JLabel();
    /// Without internet, it looks again after a while.
    private final Timer again = new Timer(5000, _ -> repaint());
    private boolean missing;
    /// Where the tiles are kept on your disk.
    private final Path folder;

    MapPanel(List<MapView.Layer> layers) {
        this(layers, TileStore.FOLDER, List.of());
    }

    /// For the tests: with the tiles in another folder.
    MapPanel(List<MapView.Layer> layers, Path folder) {
        this(layers, folder, List.of());
    }

    /// With thanks to the makers of these data.
    MapPanel(List<MapView.Layer> layers, Path folder, List<MapSource.Link> sources) {
        super(null);
        this.folder = folder;
        map = new MapView(layers);
        legend = legend(layers);
        buttons.setOpaque(false);
        buttons.add(button("+", "Closer", () -> map.zoom(-1)));
        buttons.add(button("−", "Farther away", () -> map.zoom(1)));
        buttons.add(button("⤢", "Show everything again", map::fit));
        addKeys();
        message.add(messageText);
        message.setVisible(false);
        again.setRepeats(false);
        for (MapSource.Link source : sources) {
            data.add(link(source.text(), () -> open(source.address())));
        }
        data.setVisible(!sources.isEmpty());
        for (JComponent part : List.of(message, legend, buttons, links, logo, data, map)) {
            add(part);
        }
    }

    /// With a token, the map is Mapbox. Without one, or if there is something wrong with it, it is OpenStreetMap.
    void start(MapboxToken token) {
        TileStore tiles;
        if (token.isPublic()) {
            tiles = new TileStore(folder, token.value(), false,
                    answer -> SwingUtilities.invokeLater(() -> hear(answer, token)));
            show(MapSource.MAPBOX_OUTDOORS, tiles);
        } else {
            tiles = openStreetMap();
            if (token.exists()) {
                tell("Your Mapbox token has to begin with pk. Look at " + token.place() + ". This is OpenStreetMap.");
            }
        }
        map.fit();
        Thread.ofVirtual().start(tiles::clean);
    }

    /// For the tests: with tiles that don't come from the internet.
    void start(MapSource source, LocalCache tiles, int width, int height) {
        setSize(width, height);
        show(source, tiles);
        map.fit();
    }

    private TileStore openStreetMap() {
        TileStore tiles = new TileStore(folder, "", true,
                answer -> SwingUtilities.invokeLater(() -> hear(answer, null)));
        show(MapSource.OPENSTREETMAP, tiles);
        return tiles;
    }

    /// What the map does when a tile comes, or doesn't come. Not private, so the tests can call it.
    void hear(TileStore.Answer answer, MapboxToken token) {
        switch (answer) {
            case TILE -> {
                if (missing) {
                    missing = false;
                    message.setVisible(false);
                }
            }
            case REFUSED -> {
                if (logo.isVisible()) {
                    openStreetMap();
                    tell("Mapbox doesn't accept your token. Look at " + token.place() + ". This is OpenStreetMap.");
                }
            }
            case NOTHING -> {
                if (!message.isVisible()) {
                    missing = true;
                    tell(NO_ANSWER);
                }
                again.start();
            }
        }
    }

    private void tell(String text) {
        messageText.setText(text);
        message.setVisible(true);
        doLayout();
        repaint();
    }

    private void show(MapSource source, LocalCache tiles) {
        logo.setVisible(source == MapSource.MAPBOX_OUTDOORS);
        links.removeAll();
        for (MapSource.Link link : source.links()) {
            links.add(link(link.text(), () -> open(link.address(map.place(), source.level(map.getZoom())))));
        }
        doLayout();
        map.show(source, tiles);
    }

    private static JButton button(String text, String help, Runnable action) {
        JButton button = new JButton(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        button.setPreferredSize(new Dimension(44, 34));
        // With the usual space left and right of the text, a small button only shows three dots
        button.setMargin(new Insets(0, 0, 0, 0));
        button.setFocusable(false);
        button.setToolTipText(help);
        button.addActionListener(_ -> action.run());
        return button;
    }

    /// Everything that the mouse can do, also with the keyboard.
    private void addKeys() {
        for (char plus : new char[] {'+', '='}) {
            addKey(KeyStroke.getKeyStroke(plus), () -> map.zoom(-1));
        }
        addKey(KeyStroke.getKeyStroke('-'), () -> map.zoom(1));
        addKey(KeyStroke.getKeyStroke('0'), map::fit);
        addKey(KeyStroke.getKeyStroke("LEFT"), () -> map.pan(-1, 0));
        addKey(KeyStroke.getKeyStroke("RIGHT"), () -> map.pan(1, 0));
        addKey(KeyStroke.getKeyStroke("UP"), () -> map.pan(0, -1));
        addKey(KeyStroke.getKeyStroke("DOWN"), () -> map.pan(0, 1));
    }

    private void addKey(KeyStroke key, Runnable action) {
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(key, key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        });
    }

    /// A text that does something when you click on it.
    static JLabel link(String text, Runnable action) {
        JLabel label = new JLabel(text);
        label.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        label.setForeground(Color.DARK_GRAY);
        label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        label.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                action.run();
            }
        });
        return label;
    }

    private void open(String address) {
        open(address, _ -> tell("Look at " + address));
    }

    /// Opens a page in your browser, or does something else if that is impossible.
    static void open(String address, Consumer<String> otherwise) {
        try {
            Desktop.getDesktop().browse(URI.create(address));
        } catch (IOException | UnsupportedOperationException e) {
            otherwise.accept(address);
        }
    }

    static JPanel legend(List<MapView.Layer> layers) {
        JPanel legend = new Paper(null);
        legend.setLayout(new BoxLayout(legend, BoxLayout.Y_AXIS));
        legend.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 12));
        Set<List<Object>> known = new HashSet<>();
        for (MapView.Layer layer : layers.reversed()) {
            // Many areas can have the same name and the same color
            if (layer.kind() == MapView.Kind.REGION && !known.add(List.of(layer.name(), layer.color()))) {
                continue;
            }
            JLabel name = new JLabel(layer.name(), new Swatch(layer), SwingConstants.LEADING);
            name.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
            if (layer.kind() == MapView.Kind.GRID) {
                // The name is above the scale
                name = new JLabel(layer.name());
                name.setBorder(BorderFactory.createEmptyBorder(4, 0, 2, 0));
            }
            name.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
            name.setForeground(Color.BLACK);
            name.setIconTextGap(8);
            legend.add(name);
            if (layer.kind() == MapView.Kind.GRID) {
                legend.add(new JLabel(new ScaleBar(layer.grid())));
            }
        }
        legend.setVisible(!layers.isEmpty());
        return legend;
    }

    /// The map fills the panel. Everything else has its own corner.
    @Override
    public void doLayout() {
        int right = getWidth() - GAP;
        int bottom = getHeight() - GAP;
        map.setBounds(0, 0, getWidth(), getHeight());
        for (JComponent part : List.of(legend, buttons, links, logo, data, message)) {
            part.setSize(part.getPreferredSize());
        }
        legend.setLocation(GAP, GAP);
        buttons.setLocation(right - buttons.getWidth(), GAP);
        links.setLocation(getWidth() - links.getWidth(), getHeight() - links.getHeight());
        data.setLocation(getWidth() - data.getWidth(), links.getY() - data.getHeight());
        logo.setLocation(GAP, bottom - logo.getHeight());
        message.setLocation((getWidth() - message.getWidth()) / 2, bottom - message.getHeight() - 30);
        for (JComponent part : List.of(legend, buttons, links, data, message)) {
            part.doLayout();
        }
    }

    /// The parts lie on top of the map, so they have to be drawn again together with it.
    @Override
    public boolean isOptimizedDrawingEnabled() {
        return false;
    }

    /// White, but you can see a little of the map through it.
    private static class Paper extends JPanel {

        Paper(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            graphics.setColor(PAPER);
            graphics.fillRect(0, 0, getWidth(), getHeight());
        }
    }

    private record Swatch(MapView.Layer layer) implements Icon {

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            switch (layer.kind()) {
                case AREA -> {
                    graphics.setColor(MapView.withAlpha(layer.color(), 90));
                    graphics.fillRect(x, y, getIconWidth(), getIconHeight());
                    graphics.setColor(layer.color());
                    graphics.drawRect(x, y, getIconWidth() - 1, getIconHeight() - 1);
                }
                case REGION -> {
                    graphics.setColor(MapView.withAlpha(layer.color(), 200));
                    graphics.fillRect(x, y, getIconWidth(), getIconHeight());
                }
                case GRID -> {
                    // It has a scale instead
                }
                case ZONE -> {
                    graphics.setColor(MapView.withAlpha(layer.color(), 90));
                    graphics.fillRect(x, y, getIconWidth(), getIconHeight());
                }
                case LINE -> {
                    graphics.setColor(layer.color());
                    graphics.fillRect(x, y + 5, getIconWidth(), 4);
                }
                case PLACE, MOVING -> {
                    graphics.setColor(layer.color());
                    int size = 2 * MapView.PLACE_RADIUS;
                    graphics.fillOval(x + (getIconWidth() - size) / 2, y + (getIconHeight() - size) / 2, size, size);
                }
            }
        }

        @Override
        public int getIconWidth() {
            return 22;
        }

        @Override
        public int getIconHeight() {
            return 14;
        }
    }

    /// All colors of a grid, with the lowest and the highest number below them.
    private record ScaleBar(GridPainter grid) implements Icon {

        private static final int WIDTH = 190;
        private static final Font FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 11);

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            for (int i = 0; i < WIDTH; i++) {
                // As see-through as on the map
                g.setColor(MapView.withAlpha(grid.scale().colorAt((double) i / (WIDTH - 1)), GridPainter.ALPHA));
                g.fillRect(x + i, y, 1, 14);
            }
            g.setFont(FONT);
            g.setColor(Color.BLACK);
            g.drawString(grid.scale().lowest(grid.grid().lowest()), x, y + 27);
            String highest = grid.scale().highest(grid.grid().highest());
            g.drawString(highest, x + WIDTH - g.getFontMetrics().stringWidth(highest), y + 27);
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return WIDTH;
        }

        @Override
        public int getIconHeight() {
            return 32;
        }
    }

    /// The logo of Mapbox. The picture has three times as many pixels, so that it is sharp on every screen.
    private static class Logo implements Icon {

        private final Image picture = new ImageIcon(MapPanel.class.getResource("mapbox-logo.png")).getImage();

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(picture, x, y, getIconWidth(), getIconHeight(), null);
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return 88;
        }

        @Override
        public int getIconHeight() {
            return 23;
        }
    }
}
