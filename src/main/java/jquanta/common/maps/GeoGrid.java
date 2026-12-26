package jquanta.common.maps;

import org.djunits.quantity.Length;

import java.util.Arrays;
import java.util.function.DoubleUnaryOperator;

/// A part of the Earth, cut into equal cells with one number in each: how high the land is, or how many people live there.
///
/// ```
/// double[][] people = {
///         {120, 340},        // the north row, from west to east
///         {Double.NaN, 80}   // the south row. NaN: nobody knows
/// };
/// GeoGrid grid = GeoGrid.ofDutchGrid(new DutchGrid(136_000, 455_000), new Length(500, Length.Unit.m), people);
/// double here = grid.valueAt(new GeoPlace(52.09, 5.12));
/// ```
///
/// The rows begin in the north, and in a row, the cells begin in the west: just like you see them on a map. `Double.NaN` means
/// that a cell has no number. On a [SimpleMap], such a cell stays empty.
public final class GeoGrid {

    /// Where the cells are. A column and a row are counted from the north west corner, and can be broken numbers: the middle
    /// of the first cell is at column 0.5 and row 0.5.
    interface Frame {

        /// Puts the column and the row of a place in cell. A longitude may be more than 180 here.
        void find(double latitude, double longitude, double[] cell);

        GeoPlace place(double column, double row);
    }

    private final Frame frame;
    private final double[][] values;

    private GeoGrid(Frame frame, double[][] values) {
        this.frame = frame;
        this.values = values;
    }

    /// A grid with cells of equal steps in latitude and longitude, as in most files about the whole world.
    ///
    /// @param bounds the box around all cells
    /// @param values the numbers: the north row first, and every row from west to east
    /// @throws IllegalArgumentException if there are no cells, if the rows are not equally long, or if the box has no size
    public static GeoGrid of(GeoBounds bounds, double[][] values) {
        double[][] own = copy(values);
        double width = bounds.east() - bounds.west() + (bounds.east() < bounds.west() ? 360 : 0);
        double height = bounds.north() - bounds.south();
        if (width == 0 || height == 0) {
            throw new IllegalArgumentException("A grid needs a box with a width and a height, not " + bounds);
        }
        int columns = own[0].length;
        return new GeoGrid(new Frame() {
            @Override
            public void find(double latitude, double longitude, double[] cell) {
                cell[0] = (longitude - bounds.west()) / width * columns;
                cell[1] = (bounds.north() - latitude) / height * own.length;
            }

            @Override
            public GeoPlace place(double column, double row) {
                double longitude = bounds.west() + column / columns * width;
                return new GeoPlace(Math.clamp(bounds.north() - row / own.length * height, -90, 90),
                        longitude > 180 ? longitude - 360 : longitude);
            }
        }, own);
    }

    /// A grid with square cells in the [DutchGrid]. The squares of Statistics Netherlands (CBS) and the heights of the
    /// Netherlands (AHN) are like this.
    ///
    /// @param southWest the south west corner of all cells together
    /// @param side      how long the side of one cell is
    /// @param values    the numbers: the north row first, and every row from west to east
    /// @throws IllegalArgumentException if there are no cells, if the rows are not equally long, if the side is not larger than
    ///                                  0, or if the cells don't fit in the Dutch grid
    public static GeoGrid ofDutchGrid(DutchGrid southWest, Length side, double[][] values) {
        double[][] own = copy(values);
        double meters = side.si();
        if (!(meters > 0)) {
            throw new IllegalArgumentException("A cell needs a side larger than 0, not " + side);
        }
        double north = new DutchGrid(southWest.x() + own[0].length * meters, southWest.y() + own.length * meters).y();
        return new GeoGrid(new Frame() {
            @Override
            public void find(double latitude, double longitude, double[] cell) {
                DutchGrid.find(latitude, longitude, cell);
                cell[0] = (cell[0] - southWest.x()) / meters;
                cell[1] = (north - cell[1]) / meters;
            }

            @Override
            public GeoPlace place(double column, double row) {
                return new DutchGrid(southWest.x() + column * meters, north - row * meters).toPlace();
            }
        }, own);
    }

