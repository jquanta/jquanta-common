package jquanta.common.maps;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// Writes a place with degrees, minutes and seconds, such as 52° 5' 26.5" N, 5° 7' 17.0" E, and reads it again. There are 60
/// minutes in a degree and 60 seconds in a minute, just like on a clock. One second to the north is about 31 meters.
public final class Coordinates {

    /// A number of degrees, then maybe minutes, then maybe seconds. A number can have a decimal point, but only the last one.
    private static final String ANGLE = "(\\d+(?:\\.\\d+)?)\\s*°?\\s*(?:(\\d+(?:\\.\\d+)?)\\s*'\\s*(?:(\\d+(?:\\.\\d+)?)\\s*\"\\s*)?)?";
    private static final Pattern PLACE = Pattern.compile("\\s*(-?)" + ANGLE + "([NS]?)\\s*[,;]?\\s*(-?)(?<![\\d.])" + ANGLE + "([EW]?)\\s*");

    private Coordinates() {
    }

    /// The place with degrees, minutes and seconds, such as 52° 5' 26.5" N, 5° 7' 17.0" E. A tenth of a second is about 3
    /// meters.
    public static String text(GeoPlace place) {
        return text(place.latitude(), "N", "S") + ", " + text(place.longitude(), "E", "W");
    }

    private static String text(double degrees, String positive, String negative) {
        // Round first, in tenths of a second. So you never see 60 seconds or 60 minutes
        long tenths = Math.round(Math.abs(degrees) * 36_000);
        return String.format(Locale.ROOT, "%d° %d' %d.%d\" %s", tenths / 36_000, tenths / 600 % 60, tenths / 10 % 60, tenths % 10,
                degrees < 0 && tenths > 0 ? negative : positive);
    }

    /// Reads a place: first the latitude, then the longitude. All of these are the same place:
    ///
    /// ```
    /// 52° 5' 26.5" N, 5° 7' 17.0" E
    /// 52°5'26.5"N 5°7'17"E
    /// 52° 5.4417' N, 5° 7.2833' E
    /// 52.09069, 5.12139
    /// ```
    ///
    /// South and west are the letters S and W, or a minus sign in front. The number has a decimal point, not a comma.
    ///
    /// @throws IllegalArgumentException if the text is not a place
    public static GeoPlace parse(String text) {
        // The signs that people and editors use for minutes and seconds
        String plain = text.replaceAll("[′’‘´`]", "'").replaceAll("[″”“]|''", "\"").replace('º', '°').replace('−', '-');
        Matcher found = PLACE.matcher(plain);
        if (!found.matches()) {
            throw wrong(text, "");
        }
        try {
            return new GeoPlace(degrees(found, 1, "S"), degrees(found, 6, "W"));
        } catch (IllegalArgumentException e) {
            throw wrong(text, e.getMessage() + ". ");
        }
    }

    /// The angle in the five groups from this one on: the minus sign, the degrees, the minutes, the seconds and the letter.
    private static double degrees(Matcher found, int first, String negative) {
        double degrees = number(found, first + 1);
        double minutes = number(found, first + 2);
        double seconds = number(found, first + 3);
        if (minutes >= 60 || seconds >= 60) {
            throw new IllegalArgumentException("Minutes and seconds are lower than 60");
        }
        if (found.group(first + 2) != null && degrees % 1 != 0 || found.group(first + 3) != null && minutes % 1 != 0) {
            throw new IllegalArgumentException("Only the last number can have a decimal point");
        }
        boolean minus = !found.group(first).isEmpty();
        String letter = found.group(first + 4);
        if (minus && !letter.isEmpty()) {
            throw new IllegalArgumentException("Use a minus sign or a letter, not both");
        }
        double angle = degrees + minutes / 60 + seconds / 3600;
        return minus || letter.equals(negative) ? -angle : angle;
    }

    private static double number(Matcher found, int group) {
        return found.group(group) == null ? 0 : Double.parseDouble(found.group(group));
    }

    private static IllegalArgumentException wrong(String text, String reason) {
        return new IllegalArgumentException("\"" + text + "\" is not a place. " + reason
                + "Write the latitude and the longitude, such as 52° 5' 26.5\" N, 5° 7' 17.0\" E, or 52.0907, 5.1214");
    }
}
