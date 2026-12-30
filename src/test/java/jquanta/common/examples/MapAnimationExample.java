package jquanta.common.examples;

import jquanta.common.maps.GeoPlace;
import jquanta.common.maps.MapAnimation;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Speed;

/**
 * An earthquake: the fast P wave comes first, and the slow S wave, which shakes most, comes later. Between the two, a city
 * has a few seconds to warn people. How many seconds does Tokyo get? Run it to see what MapAnimation can do. The places
 * are real, but the earthquake and the speeds of the waves are examples.
 * <p>
 * The map is Mapbox Outdoors when you have a Mapbox token, in the environment variable MAPBOX_ACCESS_TOKEN or in a file
 * .env in your project, as {@code MAPBOX_ACCESS_TOKEN=pk...}. Without one, it is OpenStreetMap. The README tells how to
 * get a token.
 */
public class MapAnimationExample {

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static MapAnimation create() {
        GeoPlace center = new GeoPlace(38.3, 142.4);

        MapAnimation map = new MapAnimation("An earthquake near Japan");
        map.addPlace("Sendai", new GeoPlace(38.27, 140.87));
        map.addPlace("Tokyo", new GeoPlace(35.68, 139.69));
        map.addRing("P wave, 6 km/s", center, Duration.ZERO, new Speed(6, Speed.Unit.km_s));
        map.addRing("S wave, 3.5 km/s", center, Duration.ZERO, new Speed(3.5, Speed.Unit.km_s));
        map.setDuration(new Duration(2, Duration.Unit.min));
        return map;
    }
}
