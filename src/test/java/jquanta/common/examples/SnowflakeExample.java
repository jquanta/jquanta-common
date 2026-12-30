package jquanta.common.examples;

import jquanta.common.atoms.Crystal;
import jquanta.common.charts.AtomAnimation;
import org.djunits.quantity.Angle;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;

/**
 * Why does a snowflake have six sides? Fly out of a piece of ice, and look at the shape of the smallest rings. Run it to see
 * what AtomAnimation can do.
 */
public class SnowflakeExample {

    /** From the middle to each of the six sides, in meters. */
    private static final double TO_THE_SIDE = 2.35e-9;

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static AtomAnimation create() {
        AtomAnimation ice = new AtomAnimation("Ice");
        Crystal crystal = Crystal.ice();
        for (int i = -7; i <= 7; i++) {
            for (int j = -4; j <= 4; j++) {
                for (int k = 0; k < 2; k++) {
                    double x = i * crystal.width().si;
                    // Now the middle of a ring is at (0, 0)
                    double y = (j - 2 / 3.0) * crystal.depth().si;
                    double z = k * crystal.height().si;
                    for (int molecule = 0; molecule < crystal.atoms().size(); molecule += 3) {
                        Vector3.Col<Length> oxygen = crystal.atoms().get(molecule).place();
                        if (isInside(oxygen.x().si + x, oxygen.y().si + y)) {
                            for (Crystal.Atom atom : crystal.atoms().subList(molecule, molecule + 3)) {
                                ice.addAtom(new Crystal.Atom(atom.element(), atom.radius(), Vector3.Col.of(
                                        Length.ofSi(atom.place().x().si + x), Length.ofSi(atom.place().y().si + y),
                                        Length.ofSi(atom.place().z().si + z))));
                            }
                        }
                    }
                }
            }
        }
        ice.addBonds("Oxygen", "Hydrogen", new Length(110, Length.Unit.pm));
        ice.lookFrom(Angle.ofSi(0.2), Angle.ofSi(Math.PI / 2));
        return ice;
    }

    /** If this place is inside the hexagon. */
    private static boolean isInside(double x, double y) {
        for (int side = 0; side < 6; side++) {
            double angle = side * Math.PI / 3;
            if (x * Math.cos(angle) + y * Math.sin(angle) > TO_THE_SIDE) {
                return false;
            }
        }
        return true;
    }
}
