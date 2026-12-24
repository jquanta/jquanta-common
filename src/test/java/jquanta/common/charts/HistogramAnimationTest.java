package jquanta.common.charts;

import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class HistogramAnimationTest {

    @Test
    public void testValuesFallIntoTheirBars() {
        HistogramAnimation histogram = new HistogramAnimation("bars");
        histogram.setBins(0, 10, 5);
        for (double value : new double[] {0, 1.99, 2, 5, 9.99, 10, -0.1}) {
            histogram.add(value);
        }
        histogram.setValuesPerSecond(1000);
        HistogramAnimation.Model model = histogram.model();
        model.restart();
        model.advance(1);
        assertEquals(7, model.count);
        assertArrayEquals(new long[] {2, 1, 1, 0, 1}, model.bars, "a value on a border falls into the right bar");
        assertEquals(2, model.outside);
        assertEquals((0 + 1.99 + 2 + 5 + 9.99 + 10 - 0.1) / 7, model.mean(), 1e-12);
        assertEquals(0.007, model.end(), 1e-12);
    }

    @Test
    public void testWholeNumbersHaveABarEach() {
        HistogramAnimation histogram = new HistogramAnimation("dice");
        histogram.setWholeNumbers(2, 12);
        Random random = new Random(1);
        histogram.setExperiment(() -> 2 + random.nextInt(6) + random.nextInt(6));
        histogram.setMostValues(36_000);
        histogram.setValuesPerSecond(36_000);
        HistogramAnimation.Model model = histogram.model();
        model.restart();
        model.advance(0.5);
        assertEquals(18_000, model.count);
        model.advance(1);
        assertEquals(11, model.bars.length);
        assertEquals(36_000, model.count);
        assertEquals(0, model.outside);
        for (int sum = 2; sum <= 12; sum++) {
            double expected = (6 - Math.abs(sum - 7)) / 36.0;
            assertEquals(expected, model.bars[sum - 2] / 36_000.0, 0.01, "the sum " + sum);
        }
        assertEquals(7, model.mean(), 0.05);
        assertEquals(1, model.end(), 1e-12);
    }

    @Test
    public void testStartsSlowlyAndGoesFaster() {
        HistogramAnimation histogram = new HistogramAnimation("speed");
        assertEquals(0, histogram.valuesAfter(0));
        assertEquals(10, histogram.valuesAfter(1.5), "about 5 per second at the start");
        long before = histogram.valuesAfter(20);
        assertEquals(2000, histogram.valuesAfter(21) - before, 1, "at most 2000 per second");
        for (long count : new long[] {1, 10, 1000, 100_000}) {
            double seconds = histogram.secondsFor(count);
            assertEquals(count, histogram.valuesAfter(seconds), 1, "after " + seconds + " s");
        }
        histogram.setValuesPerSecond(50);
        assertEquals(100, histogram.valuesAfter(2));
        assertEquals(2, histogram.secondsFor(100), 1e-12);
    }

    @Test
    public void testChoosesTheBarsItself() {
        HistogramAnimation whole = new HistogramAnimation("whole");
        whole.add(3);
        whole.add(5);
        whole.add(5);
        HistogramAnimation.Model wholeModel = whole.model();
        wholeModel.restart();
        wholeModel.advance(100);
        assertArrayEquals(new long[] {1, 0, 2}, wholeModel.bars);

        HistogramAnimation broken = new HistogramAnimation("broken");
        broken.add(0.5);
        broken.add(2.5);
        HistogramAnimation.Model brokenModel = broken.model();
        brokenModel.restart();
        brokenModel.advance(100);
        assertEquals(20, brokenModel.bars.length);
        assertEquals(1, brokenModel.bars[0]);
        assertEquals(1, brokenModel.bars[19], "the highest value is in the last bar");
        assertEquals(0, brokenModel.outside);
    }

    @Test
    public void testASliderChangeStartsAgain() {
        HistogramAnimation histogram = new HistogramAnimation("coin");
        Slider chance = histogram.addSlider("Chance of heads", 0, 1, 0, "");
        histogram.setWholeNumbers(0, 1);
        histogram.setExperiment(() -> chance.value() >= 1 ? 1 : 0);
        histogram.setValuesPerSecond(100);
        HistogramAnimation.Model model = histogram.model();
        model.restart();
        model.advance(1);
        assertArrayEquals(new long[] {100, 0}, model.bars);
        chance.set(1);
        model.advance(1.5);
        assertArrayEquals(new long[] {0, 0}, model.bars, "it forgets the counts from before");
        model.advance(2);
        assertArrayEquals(new long[] {0, 50}, model.bars, "and starts again from the change");
    }

    @Test
    public void testDrawsTheBarsAndTheExpectedChances() {
        HistogramAnimation histogram = new HistogramAnimation("picture");
        histogram.setWholeNumbers(1, 2);
        histogram.setExpected(0.5, 0.5);
        histogram.setName("Coin");
        histogram.add(1);
        histogram.add(2);
        histogram.add(2);
        HistogramAnimation.Model model = histogram.model();
        model.restart();
        model.advance(100);
        BufferedImage picture = StageTest.picture(model, 900, 600);
        assertTrue(StageTest.contains(picture, SimpleChart.COLORS[0]), "the bars");
        assertTrue(StageTest.contains(picture, new Color(0x222222)), "the expected chances");

        histogram = new HistogramAnimation("counts");
        histogram.showCounts();
        histogram.add(1);
        HistogramAnimation.Model counts = histogram.model();
        counts.restart();
        counts.advance(100);
        assertTrue(StageTest.contains(StageTest.picture(counts, 900, 600), SimpleChart.COLORS[0]));
    }

    @Test
    public void testExplainsAWrongValue() {
        HistogramAnimation histogram = new HistogramAnimation("zero");
        histogram.setBins(0, 1, 2);
        histogram.setExperiment(() -> 1 / 0.0);
        HistogramAnimation.Model model = histogram.model();
        model.restart();
        assertEquals("The experiment gave Infinity as value number 1. Is there a division by 0 in your program?",
                assertThrows(IllegalArgumentException.class, () -> model.advance(5)).getMessage());
    }

    @Test
    public void testRefusesWrongInput() {
        HistogramAnimation histogram = new HistogramAnimation("");
        assertEquals("There is nothing to show yet. First add values or an experiment.",
                assertThrows(IllegalStateException.class, histogram::show).getMessage());
        histogram.setExperiment(() -> 1);
        assertEquals("The histogram can't know the values of an experiment before it starts. Choose the bars with "
                + "setBins or setWholeNumbers.", assertThrows(IllegalStateException.class, histogram::model).getMessage());
        histogram.setExpected(0.5, 0.5);
        assertEquals("The expected chances belong to bars. Choose them with setBins or setWholeNumbers.",
                assertThrows(IllegalStateException.class, histogram::model).getMessage());
        histogram.setWholeNumbers(1, 3);
        assertEquals("There are 3 bars, so give 3 expected chances, not 2.",
                assertThrows(IllegalStateException.class, histogram::model).getMessage());

        assertThrows(IllegalArgumentException.class, () -> histogram.setBins(1, 1, 3));
        assertThrows(IllegalArgumentException.class, () -> histogram.setBins(0, 1, 501));
        assertThrows(IllegalArgumentException.class, () -> histogram.setWholeNumbers(3, 1));
        assertThrows(IllegalArgumentException.class, () -> histogram.add(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> histogram.setMostValues(0));
        assertThrows(IllegalArgumentException.class, () -> histogram.setValuesPerSecond(0));
        assertThrows(IllegalArgumentException.class, () -> histogram.setExpected(1.5));
    }
}
