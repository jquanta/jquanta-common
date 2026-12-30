package jquanta.common.examples;

import jquanta.common.charts.GridAnimation;
import jquanta.common.charts.Slider;
import org.djunits.quantity.Duration;

import java.awt.Color;

/**
 * Measles in a town: every cell is a person, and an ill person can infect the 8 people around them. Move the sliders, and
 * press Again. Run it to see what GridAnimation can do. The numbers are examples, not real measurements.
 */
public class GridExample {

    private static final int HEALTHY = 0;
    private static final int ILL = 1;
    private static final int BETTER = 2;
    private static final int VACCINATED = 3;

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static GridAnimation create() {
        GridAnimation town = new GridAnimation("Measles in a town", 120, 160);
        Slider vaccinated = town.addSlider("Vaccinated", 0, 100, 30, "%");
        Slider infect = town.addSlider("Chance to infect", 0, 100, 30, "% a day");

        // At the start: some people are vaccinated, and one person in the middle is ill
        town.setStart((cells, row, column) -> {
            if (row == cells.rows() / 2 && column == cells.columns() / 2) {
                return ILL;
            }
            return cells.random() * 100 < vaccinated.value() ? VACCINATED : HEALTHY;
        });
        // Every day: a healthy person can get ill from each ill neighbor, and an ill person is ill for 8 days on average
        town.setRule((cells, row, column) -> {
            double now = cells.get(row, column);
            if (now == HEALTHY) {
                int ill = cells.countNeighbors(row, column, ILL);
                double safe = Math.pow(1 - infect.value() / 100, ill);
                return cells.random() < safe ? HEALTHY : ILL;
            }
            if (now == ILL) {
                return cells.random() < 1.0 / 8 ? BETTER : ILL;
            }
            return now;
        });
        town.setColor(HEALTHY, new Color(0xDDE6EE), "Healthy");
        town.setColor(ILL, new Color(0xD62728), "Ill");
        town.setColor(BETTER, new Color(0x7F7F7F), "Better again");
        town.setColor(VACCINATED, new Color(0x2CA02C), "Vaccinated");
        town.setTimePerStep(new Duration(1, Duration.Unit.day));
        town.setStepsPerSecond(8);
        return town;
    }
}
