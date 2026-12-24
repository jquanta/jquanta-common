package jquanta.common.charts;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.util.List;
import javax.swing.*;

/// Lets you look closer at a picture, and move it. Zoom with the scroll wheel toward the mouse, drag the picture with the mouse,
/// or use the arrow keys, the keys + and - and 0, and the buttons +, - and Reset. It works like the keys and buttons of a
/// map.
///
/// It doesn't make the picture itself larger, but the distances: a point that the picture would draw at pixel (x, y) goes to
/// [#x(double)], [#y(double)]. So the lines, the dots and the text stay sharp and as thick as they were.
final class PanZoom implements Zoomable {

    /// How much larger one click of the scroll wheel makes it.
    static final double ZOOM_PER_CLICK = 1.15;
    /// How much larger one press on + makes it.
    static final double ZOOM_PER_KEY = 1.5;
    static final double LEAST_ZOOM = 0.25;
    static final double MOST_ZOOM = 10_000;
    /// How far one press on an arrow key moves the picture.
    static final int PIXELS_PER_KEY = 60;

    private double zoom = 1;
    private double shiftX;
    private double shiftY;

    /// How many times as large as at the start.
    double zoom() {
        return zoom;
    }

    /// Where a pixel goes that the picture would draw at this x without zooming.
    double x(double x) {
        return x * zoom + shiftX;
    }

    /// Where a pixel goes that the picture would draw at this y without zooming.
    double y(double y) {
        return y * zoom + shiftY;
    }

    Point2D pixel(Point2D pixel) {
        return new Point2D.Double(x(pixel.getX()), y(pixel.getY()));
    }

    /// The other way around: which x the picture would have drawn at this pixel without zooming.
    double unzoomedX(double x) {
        return (x - shiftX) / zoom;
    }

    /// Which y the picture would have drawn at this pixel without zooming.
    double unzoomedY(double y) {
        return (y - shiftY) / zoom;
    }

    @Override
    public void zoom(double factor, Point2D toward) {
        double before = zoom;
        zoom = Math.clamp(zoom * factor, LEAST_ZOOM, MOST_ZOOM);
        double larger = zoom / before;
        // What is under the mouse stays under the mouse
        shiftX = toward.getX() - larger * (toward.getX() - shiftX);
        shiftY = toward.getY() - larger * (toward.getY() - shiftY);
    }

    @Override
    public void pan(double pixelsRight, double pixelsDown) {
        shiftX += pixelsRight;
        shiftY += pixelsDown;
    }

    @Override
    public void reset() {
        zoom = 1;
        shiftX = 0;
        shiftY = 0;
    }

    /// If it is the same as at the start.
    boolean isReset() {
        return zoom == 1 && shiftX == 0 && shiftY == 0;
    }

    /// Lets the mouse zoom and move this picture, and the keys too.
    void listenTo(JComponent picture) {
        MouseAdapter mouse = new MouseAdapter() {
            private Point last;

            @Override
            public void mousePressed(MouseEvent event) {
                last = event.getPoint();
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if (last != null) {
                    pan(event.getX() - last.x, event.getY() - last.y);
                    picture.repaint();
                }
                last = event.getPoint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent event) {
                zoom(Math.pow(ZOOM_PER_CLICK, -event.getPreciseWheelRotation()), event.getPoint());
                picture.repaint();
            }
        };
        picture.addMouseListener(mouse);
        picture.addMouseMotionListener(mouse);
        picture.addMouseWheelListener(mouse);
        picture.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        addKeys(picture, this);
    }

    /// The keys + (or =), -, 0 and the arrows, while the window of this picture is in front.
    static void addKeys(JComponent picture, Zoomable target) {
        for (char plus : new char[] {'+', '='}) {
            addKey(picture, KeyStroke.getKeyStroke(plus), () -> target.zoom(ZOOM_PER_KEY, middle(picture)));
        }
        addKey(picture, KeyStroke.getKeyStroke('-'), () -> target.zoom(1 / ZOOM_PER_KEY, middle(picture)));
        addKey(picture, KeyStroke.getKeyStroke('0'), target::reset);
        // The arrow shows which way you look, so the picture goes the other way
        addKey(picture, KeyStroke.getKeyStroke("LEFT"), () -> target.pan(PIXELS_PER_KEY, 0));
        addKey(picture, KeyStroke.getKeyStroke("RIGHT"), () -> target.pan(-PIXELS_PER_KEY, 0));
        addKey(picture, KeyStroke.getKeyStroke("UP"), () -> target.pan(0, PIXELS_PER_KEY));
        addKey(picture, KeyStroke.getKeyStroke("DOWN"), () -> target.pan(0, -PIXELS_PER_KEY));
    }

    private static void addKey(JComponent picture, KeyStroke key, Runnable action) {
        picture.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, key);
        picture.getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
                picture.repaint();
            }
        });
    }

    /// The buttons +, - and Reset, for below the picture.
    static List<JButton> buttons(JComponent picture, Zoomable target) {
        return List.of(
                button("+", "Zoom in (key +)", () -> target.zoom(ZOOM_PER_KEY, middle(picture)), picture),
                button("\u2212", "Zoom out (key -)", () -> target.zoom(1 / ZOOM_PER_KEY, middle(picture)), picture),
                button("Reset", "Back to the whole picture (key 0)", target::reset, picture));
    }

    private static JButton button(String text, String help, Runnable action, JComponent picture) {
        JButton button = new JButton(text);
        button.setToolTipText(help);
        // Otherwise the button takes the arrow keys
        button.setFocusable(false);
        button.addActionListener(_ -> {
            action.run();
            picture.repaint();
        });
        return button;
    }

    private static Point2D middle(JComponent picture) {
        return new Point2D.Double(picture.getWidth() / 2.0, picture.getHeight() / 2.0);
    }
}
