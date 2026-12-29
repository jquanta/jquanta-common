package jquanta.common.atoms;

import org.djunits.quantity.Length;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CrystalTest {

    /// The distances from this atom to all atoms of the element, also in the blocks around it, from near to far.
    private static List<Double> distances(Crystal crystal, Crystal.Atom from, String element) {
        List<Double> distances = new ArrayList<>();
        for (Crystal.Atom atom : crystal.atoms()) {
            for (int copy = 0; atom.element().equals(element) && copy < 27; copy++) {
                double x = atom.place().x().si - from.place().x().si + (copy / 9 - 1) * crystal.width().si;
                double y = atom.place().y().si - from.place().y().si + (copy / 3 % 3 - 1) * crystal.depth().si;
                double z = atom.place().z().si - from.place().z().si + (copy % 3 - 1) * crystal.height().si;
                double distance = Math.sqrt(x * x + y * y + z * z) * 1e12;
                if (distance > 0.001) {
                    distances.add(distance);
                }
            }
        }
        return distances.stream().sorted().toList();
    }

    /// The mass of the block divided by its volume, in kilograms per cubic meter. The masses are in atomic mass units.
    private static double density(Crystal crystal, double mass) {
        return mass * 1.66054e-27 / (crystal.width().si * crystal.depth().si * crystal.height().si);
    }

    @Test
    void everySodiumTouchesSixChlorines() {
        Crystal salt = Crystal.salt();
        for (Crystal.Atom atom : salt.atoms()) {
            List<Double> others = distances(salt, atom, atom.element().equals("Sodium") ? "Chlorine" : "Sodium");
            assertEquals(282, others.get(0), 0.1);
            assertEquals(282, others.get(5), 0.1);
            assertTrue(others.get(6) > 400);
        }
        assertEquals(2165, density(salt, 4 * (22.990 + 35.45)), 10);
    }

    @Test
    void everyCarbonHoldsFourOthers() {
        Crystal diamond = Crystal.diamond();
        for (Crystal.Atom atom : diamond.atoms()) {
            List<Double> others = distances(diamond, atom, "Carbon");
            assertEquals(154.5, others.get(0), 0.1);
            assertEquals(154.5, others.get(3), 0.1);
            assertTrue(others.get(4) > 250);
        }
        assertEquals(3515, density(diamond, 8 * 12.011), 10);
    }

    @Test
    void everyMoleculeOfIceHasFourNeighborsAndTwoHydrogens() {
        Crystal ice = Crystal.ice();
        assertEquals(24, ice.atoms().size());
        for (int i = 0; i < 24; i += 3) {
            Crystal.Atom oxygen = ice.atoms().get(i);
            assertEquals("Oxygen", oxygen.element());
            List<Double> molecules = distances(ice, oxygen, "Oxygen");
            assertEquals(276, molecules.get(0), 1);
            assertEquals(276, molecules.get(3), 1);
            assertTrue(molecules.get(4) > 400);

            // Its own two hydrogens, and those of two neighbors: never two on the same link
            List<Double> hydrogens = distances(ice, oxygen, "Hydrogen");
            assertEquals(100, hydrogens.get(1), 0.5);
            assertEquals(176, hydrogens.get(2), 1);
            assertEquals(176, hydrogens.get(3), 1);
            assertTrue(hydrogens.get(4) > 200);
        }
        // Ice is lighter than water, so it floats
        assertEquals(920, density(ice, 8 * 18.015), 5);
    }

    @Test
    void theAtomsCantChange() {
        assertThrows(UnsupportedOperationException.class, () -> Crystal.salt().atoms().clear());
        assertEquals("Ice", Crystal.ice().name());
        assertEquals(new Length(564.02, Length.Unit.pm).si, Crystal.salt().width().si, 1e-20);
    }
}
