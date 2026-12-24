package jquanta.common.charts;

import org.junit.jupiter.api.Test;

import java.util.function.DoubleSupplier;
import javax.swing.*;

import static org.junit.jupiter.api.Assertions.*;

public class SliderTest {

    @Test
    public void testStartsAtItsStartValue() {
        Slider slider = new Slider("Vaccinated", 0, 100, 60, "%");
        assertEquals(60, slider.value());
        DoubleSupplier supplier = slider;
        assertEquals(60, supplier.getAsDouble());
        assertEquals("Vaccinated: 60 %", slider.text());
        assertEquals("Slider Vaccinated from 0 to 100: 60 %", slider.toString());
    }

    @Test
    public void testMovingTheSliderChangesTheValue() {
        Slider slider = new Slider("Frequency", 100, 1000, 440, "Hz");
        int[] changes = new int[1];
        slider.whenChanged(() -> changes[0]++);
        JPanel control = slider.createControl();
        JSlider bar = (JSlider) control.getComponent(0);
        JLabel label = (JLabel) control.getComponent(1);
        assertEquals("Frequency: 440 Hz", label.getText());
        assertEquals(slider.step(440), bar.getValue());

        bar.setValue(Slider.STEPS);
        assertEquals(1000, slider.value(), 1e-9);
        assertEquals("Frequency: 1000 Hz", label.getText());
        bar.setValue(0);
        assertEquals(100, slider.value(), 1e-9);
        assertEquals(2, changes[0]);
    }

    @Test
    public void testStaysBetweenItsEnds() {
        Slider slider = new Slider("Chance", 0, 1, 0.5, "");
        slider.set(3);
        assertEquals(1, slider.value());
        slider.set(-3);
        assertEquals(0, slider.value());
        assertEquals("Chance: 0", slider.text(), "no unit, no space");
    }

    @Test
    public void testRefusesWrongRanges() {
        assertEquals("The slider a needs a left value that is less than the right value, not 5.0 and 1.0.",
                assertThrows(IllegalArgumentException.class, () -> new Slider("a", 5, 1, 2, "")).getMessage());
        assertEquals("The slider a goes from 0.0 to 1.0, so it can't start at 2.0.",
                assertThrows(IllegalArgumentException.class, () -> new Slider("a", 0, 1, 2, "")).getMessage());
        assertThrows(IllegalArgumentException.class, () -> new Slider("a", 0, Double.NaN, 0, ""));
        assertThrows(IllegalArgumentException.class, () -> new Slider("a", 0, 1, Double.NaN, ""));
    }

    @Test
    public void testNumbersHaveThreeDigitsThatMatter() {
        assertEquals("0", Slider.number(0));
        assertEquals("3.14", Slider.number(Math.PI));
        assertEquals("0.00123", Slider.number(0.0012345));
        assertEquals("-12.3", Slider.number(-12.34));
        assertEquals("1.23E-7", Slider.number(1.234e-7));
    }
}
