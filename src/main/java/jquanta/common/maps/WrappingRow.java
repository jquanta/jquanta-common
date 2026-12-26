package jquanta.common.maps;

import java.awt.*;

/// A row of buttons or sliders that continues on the next line if the window is too narrow. A [FlowLayout] does that too, but
/// it asks for the height of only one line, so you never see the second one.
///
/// It needs to know how wide the row is before it can tell how high. A [BorderLayout] gives it that, in the north and the south.
final class WrappingRow extends FlowLayout {

    WrappingRow(int align, int horizontalGap, int verticalGap) {
        super(align, horizontalGap, verticalGap);
    }

    @Override
    public Dimension preferredLayoutSize(Container row) {
        if (row.getWidth() == 0) {
            return super.preferredLayoutSize(row);
        }
        Insets border = row.getInsets();
        int space = row.getWidth() - border.left - border.right - 2 * getHgap();
        int height = border.top + border.bottom + 2 * getVgap();
        int line = 0;
        int x = 0;
        for (Component part : row.getComponents()) {
            if (!part.isVisible()) {
                continue;
            }
            Dimension size = part.getPreferredSize();
            // The same rule as FlowLayout, that puts the parts in their place
            if (x > 0 && x + size.width > space) {
                height += line + getVgap();
                line = 0;
                x = 0;
            }
            x += (x > 0 ? getHgap() : 0) + size.width;
            line = Math.max(line, size.height);
        }
        return new Dimension(row.getWidth(), height + line);
    }
}
