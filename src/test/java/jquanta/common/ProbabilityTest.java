package jquanta.common;

import org.junit.jupiter.api.Test;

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
    }

    @Test
    public void testText() {
        // A percentage with one decimal: 33.3%, or 33,3% in a language that writes a comma
        String text = Probability.of(1, 3).toString();
        assertTrue(text.matches("33.3%"), text);
    }
}
