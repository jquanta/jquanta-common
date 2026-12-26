package jquanta.common.maps;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class GeoBoundsTest {

    @Test
    public void testSmallestBox() {
        assertEquals(new GeoBounds(50.8, 4.4, 52.4, 13.4), around(52.4, 4.9, 50.8, 4.4, 52.5 - 0.5, 13.4));
        assertEquals(new GeoBounds(5, 6, 5, 6), around(5, 6));
        // Over Greenwich it is narrower than over the line of 180 degrees
        assertEquals(new GeoBounds(0, -100, 0, 70), around(0, 70, 0, -100));
    }

    @Test
    public void testAcrossTheLineOf180Degrees() {
        // Tokyo and Vancouver: the box goes over the Pacific
        assertEquals(new GeoBounds(35.7, 139.7, 49.3, -123.1), around(35.7, 139.7, 49.3, -123.1));
        // 180 and -180 degrees are the same line
        GeoBounds line = around(1, 180, 2, -180, 3, 179);
        assertEquals(179, line.west());
        assertEquals(180, Math.abs(line.east()));
        assertTrue(line.contains(new GeoPlace(2, 179.5)));
        assertFalse(line.contains(new GeoPlace(2, 0)));
    }

    @Test
    public void testPiecesAllAroundTheEarth() {
        List<GeoBounds.Span> all = List.of(new GeoBounds.Span(-170, 130), new GeoBounds.Span(-50, 130), new GeoBounds.Span(70, 130));
        assertEquals(new GeoBounds(0, -180, 1, 180), GeoBounds.around(0, 1, all));
        // The last one ends past the line of 180 degrees, and covers the beginning of the first one
        List<GeoBounds.Span> gap = List.of(new GeoBounds.Span(-170, 10), new GeoBounds.Span(100, 120));
        assertEquals(new GeoBounds(0, 100, 1, -140), GeoBounds.around(0, 1, gap));
    }

    @Test
    public void testContains() {
        GeoBounds pacific = new GeoBounds(-10, 150, 10, -120);
        assertTrue(pacific.contains(new GeoPlace(0, 180)));
        assertTrue(pacific.contains(new GeoPlace(0, 150)));
        assertTrue(pacific.contains(new GeoPlace(10, -120)));
        assertFalse(pacific.contains(new GeoPlace(0, 0)));
        assertFalse(pacific.contains(new GeoPlace(11, 180)));
        assertFalse(pacific.contains(new GeoPlace(-11, 180)));
        GeoBounds europe = new GeoBounds(35, -10, 70, 40);
        assertTrue(europe.contains(new GeoPlace(52, 5)));
        assertFalse(europe.contains(new GeoPlace(52, 41)));
        assertFalse(europe.contains(new GeoPlace(52, -11)));
    }

    @Test
    public void testBoxesThatDoNotExist() {
        assertThrows(IllegalArgumentException.class, () -> new GeoBounds(10, 0, 5, 0));
        assertThrows(IllegalArgumentException.class, () -> new GeoBounds(-91, 0, 5, 0));
        assertThrows(IllegalArgumentException.class, () -> new GeoBounds(0, 0, 5, 181));
        assertThrows(IllegalArgumentException.class, () -> GeoBounds.around(List.of()));
    }

    private static GeoBounds around(double... numbers) {
        return GeoBounds.around(java.util.stream.IntStream.range(0, numbers.length / 2)
                .mapToObj(i -> new GeoPlace(numbers[2 * i], numbers[2 * i + 1])).toList());
    }
}
