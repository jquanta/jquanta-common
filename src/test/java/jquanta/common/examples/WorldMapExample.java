package jquanta.common.examples;

import jquanta.common.Rounded;
import jquanta.common.maps.GeoPlace;
import jquanta.common.maps.GreatCircle;
import jquanta.common.maps.MapProjection;
import jquanta.common.maps.RhumbLine;
import jquanta.common.maps.WorldMap;
import org.djunits.quantity.Length;

/**
 * Two ways to fly from Amsterdam to Vancouver, on a map that you can make flat in different ways. Click on the buttons, and
 * see how the lines and the circles change.
 *
 * <p>There is no land on this map. You can add it with setLand, for example from https://www.naturalearthdata.com.
 */
public class WorldMapExample {

    public static void main(String[] args) {
        GeoPlace amsterdam = new GeoPlace(52.31, 4.76);
        GeoPlace vancouver = new GeoPlace(49.19, -123.18);
        GreatCircle shortest = new GreatCircle(amsterdam, vancouver);
        RhumbLine oneCourse = new RhumbLine(amsterdam, vancouver);

        WorldMap map = new WorldMap("From Amsterdam to Vancouver");
        map.addProjection("From Amsterdam", new MapProjection.AzimuthalEquidistant(amsterdam));
        map.addCorridor("The shortest way", shortest.corridor());
        map.addCorridor("With one compass course", oneCourse.corridor());
        map.addCircles("Equally large on the real Earth", new Length(500, Length.Unit.km));
        map.addPlace("Amsterdam", amsterdam);
        map.addPlace("Vancouver", vancouver);
        map.addInfo("The shortest way", Rounded.text(shortest.length(), Length.Unit.km));
        map.addInfo("With one compass course", Rounded.text(oneCourse.length(), Length.Unit.km));
        map.show();
    }
}
