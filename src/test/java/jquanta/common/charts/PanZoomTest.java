package jquanta.common.charts;

import org.junit.jupiter.api.Test;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.util.List;
import javax.swing.*;

import static org.junit.jupiter.api.Assertions.*;

public class PanZoomTest {

    private final PanZoom panZoom = new PanZoom();

    @Test
    public void testAtTheStartNothingChanges() {
        assertTrue(panZoom.isReset());
        assertEquals(123, panZoom.x(123), 1e-12);
        assertEquals(-45, panZoom.y(-45), 1e-12);
    }

    @Test
    public void testWhatIsUnderTheMouseStaysThere() {
        panZoom.zoom(2, new Point2D.Double(300, 200));

        assertEquals(2, panZoom.zoom(), 1e-12);
        assertEquals(300, panZoom.x(300), 1e-9);
        assertEquals(200, panZoom.y(200), 1e-9);
        assertEquals(500, panZoom.x(400), 1e-9, "100 pixels to the right is now 200 pixels to the right");
        assertEquals(100, panZoom.y(150), 1e-9);

        panZoom.zoom(3, new Point2D.Double(40, 50));
        assertEquals(40, panZoom.x(panZoom.unzoomedX(40)), 1e-9);
        assertEquals(6, panZoom.zoom(), 1e-12);
    }

    @Test
    public void testUnzoomedIsTheOtherWayAround() {
        panZoom.zoom(2.5, new Point2D.Double(10, 20));
        panZoom.pan(-30, 70);

        for (double value : new double[] {-100, 0, 3.5, 800}) {
            assertEquals(value, panZoom.unzoomedX(panZoom.x(value)), 1e-9);
            assertEquals(value, panZoom.unzoomedY(panZoom.y(value)), 1e-9);
        }
        Point2D pixel = panZoom.pixel(new Point2D.Double(1, 2));
        assertEquals(panZoom.x(1), pixel.getX(), 1e-12);
        assertEquals(panZoom.y(2), pixel.getY(), 1e-12);
    }

    @Test
    public void testNotEndlesslyLargeOrSmall() {
        panZoom.zoom(1e9, new Point2D.Double(0, 0));
        assertEquals(PanZoom.MOST_ZOOM, panZoom.zoom(), 1e-9);
        panZoom.zoom(1e-12, new Point2D.Double(0, 0));
        assertEquals(PanZoom.LEAST_ZOOM, panZoom.zoom(), 1e-12);
    }

    @Test
    public void testMoveAndReset() {
        panZoom.pan(10, -5);
        assertEquals(10, panZoom.x(0), 1e-12);
        assertEquals(-5, panZoom.y(0), 1e-12);
        assertFalse(panZoom.isReset());

        panZoom.reset();
        assertTrue(panZoom.isReset());
    }

    @Test
    public void testTheKeys() {
        JPanel picture = picture();
        PanZoom.addKeys(picture, panZoom);

        press(picture, KeyStroke.getKeyStroke('+'));
        assertEquals(PanZoom.ZOOM_PER_KEY, panZoom.zoom(), 1e-12);
        assertEquals(200, panZoom.x(200), 1e-9, "the keys zoom around the middle");
        press(picture, KeyStroke.getKeyStroke('='));
        press(picture, KeyStroke.getKeyStroke('-'));
        assertEquals(PanZoom.ZOOM_PER_KEY, panZoom.zoom(), 1e-12);

        press(picture, KeyStroke.getKeyStroke('0'));
        assertTrue(panZoom.isReset());

        // The left arrow looks to the left, so the picture goes to the right
        press(picture, KeyStroke.getKeyStroke("LEFT"));
        assertEquals(PanZoom.PIXELS_PER_KEY, panZoom.x(0), 1e-12);
        press(picture, KeyStroke.getKeyStroke("RIGHT"));
        press(picture, KeyStroke.getKeyStroke("UP"));
        assertEquals(0, panZoom.x(0), 1e-12);
        assertEquals(PanZoom.PIXELS_PER_KEY, panZoom.y(0), 1e-12);
        press(picture, KeyStroke.getKeyStroke("DOWN"));
        assertTrue(panZoom.isReset());
    }

    @Test
    public void testTheButtons() {
        JPanel picture = picture();
        List<JButton> buttons = PanZoom.buttons(picture, panZoom);

        assertEquals(List.of("+", "\u2212", "Reset"), buttons.stream().map(JButton::getText).toList());
        assertTrue(buttons.stream().noneMatch(JButton::isFocusable), "the arrow keys stay with the picture");
        assertTrue(buttons.stream().allMatch(button -> button.getToolTipText() != null));

        buttons.get(0).doClick(0);
        assertEquals(PanZoom.ZOOM_PER_KEY, panZoom.zoom(), 1e-12);
        buttons.get(1).doClick(0);
        buttons.get(1).doClick(0);
        assertEquals(1 / PanZoom.ZOOM_PER_KEY, panZoom.zoom(), 1e-12);
        buttons.get(2).doClick(0);
        assertTrue(panZoom.isReset());
    }

    @Test
    public void testTheMouse() {
        JPanel picture = picture();
        panZoom.listenTo(picture);

        // The wheel away from you zooms in, toward the mouse
        picture.dispatchEvent(new MouseWheelEvent(picture, MouseEvent.MOUSE_WHEEL, 0, 0, 100, 120, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -1));
        assertEquals(PanZoom.ZOOM_PER_CLICK, panZoom.zoom(), 1e-12);
        assertEquals(100, panZoom.x(100), 1e-9);
        assertEquals(120, panZoom.y(120), 1e-9);

        panZoom.reset();
        picture.dispatchEvent(new MouseEvent(picture, MouseEvent.MOUSE_PRESSED, 0, 0, 10, 10, 1, false));
        picture.dispatchEvent(new MouseEvent(picture, MouseEvent.MOUSE_DRAGGED, 0, InputEvent.BUTTON1_DOWN_MASK, 30, 15, 0,
                false));
        assertEquals(20, panZoom.x(0), 1e-12, "the picture goes along with the mouse");
        assertEquals(5, panZoom.y(0), 1e-12);
        picture.dispatchEvent(new MouseEvent(picture, MouseEvent.MOUSE_DRAGGED, 0, InputEvent.BUTTON1_DOWN_MASK, 25, 25, 0,
                false));
        assertEquals(15, panZoom.x(0), 1e-12);
        assertEquals(15, panZoom.y(0), 1e-12);
    }

    private static JPanel picture() {
        JPanel picture = new JPanel();
        picture.setSize(400, 300);
        return picture;
    }

    /** Does what a key does, as if you pressed it while the window is in front. */
    static void press(JComponent picture, KeyStroke key) {
        Object name = picture.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(key);
        assertNotNull(name, "the key " + key + " does something");
        picture.getActionMap().get(name).actionPerformed(new ActionEvent(picture, ActionEvent.ACTION_PERFORMED, ""));
    }
}
