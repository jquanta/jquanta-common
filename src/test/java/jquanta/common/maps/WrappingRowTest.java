package jquanta.common.maps;

import org.junit.jupiter.api.Test;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import javax.swing.JPanel;

import static org.junit.jupiter.api.Assertions.*;

public class WrappingRowTest {

    /** Three sliders of 200 by 30 below a map, as in the window of a SimpleMap. */
    @Test
    public void testTheRowGetsHigherInANarrowWindow() {
        JPanel sliders = new JPanel(new WrappingRow(FlowLayout.CENTER, 24, 8));
        for (int i = 0; i < 3; i++) {
            JPanel slider = new JPanel();
            slider.setPreferredSize(new Dimension(200, 30));
            sliders.add(slider);
        }
        assertEquals(new Dimension(3 * 200 + 4 * 24, 46), sliders.getPreferredSize(), "one line, if there is no window yet");

        JPanel window = new JPanel(new BorderLayout());
        window.add(new JPanel());
        window.add(sliders, BorderLayout.SOUTH);
        // The width of the window, and the height of one, two or three lines
        for (int[] expected : new int[][] {{1000, 46}, {696, 46}, {600, 84}, {300, 122}, {1000, 46}}) {
            window.setSize(expected[0], 500);
            window.doLayout();
            sliders.doLayout();
            assertEquals(expected[1], sliders.getHeight(), "in a window of " + expected[0]);
            for (Component slider : sliders.getComponents()) {
                assertTrue(slider.getY() + slider.getHeight() <= sliders.getHeight(), slider.toString());
            }
        }
    }
}
