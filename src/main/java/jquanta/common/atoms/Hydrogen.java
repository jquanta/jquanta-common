package jquanta.common.atoms;

import org.djunits.quantity.Energy;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.djunits.util.Constants.LIGHTSPEED;
import static org.djunits.util.Constants.PLANCK;

/// The atom of hydrogen: one electron around one proton. The electron can't have just any energy. It stands on a ladder, and can
/// only be on a rung, never in between. Niels Bohr found this rule in 1913.
///
/// Rung 1 is the lowest one. The energy is zero at the top of the ladder, where the electron is free, so all rungs are below zero.
///
/// The electron isn't a small ball that goes around the proton. You can only say where you will probably find it, and that is a
/// [#cloud].
public final class Hydrogen {

    /// How much energy it takes to free the electron from the lowest rung. Source: the NIST Atomic Spectra Database.
    public static final Energy IONIZATION = new Energy(13.598434, Energy.Unit.eV);

    /// How far the electron probably is from the proton, on the lowest rung: the Bohr radius. Source: CODATA 2022.
    public static final Length RADIUS = new Length(52.9177210544, Length.Unit.pm);

    private static final int STEPS = 4000;

    private Hydrogen() {
    }

    /// The energy of the electron on this rung: −13.6 eV / n².
    ///
    /// @throws IllegalArgumentException if the rung is below 1
    public static Energy energy(int rung) {
        if (rung < 1) {
            throw new IllegalArgumentException("The lowest rung is 1, not " + rung);
        }
        return IONIZATION.scaleBy(-1.0 / ((double) rung * rung));
    }

    /// The energy that the electron loses if it falls from a high rung to a low one. It leaves as one photon. An atom that catches
    /// such a photon does the opposite: its electron jumps up.
    ///
    /// @throws IllegalArgumentException if the first rung is not the higher one
    public static Energy photon(int high, int low) {
        if (high <= low) {
            throw new IllegalArgumentException("Rung " + high + " is not above rung " + low);
        }
        return energy(high).subtract(energy(low));
    }

    /// The wavelength of the light of that photon, in empty space.
    public static Length wavelength(int high, int low) {
        return Length.ofSi(PLANCK.si * LIGHTSPEED.si / photon(high, low).si);
    }

    /// Places where you could find the electron, if you looked many times. There are more points where you find it more often. The
    /// proton is at (0, 0, 0).
    ///
    /// On a high rung, the cloud can have several shapes. Chemists give them a letter: shape 0 is a ball (s), shape 1 has two parts
    /// (p), shape 2 is d and shape 3 is f. This cloud is always the one that is round about the z-axis.
    ///
    /// @param rung   the rung of the ladder, from 1
    /// @param shape  from 0 to one less than the rung
    /// @param points how many places you want
    /// @param seed   with the same number, you get the same places again
    /// @throws IllegalArgumentException if this rung doesn't have this shape
    public static List<Vector3.Col<Length>> cloud(int rung, int shape, int points, long seed) {
        if (rung < 1 || shape < 0 || shape >= rung) {
            throw new IllegalArgumentException("Rung " + rung + " has no cloud with shape " + shape
                    + ". The shape is at least 0, and less than the rung.");
        }
        // Outside this, you almost never find the electron. In Bohr radii
        double farthest = 1.6 * rung * (rung + 3) + 8;
        double[] distances = new double[STEPS + 1];
        double[] heights = new double[STEPS + 1];
        for (int i = 0; i < STEPS; i++) {
            double distance = (i + 0.5) / STEPS * farthest;
            double wave = Math.exp(-distance / rung) * Math.pow(2 * distance / rung, shape)
                    * laguerre(rung - shape - 1, 2 * shape + 1, 2 * distance / rung);
            distances[i + 1] = distances[i] + wave * wave * distance * distance;
            double angular = legendre(shape, 2 * (i + 0.5) / STEPS - 1);
            heights[i + 1] = heights[i] + angular * angular;
        }

        Random random = new Random(seed);
        List<Vector3.Col<Length>> places = new ArrayList<>();
        for (int i = 0; i < points; i++) {
            double distance = pick(distances, random) * farthest * RADIUS.si;
            double up = 2 * pick(heights, random) - 1;
            double around = 2 * Math.PI * random.nextDouble();
            double sideways = distance * Math.sqrt(1 - up * up);
            places.add(Vector3.Col.of(Length.ofSi(sideways * Math.cos(around)), Length.ofSi(sideways * Math.sin(around)),
                    Length.ofSi(distance * up)));
        }
        return places;
    }

    /// Picks a place between 0 and 1. The sums tell how much chance there is up to each step.
    private static double pick(double[] sums, Random random) {
        double chance = random.nextDouble() * sums[STEPS];
        int before = 0;
        int after = STEPS;
        while (after - before > 1) {
            int middle = (before + after) / 2;
            if (sums[middle] <= chance) {
                before = middle;
            } else {
                after = middle;
            }
        }
        return (before + (chance - sums[before]) / (sums[after] - sums[before])) / STEPS;
    }

    /// The generalized Laguerre polynomial, for how the wave changes with the distance.
    private static double laguerre(int degree, int order, double x) {
        double before = 0;
        double now = 1;
        for (int i = 0; i < degree; i++) {
            double next = ((2 * i + 1 + order - x) * now - (i + order) * before) / (i + 1);
            before = now;
            now = next;
        }
        return now;
    }

    /// The Legendre polynomial, for how the wave changes from the top to the bottom.
    private static double legendre(int degree, double x) {
        double before = 0;
        double now = 1;
        for (int i = 0; i < degree; i++) {
            double next = ((2 * i + 1) * x * now - i * before) / (i + 1);
            before = now;
            now = next;
        }
        return now;
    }
}
