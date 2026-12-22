package jquanta.common;

import java.math.BigInteger;

/// An exact number, always written in the simplest way: 2/4 becomes 1/2. The number above the line is the numerator, the
/// number below it the denominator. It stops with an [ArithmeticException] if a number of the answer is too large for a
/// long, so it never gives a wrong answer. Numbers on the way to the answer may be larger.
public record Fraction(long numerator, long denominator) {

    /// Zero: 0/1.
    public static final Fraction ZERO = new Fraction(0, 1);
    /// One: 1/1.
    public static final Fraction ONE = new Fraction(1, 1);

    /// Makes the fraction, and writes it in the simplest way at once: `new Fraction(2, -4)` is -1/2.
    ///
    /// @throws IllegalArgumentException if the denominator is 0
    /// @throws ArithmeticException      if the simplest way has a number that is too large for a long, such as
    ///                                  `new Fraction(Long.MIN_VALUE, -1)`
    public Fraction {
        if (denominator == 0) {
            throw new IllegalArgumentException("You can't divide by 0");
        }
        BigInteger[] simplest = simplest(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator));
        numerator = simplest[0].longValue();
        denominator = simplest[1].longValue();
    }

    /// This fraction plus the other one: 1/2 + 1/3 = 5/6.
    public Fraction plus(Fraction other) {
        BigInteger top = big(numerator).multiply(big(other.denominator)).add(big(other.numerator).multiply(big(denominator)));
        return of(top, big(denominator).multiply(big(other.denominator)));
    }

    /// This fraction times the other one: 1/2 · 2/3 = 1/3.
    public Fraction times(Fraction other) {
        return of(big(numerator).multiply(big(other.numerator)), big(denominator).multiply(big(other.denominator)));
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

    /// Java's BigInteger has no largest value, so the numbers on the way to the answer never get too large.
    private static Fraction of(BigInteger numerator, BigInteger denominator) {
        BigInteger[] simplest = simplest(numerator, denominator);
        return new Fraction(simplest[0].longValue(), simplest[1].longValue());
    }

    private static BigInteger big(long number) {
        return BigInteger.valueOf(number);
    }

    /// Divides both by the largest number that divides both, and puts a minus in the numerator.
    private static BigInteger[] simplest(BigInteger numerator, BigInteger denominator) {
        BigInteger divisor = numerator.gcd(denominator);
        if (denominator.signum() < 0) {
            divisor = divisor.negate();
        }
        BigInteger top = numerator.divide(divisor);
        BigInteger bottom = denominator.divide(divisor);
        if (top.bitLength() >= Long.SIZE || bottom.bitLength() >= Long.SIZE) {
            throw new ArithmeticException("The fraction " + top + "/" + bottom + " has a number that is too large for a long");
        }
        return new BigInteger[] {top, bottom};
    }
}
