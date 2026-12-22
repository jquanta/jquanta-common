package jquanta.common.charts;

import javax.swing.*;

/// Opens the windows of the charts, the drawings and the animations. Everything inside a window is made somewhere else, so
/// it can be tested on a computer without a screen. Only this needs a screen.
final class Windows {

    private Windows() {
    }

    /// Opens a window with this inside, in the middle of the screen. When all windows are closed and the main method is
    /// done, the program stops.
    static JFrame open(String title, JComponent inside, int width, int height) {
        JFrame window = new JFrame(title);
        window.add(inside);
        window.setSize(width, height);
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        window.setLocationRelativeTo(null);
        window.setVisible(true);
        return window;
    }
}
