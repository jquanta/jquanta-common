package jquanta.common.atoms;

import org.djunits.quantity.Energy;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.*;

class HydrogenTest {

    private static double average(List<Vector3.Col<Length>> cloud, ToDoubleFunction<Vector3.Col<Length>> value) {
        return cloud.stream().mapToDouble(value).average().orElseThrow();
    }

    private static double distance(Vector3.Col<Length> place) {
        return Math.sqrt(place.x().si * place.x().si + place.y().si * place.y().si + place.z().si * place.z().si);
    }

    @Test
    void theRungsComeCloserTogether() {
        assertEquals(-13.598, Hydrogen.energy(1).getInUnit(Energy.Unit.eV), 0.001);
        assertEquals(-1.511, Hydrogen.energy(3).getInUnit(Energy.Unit.eV), 0.001);
        assertThrows(IllegalArgumentException.class, () -> Hydrogen.energy(0));
        assertThrows(IllegalArgumentException.class, () -> Hydrogen.photon(2, 2));
    }

    @Test
    void theRedLineIsAt656Nanometers() {
        assertEquals(656.5, Hydrogen.wavelength(3, 2).getInUnit(Length.Unit.nm), 0.1);
        assertEquals(121.6, Hydrogen.wavelength(2, 1).getInUnit(Length.Unit.nm), 0.1);
    }

    /// The exact average is (3n² - l(l + 1)) / 2 Bohr radii.
    @Test
    void theCloudHasTheRightSize() {
        for (int rung = 1; rung <= 5; rung++) {
            for (int shape = 0; shape < rung; shape++) {
                double expected = (3 * rung * rung - shape * (shape + 1)) / 2.0;
                double average = average(Hydrogen.cloud(rung, shape, 100_000, 1), HydrogenTest::distance);
                assertEquals(expected, average / Hydrogen.RADIUS.si, 0.02 * expected, "rung " + rung + ", shape " + shape);
            }
        }
    }

    /// The exact average of cos² is 1/3 for a ball, 3/5 for shape 1 and 11/21 for shape 2.
    @Test
    void theCloudHasTheRightShape() {
        double[] expected = {1 / 3.0, 3 / 5.0, 11 / 21.0};
        for (int shape = 0; shape < 3; shape++) {
            double up = average(Hydrogen.cloud(3, shape, 100_000, 2),
                    place -> Math.pow(place.z().si / distance(place), 2));
            assertEquals(expected[shape], up, 0.01);
        }
    }

    @Test
    void aRungHasOnlyItsOwnShapes() {
        assertThrows(IllegalArgumentException.class, () -> Hydrogen.cloud(2, 2, 10, 1));
        assertThrows(IllegalArgumentException.class, () -> Hydrogen.cloud(0, 0, 10, 1));
        assertEquals(10, Hydrogen.cloud(2, 1, 10, 1).size());
    }
}
