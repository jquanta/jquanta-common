package jquanta.common.charts;

import java.awt.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.DoubleSupplier;
import javax.swing.*;

/// A slider below an animation, so you can change a number while it plays. You get one from `addSlider` of an
/// animation:
///
/// ```
/// Slider vaccinated = grid.addSlider("Vaccinated", 0, 100, 60, "%");
/// grid.setRule((cells, row, column) -> ... vaccinated.value() ...);
/// ```
///
/// Your program reads [#value()] at the moment that it needs it, so a change works at once. A slider is also a
/// [DoubleSupplier], so you can give it to every method that asks for one, such as the chance of a reaction.
public final class Slider implements DoubleSupplier {

    /// A slider has this many small steps from the left to the right.
    static final int STEPS = 1000;

    private final String name;
    private final double from;
    private final double to;
    private final String unit;
    /// Changed on the Swing thread, and read by your program on any thread.
    private volatile double value;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    /// Makes a slider. Most of the time, `addSlider` of an animation does this for you.
    ///
    /// @param name  what it changes, such as "Vaccinated"
    /// @param from  the value at the left side
    /// @param to    the value at the right side
    /// @param start the value at the start
    /// @param unit  the unit after the value, such as "%" or "Hz", or an empty text
    /// @throws IllegalArgumentException if from is not less than to, or the start is not between them
    public Slider(String name, double from, double to, double start, String unit) {
        if (!Double.isFinite(from) || !Double.isFinite(to) || !(from < to)) {
            throw new IllegalArgumentException("The slider " + name + " needs a left value that is less than the right value, "
                    + "not " + from + " and " + to + ".");
        }
        if (!(start >= from && start <= to)) {
            throw new IllegalArgumentException("The slider " + name + " goes from " + from + " to " + to
                    + ", so it can't start at " + start + ".");
        }
        this.name = name;
        this.from = from;
        this.to = to;
        this.unit = unit == null ? "" : unit;
        this.value = start;
    }

    /// The number that the slider shows now.
    public double value() {
        return value;
    }

    @Override
    public double getAsDouble() {
        return value;
    }

    /// Makes the part of a window with this slider: its name, the slider itself, and the value. The animations do this
    /// themselves when they open their window. You only need it for a window of your own.
    public JPanel createControl() {
        JLabel label = new JLabel(text());
        label.setFont(label.getFont().deriveFont(Font.PLAIN, 14f));
        JSlider slider = new JSlider(0, STEPS, step(value));
        slider.setPreferredSize(new Dimension(220, slider.getPreferredSize().height));
        slider.setFocusable(false);
        slider.addChangeListener(change -> {
            set(from + (to - from) * slider.getValue() / STEPS);
            label.setText(text());
        });
        JPanel control = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
        control.add(slider);
        control.add(label);
        return control;
    }

    /// Moves the slider to this value, and tells everybody who listens. The window does this on the Swing thread.
    void set(double newValue) {
        value = Math.clamp(newValue, from, to);
        listeners.forEach(Runnable::run);
    }

    /// Something that has to happen after every change, such as drawing a map again. The animations and maps do this
    /// themselves. You only need it for a window of your own.
    public void whenChanged(Runnable listener) {
        listeners.add(listener);
    }

    /// The place of a value on the slider, from 0 to [#STEPS].
    int step(double someValue) {
        return (int) Math.round((someValue - from) / (to - from) * STEPS);
    }

    /// For example "Vaccinated: 60 %".
    String text() {
        return name + ": " + number(value) + (unit.isEmpty() ? "" : " " + unit);
    }

    /// A number with at most three digits that matter, such as 0.25, 440 or 6.67E-11.
    static String number(double number) {
        if (number == 0) {
            return "0";
        }
        BigDecimal rounded = new BigDecimal(number).round(new MathContext(3)).stripTrailingZeros();
        double size = Math.abs(number);
        return size >= 1e-3 && size < 1e6 ? rounded.toPlainString() : rounded.toString();
    }

    /// The name, the range and the value now.
    @Override
    public String toString() {
        return "Slider " + name + " from " + number(from) + " to " + number(to) + ": " + number(value) + " " + unit;
    }
}
