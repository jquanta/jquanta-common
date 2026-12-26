package jquanta.common.maps;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/// Draws a [GeoGrid] on a map of Mercator, as one picture. For every pixel, it looks which cell is there. So the time doesn't
/// depend on the number of cells, and the cells are sharp at every zoom level.
final class GridPainter {

    /// How many pixels there are between two places that are calculated exactly. In between, a straight line is good enough.
    private static final int STEP = 16;
    /// When cells are smaller than a pixel, a pixel is the average of at most this many cells in both directions.
    private static final int MOST_CELLS = 4;
    /// You can still read the map behind it.
    static final int ALPHA = 185;

    private final Supplier<GeoGrid> cells;
    private final ColorScale scale;
    private GeoGrid grid;

    /// @param cells gives the cells, now and after every change of a slider
    /// @param scale the color of every number
    GridPainter(Supplier<GeoGrid> cells, ColorScale scale) {
        this.cells = cells;
        this.scale = scale;
        refresh();
    }

    ColorScale scale() {
        return scale;
    }

    /// The cells as they are now.
    GeoGrid grid() {
        return grid;
    }

    /// Asks for the cells again.
    void refresh() {
        GeoGrid next = cells.get();
        if (grid != null && !(corners(next).equals(corners(grid)) && next.rows() == grid.rows()
                && next.columns() == grid.columns())) {
            throw new IllegalArgumentException("A slider can change the numbers of a grid, but not its place or its size.");
        }
        grid = next;
    }

    private static List<GeoPlace> corners(GeoGrid grid) {
        return List.of(grid.frame().place(0, 0), grid.frame().place(grid.columns(), grid.rows()));
    }

    /// The line around the grid, in the coordinates of Mercator. A side can be curved, because the Dutch grid is not exactly
    /// north.
    Path2D shape() {
        Path2D shape = new Path2D.Double();
        double previous = Double.NaN;
        for (int i = 0; i < 4 * STEP; i++) {
            double part = (double) (i % STEP) / STEP;
            GeoPlace place = switch (i / STEP) {
                case 0 -> corner(part, 0);
                case 1 -> corner(1, part);
                case 2 -> corner(1 - part, 1);
                default -> corner(0, 1 - part);
            };
            double x = Mercator.x(place.longitude());
            if (i == 0) {
                shape.moveTo(x, Mercator.y(place.latitude()));
            } else {
                x -= Math.rint(x - previous);
                shape.lineTo(x, Mercator.y(place.latitude()));
            }
            previous = x;
        }
        shape.closePath();
        return shape;
    }

    private GeoPlace corner(double right, double down) {
        return grid.frame().place(right * grid.columns(), down * grid.rows());
    }

    /// Draws the part of it that is in this window.
    ///
    /// @param shape    from [#shape()]
    /// @param toScreen from the coordinates of Mercator to pixels on the screen
    void draw(Graphics2D graphics, Path2D shape, AffineTransform toScreen, Rectangle window) {
        Rectangle2D box = toScreen.createTransformedShape(shape).getBounds2D();
        if (!box.intersects(window)) {
            return;
        }
        Rectangle place = box.createIntersection(window).getBounds();
        // A good screen has two real pixels in both directions for each pixel here
        double sharp = Math.max(1, graphics.getTransform().getScaleX());
        int width = Math.max(1, (int) Math.round(place.width * sharp));
        int height = Math.max(1, (int) Math.round(place.height * sharp));
        BufferedImage picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) picture.getRaster().getDataBuffer()).getData();
        Lattice lattice = new Lattice(place, width, height, toScreen);
        IntStream.range(0, height).parallel().forEach(y -> lattice.row(y, pixels));
        graphics.drawImage(picture, place.x, place.y, place.width, place.height, null);
    }

    /// The columns and rows of the grid at some of the pixels, a few pixels apart.
    private class Lattice {

        private final int width;
        private final int across;
        private final int down;
        private final double stepX;
        private final double stepY;
        private final double[][][] cells;
        /// A pixel is the average of this many cells in both directions.
        private final int parts;

        Lattice(Rectangle place, int width, int height, AffineTransform toScreen) {
            this.width = width;
            across = Math.ceilDiv(width, STEP);
            down = Math.ceilDiv(height, STEP);
            stepX = (double) width / across;
            stepY = (double) height / down;
            cells = new double[down + 1][across + 1][2];
            for (int j = 0; j <= down; j++) {
                double y = (place.y + (double) j * place.height / down - toScreen.getTranslateY()) / toScreen.getScaleY();
                for (int i = 0; i <= across; i++) {
                    double x = (place.x + (double) i * place.width / across - toScreen.getTranslateX()) / toScreen.getScaleX();
                    grid.frame().find(Mercator.latitude(y), Mercator.longitude(x), cells[j][i]);
                }
            }
            double cellsPerPixel = Math.abs(cells[0][across][0] - cells[0][0][0]) / width;
            parts = Math.clamp((int) Math.ceil(cellsPerPixel), 1, MOST_CELLS);
        }

        void row(int y, int[] pixels) {
            for (int x = 0; x < width; x++) {
                double sum = 0;
                int count = 0;
                for (int j = 0; j < parts; j++) {
                    for (int i = 0; i < parts; i++) {
                        double value = value(x + (i + 0.5) / parts, y + (j + 0.5) / parts);
                        if (!Double.isNaN(value)) {
                            sum += value;
                            count++;
                        }
                    }
                }
                if (count > 0) {
                    int alpha = ALPHA * count / (parts * parts);
                    pixels[y * width + x] = alpha << 24 | scale.rgb(sum / count) & 0xFFFFFF;
                }
            }
        }

        private double value(double x, double y) {
            int i = Math.min((int) (x / stepX), across - 1);
            int j = Math.min((int) (y / stepY), down - 1);
            double right = x / stepX - i;
            double low = y / stepY - j;
            return grid.at(between(i, j, right, low, 0), between(i, j, right, low, 1));
        }

        private double between(int i, int j, double right, double low, int which) {
            double top = cells[j][i][which] * (1 - right) + cells[j][i + 1][which] * right;
            double bottom = cells[j + 1][i][which] * (1 - right) + cells[j + 1][i + 1][which] * right;
            return top * (1 - low) + bottom * low;
        }
    }
}