    private static double[][] copy(double[][] values) {
        if (values.length == 0 || values[0].length == 0) {
            throw new IllegalArgumentException("A grid needs at least one cell");
        }
        for (int row = 0; row < values.length; row++) {
            if (values[row].length != values[0].length) {
                throw new IllegalArgumentException("Every row needs " + values[0].length + " numbers, but row " + row + " has "
                        + values[row].length);
            }
        }
        return Arrays.stream(values).map(double[]::clone).toArray(double[][]::new);
    }

    /// How many rows there are, from north to south.
    public int rows() {
        return values.length;
    }

    /// How many cells there are in one row.
    public int columns() {
        return values[0].length;
    }

    /// The number in a cell, or `Double.NaN` if there is none.
    ///
    /// @param row    0 is the north row
    /// @param column 0 is the west column
    public double value(int row, int column) {
        return values[row][column];
    }

    /// The place in the middle of a cell.
    ///
    /// @param row    0 is the north row
    /// @param column 0 is the west column
    public GeoPlace center(int row, int column) {
        if (row < 0 || row >= rows() || column < 0 || column >= columns()) {
            throw new IndexOutOfBoundsException("There is no cell at row " + row + " and column " + column + ". There are "
                    + rows() + " rows and " + columns() + " columns, and they begin at 0");
        }
        return frame.place(column + 0.5, row + 0.5);
    }

    /// The number of the cell with this place in it. It is `Double.NaN` if there is no number, or if the place is outside the
    /// grid.
    public double valueAt(GeoPlace place) {
        double[] cell = new double[2];
        // The middle of the grid is less than half of the way around the Earth away. From there, take the short way
        GeoPlace middle = frame.place(columns() / 2.0, rows() / 2.0);
        double first = frame.place(0, rows() / 2.0).longitude();
        double unrolled = middle.longitude() < first ? middle.longitude() + 360 : middle.longitude();
        frame.find(place.latitude(), unrolled + middle.degreesEastTo(place), cell);
        return at(cell[0], cell[1]);
    }

    /// The number at a column and row, which may be broken numbers, or outside the grid.
    double at(double column, double row) {
        // The last side belongs to the last cell
        int x = column == columns() ? columns() - 1 : (int) Math.floor(column);
        int y = row == rows() ? rows() - 1 : (int) Math.floor(row);
        return x >= 0 && y >= 0 && y < values.length && x < values[y].length ? values[y][x] : Double.NaN;
    }

    /// A new grid with the same cells, and another number in each. With heights, for example, this gives the depth of the water
    /// when it comes to 1 meter, and nothing where it stays dry:
    ///
    /// ```
    /// GeoGrid depth = heights.map(height -> height < 1 ? 1 - height : Double.NaN);
    /// ```
    ///
    /// A cell without a number stays without a number.
    public GeoGrid map(DoubleUnaryOperator change) {
        return new GeoGrid(frame, Arrays.stream(values).map(row -> Arrays.stream(row)
                .map(value -> Double.isNaN(value) ? value : change.applyAsDouble(value)).toArray()).toArray(double[][]::new));
    }

    Frame frame() {
        return frame;
    }

    /// The lowest number, or infinity if there are no numbers.
    double lowest() {
        return Arrays.stream(values).flatMapToDouble(Arrays::stream).filter(value -> !Double.isNaN(value)).min()
                .orElse(Double.POSITIVE_INFINITY);
    }

    /// The highest number, or minus infinity if there are no numbers.
    double highest() {
        return Arrays.stream(values).flatMapToDouble(Arrays::stream).filter(value -> !Double.isNaN(value)).max()
                .orElse(Double.NEGATIVE_INFINITY);
    }
}
