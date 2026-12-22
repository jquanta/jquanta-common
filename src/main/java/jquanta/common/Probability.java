package jquanta.common;

import java.util.Locale;

/// A chance between 0 (it never happens) and 1 (it always happens). Nothing else is possible.
public record Probability(double value) {

    /// Makes the probability.
    ///
    /// @throws IllegalArgumentException if the value is not between 0 and 1
    public Probability {
        // Written like this, it also refuses NaN, for example from 0 wins in 0 games
        if (!(value >= 0 && value <= 1)) {
            throw new IllegalArgumentException("A probability is between 0 and 1, not " + value);
        }
    }

    /// The part of all cases in which it happens, for example 3 wins in 10 games.
    public static Probability of(int wins, int games) {
        return new Probability((double) wins / games);
    }

    /// The chance that it does not happen.
    public Probability not() {
        return new Probability(1 - value);
    }

    /// The chance that both happen. Be careful if the first one changes the chance of the second: you need the chance of the
    /// second, if you know already that the first one happened.
    public Probability and(Probability second) {
        return new Probability(value * second.value);
    }

    /// The chance that it happens at least once, if you try this many times. One try must not change the next one.
    public Probability atLeastOnce(int tries) {
        if (tries < 0) {
            throw new IllegalArgumentException("You can't try " + tries + " times");
        }
        return new Probability(1 - Math.pow(1 - value, tries));
    }

    /// As a percentage, for example 33.3%, always with a dot, whatever language the computer uses.
    @Override
    public String toString() {
        return String.format(Locale.ENGLISH, "%.1f%%", 100 * value);
    }
}
