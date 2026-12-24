package jquanta.common.charts;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.*;

/// Makes a drawing in three steps: create it, add points, show it. You don't need to know how it works to use it.
///
/// ```
/// SimpleDrawing drawing = new SimpleDrawing("My drawing");
/// drawing.addPoint("Name of the line", x, y);
/// drawing.show();
/// ```
///
/// Points with the same name are connected to a line, in the order in which you add them. With addDot, you get loose dots.
/// Every name has its own color. Larger numbers for y are higher, and the drawing always fits in the window.
///
/// It works like SimpleChart, but without axes. And one step up is as long as one step to the right, so a circle stays round.
/// With [#allowZoom()], you can look closer at the details.
public final class SimpleDrawing {

    static final Color[] COLORS = {
            new Color(0xC8452F), new Color(0x1F5FA8), new Color(0x2F8F4E), new Color(0x8E44AD), new Color(0xD98200), Color.DARK_GRAY
    };
    private static final int MARGIN = 50;
    private static final int DOT_SIZE = 4;

    private record Point(double x, double y) {
    }

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final Map<String, List<Point>> lines = new LinkedHashMap<>();
    private final Map<String, List<Point>> dots = new LinkedHashMap<>();
    private final List<String> names = new ArrayList<>();
    private boolean zoomable;
    /// How far you zoomed in and moved the drawing.
    final PanZoom panZoom = new PanZoom();

    /// A new, empty drawing. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window and of the drawing
    public SimpleDrawing(String title) {
        this.title = title;
    }

    /// Adds a point to the line with this name. The first time you use a name, a new line is created.
    public void addPoint(String lineName, double x, double y) {
        notShownYet();
        add(lines, lineName, x, y);
    }

    /// Adds a loose dot. Dots with the same name have the same color.
    public void addDot(String name, double x, double y) {
        notShownYet();
        add(dots, name, x, y);
    }

    private void add(Map<String, List<Point>> points, String name, double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("You can't draw a point at " + x + ", " + y);
        }
        if (!names.contains(name)) {
            names.add(name);
        }
        points.computeIfAbsent(name, _ -> new ArrayList<>()).add(new Point(x, y));
    }

    /// Lets you zoom in and out with the scroll wheel, toward the mouse, and move the drawing if you drag it. The keys +, - and
    /// 0, the arrow keys and the buttons below the drawing do the same. Without this, the whole drawing always fits in the
    /// window.
    public void allowZoom() {
        notShownYet();
        zoomable = true;
    }

    private void notShownYet() {
        if (shown) {
            throw new IllegalStateException("This drawing is shown already, so it can't change anymore. "
                    + "Add everything before show().");
        }
    }

    /// Opens a window with the drawing. When all windows are closed and your main method is done, the program stops.
    ///
    /// Add everything before this. After it, the drawing doesn't change anymore, so a change is an
    /// [IllegalStateException].
    public void show() {
        shown = true;
        SwingUtilities.invokeLater(() -> Windows.open(title, inside(), 800, 800));
    }

    /// What the window shows: the drawing, as large as the window. If you may zoom, the buttons for it are below it.
    JComponent inside() {
        JPanel picture = new JPanel() {
            @Override
            protected void paintComponent(Graphics graphics) {
                // Not just createImage: a JPanel has its own createImage, which makes an empty picture
                graphics.drawImage(SimpleDrawing.this.createImage(getWidth(), getHeight()), 0, 0, null);
            }
        };
        if (!zoomable) {
            return picture;
        }
        panZoom.listenTo(picture);
        JPanel buttons = new JPanel();
        PanZoom.buttons(picture, panZoom).forEach(buttons::add);
        JPanel inside = new JPanel(new BorderLayout());
        inside.add(picture);
        inside.add(buttons, BorderLayout.SOUTH);
        return inside;
    }

    BufferedImage createImage(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(Color.BLACK);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        graphics.drawString(title, (width - graphics.getFontMetrics().stringWidth(title)) / 2, 28);

        if (!names.isEmpty()) {
            Scale scale = scale(width, height);
            dots.forEach((name, points) -> {
                graphics.setColor(color(name));
                for (Point point : points) {
                    graphics.fill(new Ellipse2D.Double(scale.x(point) - DOT_SIZE / 2.0, scale.y(point) - DOT_SIZE / 2.0, DOT_SIZE, DOT_SIZE));
                }
            });
            graphics.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            lines.forEach((name, points) -> {
                graphics.setColor(color(name));
                Path2D path = new Path2D.Double();
                path.moveTo(scale.x(points.getFirst()), scale.y(points.getFirst()));
                points.forEach(point -> path.lineTo(scale.x(point), scale.y(point)));
                graphics.draw(path);
            });
        }
        graphics.dispose();
        return image;
    }

    private Color color(String name) {
        return COLORS[names.indexOf(name) % COLORS.length];
    }

    /// Makes everything as large as possible, with the same scale in both directions, and puts it in the middle.
    private Scale scale(int width, int height) {
        double left = Double.POSITIVE_INFINITY;
        double right = Double.NEGATIVE_INFINITY;
        double bottom = Double.POSITIVE_INFINITY;
        double top = Double.NEGATIVE_INFINITY;
        for (Map<String, List<Point>> all : List.of(lines, dots)) {
            for (List<Point> points : all.values()) {
                for (Point point : points) {
                    left = Math.min(left, point.x);
                    right = Math.max(right, point.x);
                    bottom = Math.min(bottom, point.y);
                    top = Math.max(top, point.y);
                }
            }
        }
        double size = Math.min((width - 2 * MARGIN) / (right - left), (height - 2 * MARGIN) / (top - bottom));
        return new Scale(Double.isFinite(size) ? size : 1, (left + right) / 2, (bottom + top) / 2, width / 2.0, height / 2.0,
                panZoom);
    }

    private record Scale(double size, double middleX, double middleY, double centerX, double centerY, PanZoom panZoom) {

        double x(Point point) {
            return panZoom.x(centerX + (point.x - middleX) * size);
        }

        /// On a screen, y goes down. In a drawing, it goes up.
        double y(Point point) {
            return panZoom.y(centerY - (point.y - middleY) * size);
        }
    }
}
