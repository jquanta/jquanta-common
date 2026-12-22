package jquanta.common;

/// An exact number, always written in the simplest way: 2/4 becomes 1/2. The number above the line is the numerator, the
/// number below it the denominator. It stops with an [ArithmeticException] if a number gets too large, so it never
/// gives a wrong answer.
public record Fraction(long numerator, long denominator) {

    /// Zero: 0/1.
    public static final Fraction ZERO = new Fraction(0, 1);
    /// One: 1/1.
    public static final Fraction ONE = new Fraction(1, 1);

    /// Makes the fraction, and writes it in the simplest way at once: `new Fraction(2, -4)` is -1/2.
    ///
    /// @throws IllegalArgumentException if the denominator is 0
    public Fraction {
        if (denominator == 0) {
            throw new IllegalArgumentException("You can't divide by 0");
        }
        if (numerator == Long.MIN_VALUE || denominator == Long.MIN_VALUE) {
            // Java has no long that is the opposite of this one
            throw new ArithmeticException("long overflow");
        }
        long divisor = greatestDivisor(numerator, denominator);
        // A minus always goes to the numerator
        if (denominator / divisor < 0) {
            divisor = -divisor;
        }
        numerator = numerator / divisor;
        denominator = denominator / divisor;
    }

    /// This fraction plus the other one: 1/2 + 1/3 = 5/6.
    public Fraction plus(Fraction other) {
        // With the smallest denominator that fits both, the numbers stay as small as possible
        long otherPart = other.denominator / greatestDivisor(denominator, other.denominator);
        long newDenominator = Math.multiplyExact(denominator, otherPart);
        long mine = Math.multiplyExact(numerator, otherPart);
        long theirs = Math.multiplyExact(other.numerator, newDenominator / other.denominator);
        return new Fraction(Math.addExact(mine, theirs), newDenominator);
    }

    /// This fraction times the other one: 1/2 · 2/3 = 1/3.
    public Fraction times(Fraction other) {
        return new Fraction(Math.multiplyExact(numerator, other.numerator), Math.multiplyExact(denominator, other.denominator));
    }

    /// As a decimal number, which is almost the same.
    public double value() {
        return (double) numerator / denominator;
    }

    /// For example 3/4, or only 3 for a whole number.
    @Override
    public String toString() {
        return denominator == 1 ? "" + numerator : numerator + "/" + denominator;
    }

    /// The largest number that divides both, found in the way of Euclid.
    private static long greatestDivisor(long a, long b) {
        while (b != 0) {
            long rest = a % b;
            a = b;
            b = rest;
        }
        return a;
    }
}
