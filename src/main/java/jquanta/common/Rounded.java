package jquanta.common;

import org.djunits.quantity.Temperature;
import org.djunits.quantity.def.AbsQuantity;
import org.djunits.quantity.def.Quantity;
import org.djunits.quantity.def.Reference;
import org.djunits.unit.UnitInterface;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/// Shows a quantity with three digits, such as 9.84 m. More digits only look precise: we don't know the drag of a skydiver
/// that well.
///
/// There are always three digits, also when they are zeros: 9.80 m means that the third digit is known, and is a 0. A very
/// large or very small number gets a power of ten, such as 1.99 · 10³⁰ kg for the mass of the Sun. That happens from a
/// million, and below a thousandth.
///
/// Sometimes three digits hide what matters, such as a clock in space that runs 1.0000000004 times as fast. Then you choose
/// the number of digits yourself: `Rounded.text(speed, Speed.Unit.km_h, 5)`.
public final class Rounded {

    private static final int DIGITS = 3;
    /// A double has at most 17 digits that mean something.
    private static final int MOST_DIGITS = 17;
    /// Plain numbers go from 0.00100 to 999000 with three digits. Outside of that, a number gets a power of ten.
    private static final int SMALLEST_PLAIN_POWER = -3;
    private static final int LARGEST_PLAIN_POWER = 5;
    private static final String SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹";

    private Rounded() {
    }

    /// For example "9.84 m".
    public static <Q extends Quantity<Q>> String text(Quantity<Q> quantity, UnitInterface<Q> unit) {
        return text(quantity, unit, DIGITS);
    }

    /// With as many digits as you choose: 9.8432 m with 2 digits is "9.8 m", and with 4 digits "9.843 m".
    ///
    /// @throws IllegalArgumentException if digits is not 1 to 17
    public static <Q extends Quantity<Q>> String text(Quantity<Q> quantity, UnitInterface<Q> unit, int digits) {
        return number(quantity.getInUnit(unit), digits) + " " + unit.getDisplayAbbreviation();
    }

    /// For a quantity that is counted from a fixed point, such as a [Temperature]: for example "20.0 °C". The unit of a
    /// temperature also tells where it is counted from, so 20 °C in kelvin is "293 K".
    public static <A extends AbsQuantity<A, Q, R>, Q extends Quantity<Q>, R extends Reference<R, A, Q>> String text(
            AbsQuantity<A, Q, R> value, UnitInterface<Q> unit) {
        return text(value, unit, DIGITS);
    }

    /// A quantity from a fixed point, with as many digits as you choose: 20 °C in kelvin with 5 digits is "293.15 K".
    ///
    /// @throws IllegalArgumentException if digits is not 1 to 17
    public static <A extends AbsQuantity<A, Q, R>, Q extends Quantity<Q>, R extends Reference<R, A, Q>> String text(
            AbsQuantity<A, Q, R> value, UnitInterface<Q> unit, int digits) {
        return number(inUnit(value, unit), digits) + " " + unit.getDisplayAbbreviation();
    }

    /// The number in this unit. For a temperature, the unit also chooses the zero: 0 °C or 0 K.
    @SuppressWarnings("unchecked")
    private static <A extends AbsQuantity<A, Q, R>, Q extends Quantity<Q>, R extends Reference<R, A, Q>> double inUnit(
            AbsQuantity<A, Q, R> value, UnitInterface<Q> unit) {
        if (value instanceof Temperature && unit instanceof Temperature.Unit temperatureUnit) {
            R zero = (R) new Temperature(0, temperatureUnit).getReference();
            return value.relativeTo(zero).getInUnit(unit);
        }
        return value.getInUnit(unit);
    }

    /// The number with so many digits. With three: 9.84, 9.80, 123000 or 1.99 · 10³⁰.
    static String number(double value, int digits) {
        if (digits < 1 || digits > MOST_DIGITS) {
            throw new IllegalArgumentException("A number can have 1 to " + MOST_DIGITS + " digits, not " + digits + ".");
        }
        if (Double.isNaN(value)) {
            return "NaN";
        }
        if (Double.isInfinite(value)) {
            return value > 0 ? "∞" : "-∞";
        }
        if (value == 0) {
            // Also -0.0, which is the same number
            return "0";
        }
        // valueOf, and not new BigDecimal: 0.1 is then really 0.1, and not 0.1000000000000000055511151231257827
        BigDecimal rounded = BigDecimal.valueOf(value).round(new MathContext(digits, RoundingMode.HALF_UP));
        int power = rounded.precision() - rounded.scale() - 1;
        if (power >= SMALLEST_PLAIN_POWER && power <= LARGEST_PLAIN_POWER) {
            return rounded.setScale(Math.max(0, digits - 1 - power), RoundingMode.HALF_UP).toPlainString();
        }
        String front = rounded.movePointLeft(power).setScale(digits - 1, RoundingMode.HALF_UP).toPlainString();
        return front + " · 10" + superscript(power);
    }

    private static String superscript(int power) {
        StringBuilder text = new StringBuilder(power < 0 ? "⁻" : "");
        for (char digit : Integer.toString(Math.abs(power)).toCharArray()) {
            text.append(SUPERSCRIPTS.charAt(digit - '0'));
        }
        return text.toString();
    }
}
