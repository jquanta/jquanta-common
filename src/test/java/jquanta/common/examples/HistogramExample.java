package jquanta.common.examples;

import jquanta.common.charts.HistogramAnimation;

import java.util.Random;

/**
 * Throws two dice again and again, and counts the sums. The black marks are the chances that you can calculate. Run it to
 * see what HistogramAnimation can do.
 */
public class HistogramExample {

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static HistogramAnimation create() {
        Random random = new Random();
        HistogramAnimation dice = new HistogramAnimation("Two dice");
        dice.setWholeNumbers(2, 12);
        dice.setName("Sum of two dice");
        dice.setExperiment(() -> (1 + random.nextInt(6)) + (1 + random.nextInt(6)));
        // 1 way to throw 2, 2 ways to throw 3, ... 6 ways to throw 7, ... and 1 way to throw 12, out of 36
        double[] chances = new double[11];
        for (int sum = 2; sum <= 12; sum++) {
            chances[sum - 2] = (6 - Math.abs(sum - 7)) / 36.0;
        }
        dice.setExpected(chances);
        dice.setMostValues(100_000);
        return dice;
    }
}
