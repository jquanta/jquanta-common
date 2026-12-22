package jquanta.common.maps;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class GeoCorridorTest {

    private static final GeoPlace AMSTERDAM = new GeoPlace(52.3731, 4.8926);
    private static final GeoPlace NEW_YORK = new GeoPlace(40.7128, -74.0060);

    @Test
    public void testDistanceBetweenCities() {
        assertEquals(5_860_000, AMSTERDAM.distanceTo(NEW_YORK).si(), 20_000);
        assertEquals(AMSTERDAM.distanceTo(NEW_YORK).si(), NEW_YORK.distanceTo(AMSTERDAM).si(), 1e-6);
        assertEquals(0, AMSTERDAM.distanceTo(AMSTERDAM).si());
    }

    @Test
    public void testFromPoleToPoleIsHalfTheEarth() {
        assertEquals(20_015_000, new GeoPlace(90, 0).distanceTo(new GeoPlace(-90, 50)).si(), 1000);
    }

    @Test
    public void testPlaceThatDoesNotExistIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new GeoPlace(91, 0));
        assertThrows(IllegalArgumentException.class, () -> new GeoPlace(0, 181));
        assertThrows(IllegalArgumentException.class, () -> new GeoPlace(Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new GeoPlace(0, -181));
        assertThrows(IllegalArgumentException.class, () -> new GeoPlace(0, Double.NaN));
    }

    @Test
    public void testRouteFromFile() {
        GeoCorridor dike = GeoCorridor.fromResource("/routes/afsluitdijk.csv");
        assertEquals(new GeoPlace(52.9354, 5.0440), dike.places().getFirst());
        assertEquals(26_200, dike.length().si(), 100);
        assertEquals(dike, GeoCorridor.fromResource("routes/afsluitdijk.csv"));
    }

    @Test
    public void testFileFromExcel() {
        // Excel starts the file with an invisible letter, the byte order mark
        GeoCorridor saved = GeoCorridor.fromResource("/routes/excel.csv");
        assertEquals(List.of(new GeoPlace(52.09, 5.12), new GeoPlace(52.1536, 5.3738)), saved.places());
    }

    @Test
    public void testMessageTellsWhichLineIsWrong() {
        String message = assertThrows(IllegalArgumentException.class, () -> GeoCorridor.fromResource("/routes/wrong.csv")).getMessage();
        assertTrue(message.startsWith("Line 3 of /routes/wrong.csv is not a place: \"52,09; 5,12\""), message);
        message = assertThrows(IllegalArgumentException.class, () -> GeoCorridor.fromResource("/routes/nothing.csv")).getMessage();
        assertTrue(message.contains("src/main/resources/routes/nothing.csv"), message);
        message = assertThrows(IllegalArgumentException.class, () -> GeoCorridor.fromResource("/routes/not-a-number.csv")).getMessage();
        assertTrue(message.startsWith("Line 4 of /routes/not-a-number.csv is not a place: \"52.09, five\""), message);
    }

    @Test
    public void testRouteNeedsTwoPlaces() {
        assertThrows(IllegalArgumentException.class, () -> new GeoCorridor(List.of(AMSTERDAM)));
    }

    @Test
    public void testDistanceFromRoute() {
        // From south to north. One hundredth of a degree to the east is 1112 m on the equator, and half of that at 60 degrees.
        GeoCorridor north = GeoCorridor.of(new GeoPlace(59.9, 10), new GeoPlace(60.1, 10));
        assertEquals(556, north.distanceFrom(new GeoPlace(60, 10.01)).si(), 1);
        assertEquals(556, north.distanceFrom(new GeoPlace(60, 9.99)).si(), 1);
        assertEquals(0, north.distanceFrom(new GeoPlace(60, 10)).si(), 1e-6);
        // Past the end, the last place is the nearest one
        assertEquals(1112, north.distanceFrom(new GeoPlace(60.11, 10)).si(), 1);
    }

    @Test
    public void testRouteThatStandsStillForAWhile() {
        GeoPlace start = new GeoPlace(0, 10);
        GeoCorridor waits = GeoCorridor.of(start, start, new GeoPlace(0, 10.01));
        assertEquals(1112, waits.length().si(), 1);
        assertEquals(1112, waits.distanceFrom(new GeoPlace(0.01, 10)).si(), 1);
        assertEquals(1112, waits.distanceFrom(new GeoPlace(0, 9.99)).si(), 1);
    }

    @Test
    public void testDistanceIsTheSameAsTheHaversineFormula() {
        GeoPlace place = new GeoPlace(52.24, 4.80);
        GeoCorridor away = GeoCorridor.of(AMSTERDAM, new GeoPlace(52.6, 5.1));
        double expected = place.distanceTo(AMSTERDAM).si();
        assertEquals(expected, away.distanceFrom(place).si(), expected * 0.005);
    }

    @Test
    public void testDistanceAcrossTheEdgeOfTheMap() {
        GeoCorridor fiji = GeoCorridor.of(new GeoPlace(0, 179.99), new GeoPlace(0, -179.99));
        assertEquals(2224, fiji.length().si(), 1);
        assertEquals(0, fiji.distanceFrom(new GeoPlace(0, 180)).si(), 1e-6);
    }
}
