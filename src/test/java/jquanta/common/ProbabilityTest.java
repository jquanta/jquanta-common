package jquanta.common;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

public class ProbabilityTest {

    private static final Probability SIX = Probability.of(1, 6);

    @Test
    public void testImpossibleProbabilitiesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Probability(1.2));
        assertThrows(IllegalArgumentException.class, () -> new Probability(-0.1));
        assertThrows(IllegalArgumentException.class, () -> Probability.of(0, 0));
        assertThrows(IllegalArgumentException.class, () -> Probability.of(9, 6));
        assertThrows(IllegalArgumentException.class, () -> SIX.atLeastOnce(-1));
        assertThrows(IllegalArgumentException.class, () -> new Probability(Double.NaN));
    }

    @Test
    public void testImpossibleGamesAreRefused() {
        // -3 wins in -10 games would be 30%, but it doesn't mean anything
        IllegalArgumentException negative = assertThrows(IllegalArgumentException.class, () -> Probability.of(-3, -10));
        assertEquals("You can't win -3 times in -10 games", negative.getMessage());
        assertThrows(IllegalArgumentException.class, () -> Probability.of(0, -5));
        assertThrows(IllegalArgumentException.class, () -> Probability.of(-1, 5));
        IllegalArgumentException none = assertThrows(IllegalArgumentException.class, () -> Probability.of(0, 0));
        assertEquals("You can't win 0 times in 0 games", none.getMessage());
    }

    @Test
    public void testMinusZeroIsZero() {
        assertEquals(new Probability(0), new Probability(-0.0));
        assertEquals(Probability.of(0, 5), new Probability(0).and(new Probability(0)));
    }

    @Test
    public void testNot() {
        assertEquals(5.0 / 6, SIX.not().value(), 1e-12);
        assertEquals(new Probability(0), new Probability(1).not());
    }

    @Test
    public void testAnd() {
        assertEquals(1.0 / 36, SIX.and(SIX).value(), 1e-12);
        // Two aces from a deck of cards: the first ace is gone when you take the second card
        assertEquals(1.0 / 221, Probability.of(4, 52).and(Probability.of(3, 51)).value(), 1e-12);
    }

    @Test
    public void testAtLeastOnce() {
        // The answer to a famous question of the Chevalier de Méré: a six in 4 throws
        assertEquals(1 - 625.0 / 1296, SIX.atLeastOnce(4).value(), 1e-12);
        assertEquals(new Probability(0), SIX.atLeastOnce(0));
        assertEquals(new Probability(1), new Probability(1).atLeastOnce(3));
        assertEquals(new Probability(0), new Probability(1).atLeastOnce(0));
        assertEquals(new Probability(0), new Probability(0).atLeastOnce(10));
    }

    @Test
    public void testAtLeastOnceStaysPreciseForTinyChances() {
        // 1 - (1 - p)ⁿ would give 0 here, or a number with only a few right digits
        assertEquals(3e-18, new Probability(1e-18).atLeastOnce(3).value(), 1e-30);
        // Almost 1 in a million, but a little less, because two tries can both win
        assertEquals(9.999995000006667e-7, new Probability(1e-12).atLeastOnce(1_000_000).value(), 1e-20);
    }

    @Test
    public void testText() {
        // A percentage with one decimal, always with a dot
        assertEquals("33.3%", Probability.of(1, 3).toString());
        assertEquals("0.0%", new Probability(0).toString());
        assertEquals("100.0%", new Probability(1).toString());
        assertEquals("0.1%", new Probability(0.0005).toString());
        assertEquals("99.9%", new Probability(0.9994).toString());
    }

    @Test
    public void testTextOfAlmostImpossibleAndAlmostCertain() {
        // Not 0.0% and 100.0%: those would say that it never happens, or always
        assertEquals("< 0.1%", new Probability(0.0001).toString());
        assertEquals("< 0.1%", new Probability(Double.MIN_VALUE).toString());
        assertEquals("> 99.9%", new Probability(0.9996).toString());
        assertEquals("> 99.9%", new Probability(Math.nextDown(1.0)).toString());
    }

    @Test
    public void testTextIsTheSameInEveryLanguage() {
        // Dutch and German write 33,3 with a comma, but the text of a probability must not depend on the computer
        Locale before = Locale.getDefault();
        try {
            for (Locale language : List.of(Locale.GERMANY, Locale.of("nl", "NL"), Locale.FRANCE, Locale.US)) {
                Locale.setDefault(language);
                assertEquals("33.3%", Probability.of(1, 3).toString(), language.toString());
            }
        } finally {
            Locale.setDefault(before);
        }
    }
}
