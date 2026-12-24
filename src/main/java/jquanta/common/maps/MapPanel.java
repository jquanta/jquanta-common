package jquanta.common.maps;

import org.jxmapviewer.cache.LocalCache;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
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
    private final JLabel logo = new JLabel(new Logo());
    private final Paper message = new Paper(new FlowLayout(FlowLayout.CENTER, 10, 6));
    private final JLabel messageText = new JLabel();
    /// Without internet, it looks again after a while.
    private final Timer again = new Timer(5000, _ -> repaint());
    private boolean missing;
    /// Where the tiles are kept on your disk.
    private final Path folder;

    MapPanel(List<MapView.Layer> layers) {
        this(layers, TileStore.FOLDER);
    }

    /// For the tests: with the tiles in another folder.
    MapPanel(List<MapView.Layer> layers, Path folder) {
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
        for (JComponent part : List.of(message, legend, buttons, links, logo, map)) {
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
            links.add(link(link, source));
        }
        doLayout();
        map.show(source, tiles);
    }

    private static JButton button(String text, String help, Runnable action) {
        JButton button = new JButton(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        button.setPreferredSize(new Dimension(44, 34));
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

    private JLabel link(MapSource.Link link, MapSource source) {
        JLabel label = new JLabel(link.text());
        label.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        label.setForeground(Color.DARK_GRAY);
        label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        label.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                open(link.address(map.place(), source.level(map.getZoom())));
            }
        });
        return label;
    }

    private void open(String address) {
        try {
            Desktop.getDesktop().browse(URI.create(address));
        } catch (IOException | UnsupportedOperationException e) {
            tell("Look at " + address);
        }
    }

    private static JPanel legend(List<MapView.Layer> layers) {
        JPanel legend = new Paper(new GridLayout(0, 1, 0, 4));
        legend.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 12));
        for (MapView.Layer layer : layers.reversed()) {
            JLabel name = new JLabel(layer.name(), new Swatch(layer), SwingConstants.LEADING);
            name.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
            name.setForeground(Color.BLACK);
            name.setIconTextGap(8);
            legend.add(name);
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
        for (JComponent part : List.of(legend, buttons, links, logo, message)) {
            part.setSize(part.getPreferredSize());
        }
        legend.setLocation(GAP, GAP);
        buttons.setLocation(right - buttons.getWidth(), GAP);
        links.setLocation(getWidth() - links.getWidth(), getHeight() - links.getHeight());
        logo.setLocation(GAP, bottom - logo.getHeight());
        message.setLocation((getWidth() - message.getWidth()) / 2, bottom - message.getHeight() - 30);
        for (JComponent part : List.of(legend, buttons, links, message)) {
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
