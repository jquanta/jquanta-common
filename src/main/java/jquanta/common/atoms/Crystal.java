package jquanta.common.atoms;

import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;

import java.util.ArrayList;
import java.util.List;

/// A crystal: a small block of atoms that comes back again and again, in all directions, like the bricks of a wall.
///
/// @param name   the name, such as Salt
/// @param width  how large the block is in the direction of x
/// @param depth  how large it is in the direction of y
/// @param height how large it is in the direction of z
/// @param atoms  the atoms of one block
public record Crystal(String name, Length width, Length depth, Length height, List<Atom> atoms) {

    /// One atom of a crystal.
    ///
    /// @param element the name of the element, such as Sodium
    /// @param radius  how large the atom is. In salt, that's how large it really is. Diamond and ice have smaller balls, so you can
    ///                look between them
    /// @param place   where its middle is
    public record Atom(String element, Length radius, Vector3.Col<Length> place) {
    }

    /// In water, this is how far a hydrogen atom is from its oxygen atom, in picometers.
    private static final double OXYGEN_TO_HYDROGEN = 100;

    /// A crystal with a list of atoms that can't change anymore.
    public Crystal {
        atoms = List.copyOf(atoms);
    }

    /// Salt from the kitchen: sodium and chlorine take turns, in every direction. The atoms are charged. The block is 564 picometers
    /// wide, and the radii are those of Shannon (1976).
    public static Crystal salt() {
        double side = 564.02;
        List<Atom> atoms = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            int x = i / 4;
            int y = i / 2 % 2;
            int z = i % 2;
            boolean sodium = (x + y + z) % 2 == 0;
            atoms.add(atom(sodium ? "Sodium" : "Chlorine", sodium ? 102 : 181, x * side / 2, y * side / 2, z * side / 2));
        }
        return new Crystal("Salt", picometers(side), picometers(side), picometers(side), atoms);
    }

    /// Diamond: only carbon, and every atom holds four others. The block is 356.7 picometers wide.
    public static Crystal diamond() {
        double side = 356.7;
        double[][] corners = {{0, 0, 0}, {0, 0.5, 0.5}, {0.5, 0, 0.5}, {0.5, 0.5, 0}};
        List<Atom> atoms = new ArrayList<>();
        for (double[] corner : corners) {
            for (double shift : new double[] {0, 0.25}) {
                atoms.add(atom("Carbon", 42, (corner[0] + shift) * side, (corner[1] + shift) * side, (corner[2] + shift) * side));
            }
        }
        return new Crystal("Diamond", picometers(side), picometers(side), picometers(side), atoms);
    }

    /// Ice from the freezer. If you look along the z-axis, you see hexagons. That's why a snowflake has six sides. Every molecule
    /// is an oxygen atom, followed by its two hydrogen atoms.
    ///
    /// In real ice, it differs from place to place which way a molecule is turned. Here, all blocks are the same.
    public static Crystal ice() {
        double width = 451.8;
        double depth = width * Math.sqrt(3);
        double height = 735.6;
        // Two layers that are not flat: their atoms go up and down by a third of the distance between two molecules
        double link = height * 3 / 8;
        double[][] oxygen = new double[8][];
        for (int i = 0; i < 8; i++) {
            boolean shifted = i % 2 == 1;
            boolean second = i / 2 % 2 == 1;
            boolean top = i >= 4;
            double y = (second ? 1 / 3.0 : 0) + (shifted ? 0.5 : 0);
            double z = top ? link + (second ? link / 3 : 0) : second ? -link / 3 : 0;
            oxygen[i] = new double[] {shifted ? width / 2 : 0, y * depth, z};
        }
        double[] block = {width, depth, height};
        List<Atom> atoms = new ArrayList<>();
        for (double[][] arms : hydrogens(oxygen, block, link)) {
            double[] middle = arms[0];
            atoms.add(atom("Oxygen", 62, middle[0], middle[1], middle[2]));
            for (int arm = 1; arm < arms.length; arm++) {
                double part = OXYGEN_TO_HYDROGEN / link;
                atoms.add(atom("Hydrogen", 36, middle[0] + arms[arm][0] * part, middle[1] + arms[arm][1] * part,
                        middle[2] + arms[arm][2] * part));
            }
        }
        return new Crystal("Ice", picometers(width), picometers(depth), picometers(height), atoms);
    }

    /// Every molecule has four neighbors, and there is one hydrogen atom between every two of them. So follow the links from one
    /// molecule to the next until there are none left. You leave every molecule as often as you come in: twice. Then it gets the
    /// hydrogen atoms on the links by which you left.
    ///
    /// @return for every molecule: its place, and the directions of its two hydrogen atoms
    private static List<double[][]> hydrogens(double[][] oxygen, double[] block, double link) {
        List<List<double[]>> directions = new ArrayList<>();
        List<List<Integer>> neighbors = new ArrayList<>();
        List<double[][]> found = new ArrayList<>();
        for (double[] from : oxygen) {
            List<double[]> ways = new ArrayList<>();
            List<Integer> others = new ArrayList<>();
            for (int other = 0; other < oxygen.length; other++) {
                for (int copy = 0; copy < 27; copy++) {
                    double[] way = {oxygen[other][0] - from[0] + (copy / 9 - 1) * block[0],
                            oxygen[other][1] - from[1] + (copy / 3 % 3 - 1) * block[1],
                            oxygen[other][2] - from[2] + (copy % 3 - 1) * block[2]};
                    double length = Math.sqrt(way[0] * way[0] + way[1] * way[1] + way[2] * way[2]);
                    if (length > 0 && length < 1.1 * link) {
                        ways.add(way);
                        others.add(other);
                    }
                }
            }
            directions.add(ways);
            neighbors.add(others);
            found.add(new double[][] {from, null, null});
        }
        for (int start = 0; start < oxygen.length; start++) {
            int at = start;
            while (!directions.get(at).isEmpty()) {
                double[] way = directions.get(at).removeFirst();
                int next = neighbors.get(at).removeFirst();
                found.get(at)[found.get(at)[1] == null ? 1 : 2] = way;
                removeWayBack(directions.get(next), neighbors.get(next), way);
                at = next;
            }
        }
        return found;
    }

    private static void removeWayBack(List<double[]> ways, List<Integer> others, double[] way) {
        for (int i = 0; i < ways.size(); i++) {
            double[] back = ways.get(i);
            if (Math.abs(back[0] + way[0]) + Math.abs(back[1] + way[1]) + Math.abs(back[2] + way[2]) < 1) {
                ways.remove(i);
                others.remove(i);
                return;
            }
        }
    }

    private static Atom atom(String element, double radius, double x, double y, double z) {
        return new Atom(element, picometers(radius), Vector3.Col.of(picometers(x), picometers(y), picometers(z)));
    }

    private static Length picometers(double number) {
        return new Length(number, Length.Unit.pm);
    }
}
