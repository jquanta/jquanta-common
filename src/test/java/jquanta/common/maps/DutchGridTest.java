package jquanta.common.maps;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DutchGridTest {

    /**
     * The latitudes and longitudes come from PROJ, with the official grid of corrections (RDNAPTRANS 2018), in ETRS89. That
     * differs up to half a meter from the WGS84 of the article.
     */
    private static final double[][] OFFICIAL = {
            {155000, 463000, 52.15517289, 5.38720365}, // Amersfoort, the center
            {121687, 487484, 52.37421825, 4.89800913}, // Amsterdam
            {92565, 437428, 51.92182594, 4.47959153}, // Rotterdam
            {176331, 317462, 50.84660052, 5.69005785}, // Maastricht
            {233500, 582000, 53.21885288, 6.56244778}, // Groningen
            {30000, 392000, 51.50312405, 3.58674934}, // Zeeland
    };

    @Test
    public void testLessThanAMeterFromTheOfficialPlaces() {
        for (double[] row : OFFICIAL) {
            GeoPlace official = new GeoPlace(row[2], row[3]);
            assertEquals(0, new DutchGrid(row[0], row[1]).toPlace().distanceTo(official).si(), 0.6);
            DutchGrid grid = DutchGrid.of(official);
            assertEquals(0, Math.hypot(grid.x() - row[0], grid.y() - row[1]), 0.6);
        }
    }

    @Test
    public void testThereAndBack() {
        for (double x = 10_000; x <= 280_000; x += 10_000) {
            for (double y = 305_000; y <= 620_000; y += 15_000) {
                DutchGrid back = DutchGrid.of(new DutchGrid(x, y).toPlace());
                assertEquals(0, Math.hypot(back.x() - x, back.y() - y), 0.02);
            }
        }
    }

    @Test
    public void testAKilometerInTheGridIsAKilometer() {
        GeoPlace from = new DutchGrid(155_000, 463_000).toPlace();
        // Our Earth is a ball, so a distance can be up to half a percent off
        assertEquals(1000, from.distanceTo(new DutchGrid(156_000, 463_000).toPlace()).si(), 5);
        assertEquals(1000, from.distanceTo(new DutchGrid(155_000, 464_000).toPlace()).si(), 5);
    }

    @Test
    public void testOnlyInTheNetherlands() {
        assertThrows(IllegalArgumentException.class, () -> DutchGrid.of(new GeoPlace(48.86, 2.35)));
        assertThrows(IllegalArgumentException.class, () -> new DutchGrid(-1, 463_000));
        assertThrows(IllegalArgumentException.class, () -> new DutchGrid(Double.NaN, 463_000));
        String message = assertThrows(IllegalArgumentException.class, () -> new DutchGrid(463_000, 155_000)).getMessage();
        assertTrue(message.endsWith("Did you mix up x and y?"), message);
    }
}
