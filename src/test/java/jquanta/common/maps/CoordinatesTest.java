package jquanta.common.maps;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class CoordinatesTest {

    private static final GeoPlace UTRECHT = new GeoPlace(52 + 5 / 60.0 + 26.5 / 3600, 5 + 7 / 60.0 + 17 / 3600.0);

    @Test
    public void testText() {
        assertEquals("52° 5' 26.5\" N, 5° 7' 17.0\" E", Coordinates.text(UTRECHT));
        assertEquals("33° 54' 0.0\" S, 151° 12' 0.0\" E", Coordinates.text(new GeoPlace(-33.9, 151.2)));
        assertEquals("0° 30' 0.0\" S, 0° 30' 0.0\" W", Coordinates.text(new GeoPlace(-0.5, -0.5)));
        assertEquals("90° 0' 0.0\" N, 180° 0' 0.0\" W", Coordinates.text(new GeoPlace(90, -180)));
    }

    @Test
    public void testNever60Seconds() {
        assertEquals("52° 0' 0.0\" N, 5° 6' 0.0\" E", Coordinates.text(new GeoPlace(51.99999, 5.09999)));
        // So small that it is rounded to 0: that is not south or west
        assertEquals("0° 0' 0.0\" N, 0° 0' 0.0\" E", Coordinates.text(new GeoPlace(-1e-6, -1e-6)));
    }

    @Test
    public void testDifferentWaysToWriteAPlace() {
        for (String text : new String[] {
                "52° 5' 26.5\" N, 5° 7' 17.0\" E", "52°5'26.5\"N 5°7'17\"E", "52° 5′ 26.5″ N, 5° 7′ 17″ E", "52°5’26.5”N; 5°7’17”E",
                "52° 5' 26.5'' N, 5° 7' 17'' E", "52° 5.441667' N, 5° 7.283333' E", "52.090694, 5.121389", "52.090694 5.121389",
                "  52.090694° N, 5.121389° E  "}) {
            assertEquals(0, Coordinates.parse(text).distanceTo(UTRECHT).si(), 0.2, text);
        }
    }

    @Test
    public void testSouthAndWest() {
        GeoPlace rio = new GeoPlace(-22.5, -43.25);
        assertEquals(rio, Coordinates.parse("22° 30' S, 43° 15' W"));
        assertEquals(rio, Coordinates.parse("-22° 30', -43° 15'"));
        assertEquals(rio, Coordinates.parse("-22.5,-43.25"));
        assertEquals(rio, Coordinates.parse("−22.5, −43.25"));
        assertEquals(new GeoPlace(-0.5, -0.25), Coordinates.parse("0° 30' S, 0° 15' W"));
    }

    @Test
    public void testThereAndBack() {
        for (double latitude = -89.7; latitude < 90; latitude += 7.123) {
            for (double longitude = -179.3; longitude < 180; longitude += 11.317) {
                GeoPlace place = new GeoPlace(latitude, longitude);
                assertEquals(0, Coordinates.parse(Coordinates.text(place)).distanceTo(place).si(), 2.3);
            }
        }
    }

    @Test
    public void testMessageTellsWhatIsWrong() {
        assertWrong("52,0907; 5,1214", "is not a place");
        assertWrong("Utrecht", "Write the latitude and the longitude, such as");
        assertWrong("", "is not a place");
        assertWrong("52.09", "is not a place");
        assertWrong("5° 7' E, 52° 5' N", "is not a place");
        assertWrong("52° 61' N, 5° 7' E", "Minutes and seconds are lower than 60");
        assertWrong("52° 5' 60\" N, 5° 7' E", "Minutes and seconds are lower than 60");
        assertWrong("52.5° 5' N, 5° 7' E", "Only the last number can have a decimal point");
        assertWrong("52° 5.5' 3\" N, 5° 7' E", "Only the last number can have a decimal point");
        assertWrong("-52° N, 5° E", "Use a minus sign or a letter, not both");
        assertWrong("91, 5", "A latitude is between -90 and 90, not 91");
    }

    private static void assertWrong(String text, String reason) {
        String message = assertThrows(IllegalArgumentException.class, () -> Coordinates.parse(text), text).getMessage();
        assertTrue(message.contains(reason) && message.startsWith("\"" + text + "\""), message);
    }
}
