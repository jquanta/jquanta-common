package jquanta.common;

import java.util.Locale;

/// A chance between 0 (it never happens) and 1 (it always happens). Nothing else is possible.
public record Probability(double value) {

    /// Makes the probability.
    ///
    /// @throws IllegalArgumentException if the value is not between 0 and 1
    public Probability {
        // Written like this, it also refuses NaN
        if (!(value >= 0 && value <= 1)) {
            throw new IllegalArgumentException("A probability is between 0 and 1, not " + value);
        }
        // -0.0 is the same chance as 0.0, so it is also equal to it
        value = value + 0.0;
    }

    /// The part of all cases in which it happens, for example 3 wins in 10 games.
    ///
    /// @throws IllegalArgumentException if there are no games, or fewer games than wins, or a number is negative
    public static Probability of(int wins, int games) {
        if (games <= 0 || wins < 0 || wins > games) {
            throw new IllegalArgumentException("You can't win " + wins + " times in " + games + " games");
        }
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
        if (value == 1) {
            return tries == 0 ? new Probability(0) : this;
        }
        // 1 - (1 - p)ⁿ, but computed in a way that stays precise when p is very small
        return new Probability(-Math.expm1(tries * Math.log1p(-value)));
    }

    /// As a percentage, for example 33.3%, always with a dot, whatever language the computer uses. A chance that is not 0,
    /// but too small to see with one decimal, is "< 0.1%". And one that is almost certain, but not quite, is "> 99.9%".
    @Override
    public String toString() {
        if (value > 0 && value < 0.0005) {
            return "< 0.1%";
        }
        if (value < 1 && value >= 0.9995) {
            return "> 99.9%";
        }
        return String.format(Locale.ENGLISH, "%.1f%%", 100 * value);
    }
}
