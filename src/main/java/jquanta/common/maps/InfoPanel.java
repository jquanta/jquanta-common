package jquanta.common.maps;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.*;

/// The panel next to the map, with the numbers and texts that belong to it.
class InfoPanel extends JPanel {

    /// @param text gives the text, now and after every change of a slider
    record Info(String name, Supplier<String> text) {

        Info(String name, String text) {
            this(name, () -> text);
        }
    }

    private static final int WIDTH = 240;

    private final List<Runnable> updates = new ArrayList<>();

    InfoPanel(List<Info> infos) {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        for (Info info : infos) {
            add(text(info.name(), Font.PLAIN, 12, Color.GRAY));
            add(Box.createVerticalStrut(2));
            JTextArea text = text(info.text().get(), Font.BOLD, 16, Color.BLACK);
            updates.add(() -> {
                text.setText(info.text().get());
                fit(text);
            });
            add(text);
            add(Box.createVerticalStrut(18));
        }
    }

    /// Asks for all texts again.
    void refresh() {
        updates.forEach(Runnable::run);
        revalidate();
    }

    /// The scroll bar is only there if not everything fits.
    static JComponent withScrollBar(List<Info> infos) {
        return withScrollBar(new InfoPanel(infos));
    }

    static JComponent withScrollBar(InfoPanel panel) {
        JScrollPane pane = new JScrollPane(panel,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        pane.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, Color.LIGHT_GRAY));
        pane.getVerticalScrollBar().setUnitIncrement(12);
        return pane;
    }

    /// A text that continues on the next line if it is too long.
    private static JTextArea text(String text, int style, int size, Color color) {
        JTextArea area = new JTextArea(text);
        area.setFont(new Font(Font.SANS_SERIF, style, size));
        area.setForeground(color);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setAlignmentX(LEFT_ALIGNMENT);
        fit(area);
        return area;
    }

    private static void fit(JTextArea area) {
        // First the width, and then ask how high it becomes
        area.setPreferredSize(null);
        area.setSize(WIDTH, Short.MAX_VALUE);
        Dimension needed = new Dimension(WIDTH, area.getPreferredSize().height);
        area.setPreferredSize(needed);
        area.setMaximumSize(needed);
    }
}
