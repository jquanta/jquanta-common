package jquanta.common.examples;

import jquanta.common.maps.ColorScale;
import jquanta.common.maps.DutchGrid;
import jquanta.common.maps.GeoCorridor;
import jquanta.common.maps.GeoGrid;
import jquanta.common.maps.GeoPolygon;
import jquanta.common.maps.SimpleMap;
import org.djunits.quantity.Length;

/**
 * How far is it to the Afsluitdijk? The map has a color for every square kilometer around it, and an area on top.
 */
public class MapGridExample {

    public static void main(String[] args) {
        GeoCorridor dike = GeoCorridor.fromResource("/routes/afsluitdijk.csv");
        Length side = new Length(1, Length.Unit.km);

        // 50 rows of 50 squares in the grid of the Netherlands. The first row is the most northern one
        DutchGrid southWest = new DutchGrid(120_000, 535_000);
        double[][] distances = new double[50][50];
        for (int row = 0; row < 50; row++) {
            for (int column = 0; column < 50; column++) {
                DutchGrid center = new DutchGrid(120_500 + 1000 * column, 584_500 - 1000 * row);
                distances[row][column] = dike.distanceFrom(center.toPlace()).si() / 1000;
            }
        }

        SimpleMap map = new SimpleMap("How far is it to the Afsluitdijk?");
        map.addGrid("Distance to the dike", GeoGrid.ofDutchGrid(southWest, side, distances), ColorScale.of(0, 20, "km"));
        map.addArea("Less than 10 km from the bend", GeoPolygon.circle(dike.places().get(1), new Length(10, Length.Unit.km)));
        map.addCorridor("The dike", dike);
        map.show();
    }
}
