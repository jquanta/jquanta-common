package jquanta.common.examples;

import jquanta.common.Rounded;
import jquanta.common.maps.GeoCorridor;
import jquanta.common.maps.SimpleMap;
import org.djunits.quantity.Length;

/**
 * Shows a dike on the map, with a zone of 2 km around it. Run it to see what SimpleMap can do.
 */
public class MapExample {

    public static void main(String[] args) {
        GeoCorridor dike = GeoCorridor.fromResource("/routes/afsluitdijk.csv");

        SimpleMap map = new SimpleMap("The Afsluitdijk");
        map.addCorridor("The dike", dike);
        map.addBuffer("Less than 2 km from the dike", dike, new Length(2, Length.Unit.km));
        map.addPlace("North Holland", dike.places().getFirst());
        map.addPlace("Friesland", dike.places().getLast());
        map.addInfo("Length of this line", Rounded.text(dike.length(), Length.Unit.km));
        map.addInfo("Your question", "How long do you need to cross it on your bicycle?");
        map.show();
    }
}
