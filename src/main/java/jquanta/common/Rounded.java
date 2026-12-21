package jquanta.common;

import org.djunits.quantity.def.Quantity;
import org.djunits.unit.UnitInterface;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * Shows a quantity with three digits, such as 9.84 m. More digits only look precise: we don't know the drag of a skydiver
 * that well.
 */
public final class Rounded {

    private static final MathContext THREE_DIGITS = new MathContext(3);

    private Rounded() {
    }

    /** For example "9.84 m". */
    public static <Q extends Quantity<Q>> String text(Quantity<Q> quantity, UnitInterface<Q> unit) {
        BigDecimal value = new BigDecimal(quantity.as(unit).getInUnit()).round(THREE_DIGITS).stripTrailingZeros();
        return value.toPlainString() + " " + unit.getDisplayAbbreviation();
    }
}
