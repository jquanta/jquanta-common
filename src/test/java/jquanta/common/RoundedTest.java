package jquanta.common;

import org.djunits.quantity.Length;
import org.djunits.quantity.Mass;
import org.djunits.quantity.Speed;
import org.djunits.quantity.Temperature;
import org.djunits.quantity.Time;
import org.djunits.quantity.Duration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class RoundedTest {

    @Test
    public void testThreeDigits() {
        assertEquals("9.84 m", Rounded.text(new Length(9.8379, Length.Unit.m), Length.Unit.m));
        assertEquals("0.0123 m", Rounded.text(new Length(0.012345, Length.Unit.m), Length.Unit.m));
        assertEquals("-9.84 m", Rounded.text(new Length(-9.8379, Length.Unit.m), Length.Unit.m));
    }

    @Test
    public void testZerosAtTheEndStay() {
        // The third digit is known, so it is shown, also when it is a 0
        assertEquals("9.80 m", Rounded.text(new Length(9.8, Length.Unit.m), Length.Unit.m));
        assertEquals("36.0 km/h", Rounded.text(new Speed(10, Speed.Unit.m_s), Speed.Unit.km_h));
        assertEquals("1.00 m", Rounded.text(new Length(0.9996, Length.Unit.m), Length.Unit.m));
        assertEquals("1000 m", Rounded.text(new Length(999.7, Length.Unit.m), Length.Unit.m));
        assertEquals("0 m", Rounded.text(Length.ZERO, Length.Unit.m));
        assertEquals("0 m", Rounded.text(new Length(-0.0, Length.Unit.m), Length.Unit.m));
    }

    @Test
    public void testRoundsTheNumberThatYouWrote() {
        // As a double, 0.125 is exact and 1.005 is a little less than 1.005; the text rounds what you see
        assertEquals("0.125 m", Rounded.text(new Length(0.125, Length.Unit.m), Length.Unit.m));
        assertEquals("1.01 m", Rounded.text(new Length(1.005, Length.Unit.m), Length.Unit.m));
        assertEquals("0.300 m", Rounded.text(new Length(0.1 + 0.2, Length.Unit.m), Length.Unit.m));
    }

    @Test
    public void testLargeNumbersUpToAMillionHaveNoPower() {
        assertEquals("123000 m", Rounded.text(new Length(123_456, Length.Unit.m), Length.Unit.m));
        assertEquals("1.00 · 10⁶ m", Rounded.text(new Length(999_999.7, Length.Unit.m), Length.Unit.m));
        assertEquals("0.00123 m", Rounded.text(new Length(0.0012345, Length.Unit.m), Length.Unit.m));
    }

    @Test
    public void testVeryLargeAndVerySmallNumbersHaveAPowerOfTen() {
        assertEquals("1.99 · 10³⁰ kg", Rounded.text(new Mass(1.989e30, Mass.Unit.kg), Mass.Unit.kg));
        assertEquals("6.67 · 10⁻¹¹ m", Rounded.text(new Length(6.674e-11, Length.Unit.m), Length.Unit.m));
        assertEquals("-1.60 · 10⁻¹⁹ m", Rounded.text(new Length(-1.6e-19, Length.Unit.m), Length.Unit.m));
        assertEquals("9.99 · 10⁻⁴ m", Rounded.text(new Length(0.000999, Length.Unit.m), Length.Unit.m));
    }

    @Test
    public void testNoNumber() {
        assertEquals("∞ m", Rounded.text(new Length(Double.POSITIVE_INFINITY, Length.Unit.m), Length.Unit.m));
        assertEquals("-∞ m", Rounded.text(new Length(Double.NEGATIVE_INFINITY, Length.Unit.m), Length.Unit.m));
        assertEquals("NaN m", Rounded.text(new Length(Double.NaN, Length.Unit.m), Length.Unit.m));
    }

    @Test
    public void testTemperatures() {
        Temperature warm = new Temperature(20, Temperature.Unit.degC);
        assertEquals("20.0 °C", Rounded.text(warm, Temperature.Unit.degC));
        // The unit also chooses where the temperature is counted from
        assertEquals("293 K", Rounded.text(warm, Temperature.Unit.K));
        assertEquals("68.0 °F", Rounded.text(warm, Temperature.Unit.degF));
        assertEquals("-273 °C", Rounded.text(new Temperature(0, Temperature.Unit.K), Temperature.Unit.degC));
    }

    @Test
    public void testOtherQuantitiesFromAFixedPoint() {
        Time later = new Time(new Duration(90, Duration.Unit.s), Time.Reference.UNIX);
        assertEquals("1.50 min", Rounded.text(later, Duration.Unit.min));
    }

    @Test
    public void testYouChooseTheDigits() {
        Length length = new Length(9.8432, Length.Unit.m);
        assertEquals("10 m", Rounded.text(length, Length.Unit.m, 1));
        assertEquals("9.8 m", Rounded.text(length, Length.Unit.m, 2));
        assertEquals("9.843 m", Rounded.text(length, Length.Unit.m, 4));
        assertEquals("9.8432000 m", Rounded.text(length, Length.Unit.m, 8));
        // What three digits hide: a clock in space runs a tiny bit faster
        assertEquals("1.00 s", Rounded.text(new Duration(1.0000000004, Duration.Unit.s), Duration.Unit.s));
        assertEquals("1.0000000004 s", Rounded.text(new Duration(1.0000000004, Duration.Unit.s), Duration.Unit.s, 11));
        assertEquals("2026 s", Rounded.text(new Duration(2026, Duration.Unit.s), Duration.Unit.s, 4));
        assertEquals("6.674 · 10⁻¹¹ m", Rounded.text(new Length(6.6743e-11, Length.Unit.m), Length.Unit.m, 4));
        assertEquals("2.99792458 · 10⁸ m", Rounded.text(new Length(299_792_458, Length.Unit.m), Length.Unit.m, 9));
        assertEquals("293.15 K", Rounded.text(new Temperature(20, Temperature.Unit.degC), Temperature.Unit.K, 5));
        assertEquals("NaN m", Rounded.text(new Length(Double.NaN, Length.Unit.m), Length.Unit.m, 5));
    }

    @Test
    public void testOneToSeventeenDigits() {
        Length length = new Length(1, Length.Unit.m);
        assertEquals("1.0000000000000000 m", Rounded.text(length, Length.Unit.m, 17));
        for (int wrong : new int[] {0, -1, 18}) {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Rounded.text(length, Length.Unit.m, wrong));
            assertEquals("A number can have 1 to 17 digits, not " + wrong + ".", refusal.getMessage());
        }
        assertThrows(IllegalArgumentException.class,
                () -> Rounded.text(new Temperature(20, Temperature.Unit.degC), Temperature.Unit.K, 0));
    }
}
