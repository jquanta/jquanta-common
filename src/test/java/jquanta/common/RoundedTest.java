package jquanta.common;

import org.djunits.quantity.Length;
import org.djunits.quantity.Speed;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class RoundedTest {

    @Test
    public void testThreeDigits() {
        Assertions.assertEquals("9.84 m", Rounded.text(new Length(9.8379, Length.Unit.m), Length.Unit.m));
        Assertions.assertEquals("0.0123 m", Rounded.text(new Length(0.012345, Length.Unit.m), Length.Unit.m));
    }

    @Test
    public void testLargeNumbersHaveNoExponent() {
        Assertions.assertEquals("123000 m", Rounded.text(new Length(123_456, Length.Unit.m), Length.Unit.m));
    }

    @Test
    public void testConvertsToTheUnit() {
        Assertions.assertEquals("36 km/h", Rounded.text(new Speed(10, Speed.Unit.m_s), Speed.Unit.km_h));
    }
}
