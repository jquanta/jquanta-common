package jquanta.common.examples;

import jquanta.common.charts.LevelAnimation;
import org.djunits.quantity.Energy;

import static org.djunits.util.Constants.PLANCK;

/**
 * One atom of cesium in an atomic clock. It has two levels that are very close together, and it only goes to the higher one if a
 * photon with exactly the right energy comes by. That isn't light, but a microwave of 3.26 cm. Run it first, and then
 * {@link CesiumClockExample}, which makes a clock of it.
 * <p>
 * The two levels are called F = 3 and F = 4. The electron stays just as far from the nucleus. What changes is the direction of its
 * spin, compared to the spin of the nucleus: opposite at F = 3, and the same at F = 4. By itself, an atom almost never falls
 * back, so every time you see a new atom.
 */
public class CesiumAtomExample {

    /** The waves per second that belong to the jump. This number is exact, because it defines the second: see www.bipm.org. */
    public static final double WAVES_PER_SECOND = 9_192_631_770.0;

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static LevelAnimation create() {
        LevelAnimation cesium = new LevelAnimation("An atom of cesium catches a microwave");
        // The energy of one photon: E = h f. Only the difference between the levels counts, so the highest one is 0
        cesium.addLevel("F = 3", Energy.ofSi(-PLANCK.si * WAVES_PER_SECOND));
        cesium.addLevel("F = 4", Energy.ofSi(0));
        cesium.addJump("F = 3", "F = 4");
        return cesium;
    }
}
