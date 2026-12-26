package jquanta.common.maps;

import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class GeoGridTest {

    private static final double NOTHING = Double.NaN;
    private static final Length SIDE = new Length(500, Length.Unit.m);

    @Test
    public void testNorthIsTheFirstRowAndWestTheFirstColumn() {
        GeoGrid grid = GeoGrid.of(new GeoBounds(50, 4, 52, 7), new double[][] {{1, 2, 3}, {4, 5, NOTHING}});
        assertEquals(2, grid.rows());
        assertEquals(3, grid.columns());
        assertEquals(1, grid.valueAt(new GeoPlace(51.9, 4.1)));
        assertEquals(3, grid.valueAt(new GeoPlace(51.1, 6.9)));
        assertEquals(4, grid.valueAt(new GeoPlace(50.1, 4.9)));
        assertEquals(NOTHING, grid.valueAt(new GeoPlace(50.5, 6.5)));
        assertEquals(new GeoPlace(51.5, 4.5), grid.center(0, 0));
        assertEquals(new GeoPlace(50.5, 6.5), grid.center(1, 2));
    }

    @Test
    public void testOutsideThereIsNothing() {
        GeoGrid grid = GeoGrid.of(new GeoBounds(50, 4, 52, 7), new double[][] {{1}});
        for (GeoPlace place : new GeoPlace[] {new GeoPlace(49.9, 5), new GeoPlace(52.1, 5), new GeoPlace(51, 3.9),
                new GeoPlace(51, 7.1), new GeoPlace(-51, -175)}) {
            assertEquals(NOTHING, grid.valueAt(place), place.toString());
        }
        assertEquals(1, grid.valueAt(new GeoPlace(50, 7)), "the sides belong to the grid");
        assertEquals(1, grid.valueAt(new GeoPlace(52, 4)), "the sides belong to the grid");
    }

    @Test
    public void testAcrossTheDateLine() {
        // Fiji
        GeoGrid grid = GeoGrid.of(new GeoBounds(-20, 176, -16, -178), new double[][] {{1, 2, 3}});
        assertEquals(1, grid.valueAt(new GeoPlace(-18, 177)));
        assertEquals(2, grid.valueAt(new GeoPlace(-18, 179)));
        assertEquals(3, grid.valueAt(new GeoPlace(-18, -179)));
        assertEquals(NOTHING, grid.valueAt(new GeoPlace(-18, -177)));
        assertEquals(new GeoPlace(-18, -179), grid.center(0, 2));
    }

    @Test
    public void testTheWholeWorld() {
        double[][] values = new double[18][36];
        for (int row = 0; row < 18; row++) {
            for (int column = 0; column < 36; column++) {
                values[row][column] = 100 * row + column;
            }
        }
        GeoGrid grid = GeoGrid.of(new GeoBounds(-90, -180, 90, 180), values);
        for (int row = 0; row < 18; row++) {
            for (int column = 0; column < 36; column++) {
                assertEquals(85 - 10 * row, grid.center(row, column).latitude(), 1e-9);
                assertEquals(-175 + 10 * column, grid.center(row, column).longitude(), 1e-9);
                assertEquals(values[row][column], grid.valueAt(grid.center(row, column)));
            }
        }
    }

    @Test
    public void testSquaresInTheDutchGrid() {
        GeoGrid grid = GeoGrid.ofDutchGrid(new DutchGrid(136_000, 455_000), SIDE, new double[][] {{1, 2}, {3, 4}, {5, 6}});
        DutchGrid first = DutchGrid.of(grid.center(0, 0));
        assertEquals(136_250, first.x(), 0.01);
        assertEquals(456_250, first.y(), 0.01);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 2; column++) {
                assertEquals(2 * row + column + 1, grid.valueAt(grid.center(row, column)));
            }
        }
        assertEquals(6, grid.valueAt(new DutchGrid(136_999, 455_001).toPlace()));
        assertEquals(NOTHING, grid.valueAt(new DutchGrid(137_001, 455_001).toPlace()));
        // The squares are 500 meters on the real Earth too
        assertEquals(500, grid.center(0, 0).distanceTo(grid.center(1, 0)).si(), 2);
    }

    @Test
    public void testMapChangesEveryNumber() {
        GeoGrid heights = GeoGrid.of(new GeoBounds(50, 4, 52, 7), new double[][] {{-2, 0.5, 3, NOTHING}});
        GeoGrid depth = heights.map(height -> height < 1 ? 1 - height : NOTHING);
        assertEquals(3, depth.value(0, 0));
        assertEquals(0.5, depth.value(0, 1));
        assertEquals(NOTHING, depth.value(0, 2));
        assertEquals(1, heights.map(height -> 1).value(0, 0));
        assertEquals(NOTHING, heights.map(height -> 1).value(0, 3), "nobody knows the height here");
        assertEquals(-2, heights.value(0, 0), "the old grid did not change");
        assertEquals(heights.center(0, 1), depth.center(0, 1));
    }

    @Test
    public void testChangingTheArrayDoesNotChangeTheGrid() {
        double[][] values = {{1, 2}};
        GeoGrid grid = GeoGrid.of(new GeoBounds(50, 4, 52, 7), values);
        values[0][0] = 9;
        assertEquals(1, grid.value(0, 0));
    }

    @Test
    public void testImpossibleGridsAreRefused() {
        GeoBounds box = new GeoBounds(50, 4, 52, 7);
        assertThrows(IllegalArgumentException.class, () -> GeoGrid.of(box, new double[0][0]));
        assertThrows(IllegalArgumentException.class, () -> GeoGrid.of(box, new double[1][0]));
        assertThrows(IllegalArgumentException.class, () -> GeoGrid.of(new GeoBounds(50, 4, 50, 7), new double[1][1]));
        String message = assertThrows(IllegalArgumentException.class,
                () -> GeoGrid.of(box, new double[][] {{1, 2}, {3}})).getMessage();
        assertEquals("Every row needs 2 numbers, but row 1 has 1", message);
        DutchGrid corner = new DutchGrid(299_800, 455_000);
        assertThrows(IllegalArgumentException.class, () -> GeoGrid.ofDutchGrid(corner, SIDE, new double[1][1]));
        assertThrows(IllegalArgumentException.class,
                () -> GeoGrid.ofDutchGrid(corner, new Length(0, Length.Unit.m), new double[1][1]));
        assertThrows(IndexOutOfBoundsException.class, () -> GeoGrid.of(box, new double[1][1]).center(0, 1));
    }
}
