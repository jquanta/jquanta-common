package jquanta.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class FractionTest {

    private static final Fraction HALF = new Fraction(1, 2);

    @Test
    public void testSimplestWay() {
        assertEquals(HALF, new Fraction(2, 4));
        assertEquals(new Fraction(-1, 2), new Fraction(1, -2));
        assertEquals(HALF, new Fraction(-2, -4));
        assertEquals(Fraction.ZERO, new Fraction(0, -5));
        assertThrows(IllegalArgumentException.class, () -> new Fraction(1, 0));
    }

    @Test
    public void testPlus() {
        assertEquals(new Fraction(5, 6), HALF.plus(new Fraction(1, 3)));
        assertEquals(new Fraction(7, 12), new Fraction(1, 4).plus(new Fraction(1, 3)));
        assertEquals(Fraction.ZERO, HALF.plus(new Fraction(-1, 2)));
        assertEquals(new Fraction(1, 6), new Fraction(-1, 3).plus(HALF));
        assertEquals(HALF, HALF.plus(Fraction.ZERO));
    }

    @Test
    public void testTimes() {
        assertEquals(new Fraction(1, 6), HALF.times(new Fraction(1, 3)));
        assertEquals(new Fraction(9, 1), HALF.times(new Fraction(18, 1)));
        assertEquals(0.75, new Fraction(3, 4).value());
    }

    @Test
    public void testLargeBottoms() {
        Fraction small = new Fraction(1, 1L << 60);
        assertEquals(new Fraction(1, 1L << 59), small.plus(small));
        assertThrows(ArithmeticException.class, () -> small.times(small));
        assertThrows(ArithmeticException.class, () -> new Fraction(Long.MIN_VALUE, -1));
        assertThrows(ArithmeticException.class, () -> new Fraction(1, Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> small.plus(new Fraction(1, 3_000_000_001L)));
    }

    @Test
    public void testText() {
        assertEquals("3/4", new Fraction(3, 4).toString());
        assertEquals("3", new Fraction(6, 2).toString());
    }
}
