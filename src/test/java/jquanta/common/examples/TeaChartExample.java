package jquanta.common.examples;

import jquanta.common.charts.SimpleChart;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Temperature;

/**
 * A cup of tea of 90 °C cools down in a room of 20 °C. At 60 °C, you can drink it. After how many minutes is that? Zoom in
 * where the two lines cross, with the scroll wheel or by dragging a box around it, to read it more precisely. Run it to see
 * what SimpleChart and its zoom can do. The tea cools the way Newton found: the warmer it is, the faster it cools. How fast
 * it cools is an example.
 */
public class TeaChartExample {

    public static final double ROOM = 20;
    public static final double START = 90;
    public static final double DRINKABLE = 60;
    /** After so many minutes, the difference with the room is e times as small. */
    public static final double MINUTES = 20;

    public static void main(String[] args) {
        create().show();
    }

    /** The chart, before it is shown. The tests use it too. */
    public static SimpleChart create() {
        SimpleChart tea = new SimpleChart("When can I drink my tea?");
        tea.setXAxis("Time", Duration.Unit.min);
        tea.setYAxis("Temperature", Temperature.Unit.degC);
        for (int minute = 0; minute <= 90; minute++) {
            Duration time = new Duration(minute, Duration.Unit.min);
            double degrees = ROOM + (START - ROOM) * Math.exp(-minute / MINUTES);
            tea.addPoint("tea", time, new Temperature(degrees, Temperature.Unit.degC));
            tea.addPoint("drinkable", time, new Temperature(DRINKABLE, Temperature.Unit.degC));
        }
        return tea;
    }
}
