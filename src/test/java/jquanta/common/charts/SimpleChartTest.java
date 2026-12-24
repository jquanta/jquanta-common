package jquanta.common.charts;

import org.djunits.quantity.*;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.Range;
import org.jfree.data.xy.XYDataset;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

public class SimpleChartTest {

    private static final Duration ONE_SECOND = new Duration(1, Duration.Unit.s);

    @Test
    public void testPointsWithDifferentUnitsEndUpOnTheSameScale() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", ONE_SECOND, new Length(1, Length.Unit.km));
        chart.addPoint("a", new Duration(1, Duration.Unit.min), new Length(500, Length.Unit.m));
        chart.addPoint("b", ONE_SECOND, new Length(1, Length.Unit.m));

        XYDataset dataset = chart.createChart().getXYPlot().getDataset();
        Assertions.assertEquals(2, dataset.getSeriesCount());
        Assertions.assertEquals(1000, dataset.getYValue(0, 0), 0.001);
        Assertions.assertEquals(60, dataset.getXValue(0, 1), 0.001);
        Assertions.assertEquals(500, dataset.getYValue(0, 1), 0.001);
    }

    @Test
    public void testNumbersWithoutAUnit() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", Dimensionless.ONE, ONE_SECOND);

        Assertions.assertEquals(SimpleChart.LABEL_WITHOUT_UNIT, chart.createChart().getXYPlot().getDomainAxis().getLabel());
    }

    @Test
    public void testPlainNumbers() {
        SimpleChart chart = new SimpleChart("test");
        chart.setXAxis("People");
        chart.addPoint("a", 23, 50.7);

        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals(23, plot.getDataset().getXValue(0, 0), 0.001);
        Assertions.assertEquals(50.7, plot.getDataset().getYValue(0, 0), 0.001);
        Assertions.assertEquals("People", plot.getDomainAxis().getLabel());
        Assertions.assertThrows(IllegalArgumentException.class, () -> chart.addPoint("a", ONE_SECOND, ONE_SECOND));
    }

    @Test
    public void testStandardUnitHasItsOwnName() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", ONE_SECOND, new Force(1, Force.Unit.N));

        Assertions.assertEquals("Force (N)", chart.createChart().getXYPlot().getRangeAxis().getLabel());
    }

    @Test
    public void testChosenUnits() {
        SimpleChart chart = new SimpleChart("test");
        chart.setXAxis("Time", Duration.Unit.min);
        chart.addPoint("a", new Duration(90, Duration.Unit.s), new Speed(10, Speed.Unit.m_s));
        // It must not matter if you choose the unit before or after adding the points
        chart.setYAxis("How fast", Speed.Unit.km_h);

        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals(1.5, plot.getDataset().getXValue(0, 0), 0.001);
        Assertions.assertEquals(36, plot.getDataset().getYValue(0, 0), 0.001);
        Assertions.assertEquals("Time (min)", plot.getDomainAxis().getLabel());
        Assertions.assertEquals("How fast (km/h)", plot.getRangeAxis().getLabel());
    }

    @Test
    public void testChosenNameWithoutAUnit() {
        SimpleChart chart = new SimpleChart("test");
        chart.setXAxis("Ice cubes");
        chart.setYAxis("How far");
        chart.addPoint("a", Dimensionless.ONE, new Length(2, Length.Unit.km));

        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals("Ice cubes", plot.getDomainAxis().getLabel());
        Assertions.assertEquals("How far (m)", plot.getRangeAxis().getLabel());
        Assertions.assertEquals(2000, plot.getDataset().getYValue(0, 0), 0.001);
    }

    @Test
    public void testTemperatureDifferenceInDegreesCelsius() {
        SimpleChart chart = new SimpleChart("test");
        chart.setYAxis("Warmer", Temperature.Unit.degC);
        chart.addPoint("a", ONE_SECOND, new TemperatureDifference(25, Temperature.Unit.K));

        Assertions.assertEquals(25, chart.createChart().getXYPlot().getDataset().getYValue(0, 0), 0.001);
    }

    @Test
    public void testUnitMustFitTheQuantity() {
        SimpleChart before = new SimpleChart("test");
        before.setYAxis("Speed", Speed.Unit.km_h);
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> before.addPoint("a", ONE_SECOND, new Length(1, Length.Unit.m)));

        SimpleChart after = new SimpleChart("test");
        after.addPoint("a", ONE_SECOND, new Length(1, Length.Unit.m));
        Assertions.assertThrows(IllegalArgumentException.class, () -> after.setYAxis("Speed", Speed.Unit.km_h));
    }

    @Test
    public void testTheWindowShowsTheChart() {
        SimpleChart chart = new SimpleChart("Falling");
        chart.addPoint("ball", ONE_SECOND, new Length(5, Length.Unit.m));

        ChartPanel inside = chartIn(chart.inside());
        Assertions.assertEquals("Falling", inside.getChart().getTitle().getText());
        Assertions.assertEquals(1, inside.getChart().getXYPlot().getDataset().getItemCount(0));
    }

    @Test
    public void testAxisWithOnlyAName() {
        SimpleChart chart = new SimpleChart("test");
        chart.setXAxis("Time");
        chart.setYAxis("Height");

        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals("Time", plot.getDomainAxis().getLabel());
        Assertions.assertEquals("Height", plot.getRangeAxis().getLabel());
    }

    @Test
    public void testCannotMixQuantitiesOnOneAxis() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", ONE_SECOND, new Length(1, Length.Unit.m));

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> chart.addPoint("a", ONE_SECOND, new Speed(1, Speed.Unit.m_s)));
    }

    @Test
    public void testPointsAddedLaterAppearInTheShownChart() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", ONE_SECOND, new Length(1, Length.Unit.m));
        XYPlot plot = chart.createChart().getXYPlot();

        chart.addPoint("a", new Duration(2, Duration.Unit.s), new Length(2, Length.Unit.m));
        chart.addPoint("b", ONE_SECOND, new Length(5, Length.Unit.m));
        waitForTheOpenChart(chart);

        XYDataset dataset = plot.getDataset();
        Assertions.assertEquals(2, dataset.getSeriesCount());
        Assertions.assertEquals(2, dataset.getItemCount(0));
        Assertions.assertEquals(2, dataset.getYValue(0, 1), 0.001);
        Assertions.assertEquals(5, dataset.getYValue(1, 0), 0.001);
        // a line with one point is a dot; when it gets a second point, it is a line
        Assertions.assertFalse(((XYLineAndShapeRenderer) plot.getRenderer()).getItemShapeVisible(0, 0));
        Assertions.assertTrue(((XYLineAndShapeRenderer) plot.getRenderer()).getItemShapeVisible(1, 0));
    }

    @Test
    public void testANewUnitRedrawsTheShownChart() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", new Duration(90, Duration.Unit.s), new Length(1, Length.Unit.km));
        XYPlot plot = chart.createChart().getXYPlot();

        chart.setXAxis("Time", Duration.Unit.min);
        chart.addPoint("a", new Duration(3, Duration.Unit.min), new Length(2, Length.Unit.km));
        waitForTheOpenChart(chart);

        Assertions.assertEquals("Time (min)", plot.getDomainAxis().getLabel());
        Assertions.assertEquals(1.5, plot.getDataset().getXValue(0, 0), 0.001);
        Assertions.assertEquals(3, plot.getDataset().getXValue(0, 1), 0.001);
    }

    @Test
    public void testNoUpdateBeforeTheChartIsMade() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", new Duration(90, Duration.Unit.s), new Length(1, Length.Unit.km));
        chart.setXAxis("Time", Duration.Unit.min);
        chart.updateTheOpenChart();

        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals("Time (min)", plot.getDomainAxis().getLabel());
        Assertions.assertEquals(1, plot.getDataset().getItemCount(0));
        Assertions.assertEquals(1.5, plot.getDataset().getXValue(0, 0), 0.001);
    }

    @Test
    public void testManyThreadsCanAddPoints() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        XYPlot plot = chart.createChart().getXYPlot();

        Thread[] threads = new Thread[4];
        for (int t = 0; t < threads.length; t++) {
            String name = "line " + t;
            threads[t] = Thread.ofVirtual().start(() -> {
                for (int i = 0; i < 1000; i++) {
                    chart.addPoint(name, i, i);
                }
            });
        }
        for (Thread thread : threads) {
            thread.join();
        }
        waitForTheOpenChart(chart);

        Assertions.assertEquals(4, plot.getDataset().getSeriesCount());
        for (int t = 0; t < threads.length; t++) {
            Assertions.assertEquals(1000, plot.getDataset().getItemCount(t));
        }
    }

    @Test
    public void testManyPointsGoToTheOpenChartTogether() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", 0, 0);
        XYPlot plot = chart.createChart().getXYPlot();
        int[] redraws = {0};
        plot.getDataset().addChangeListener(change -> redraws[0]++);

        for (int i = 1; i <= 100_000; i++) {
            chart.addPoint("a", i, Math.sin(i));
        }
        waitForTheOpenChart(chart);

        Assertions.assertEquals(100_001, plot.getDataset().getItemCount(0));
        Assertions.assertEquals(Math.sin(100_000), plot.getDataset().getYValue(0, 100_000), 1e-9);
        Assertions.assertTrue(redraws[0] < 100, "not once for every point, but " + redraws[0] + " times");
    }

    @Test
    public void testTheTimerBringsThePointsByItself() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        XYPlot plot = chart.createChart().getXYPlot();
        chart.addPoint("a", 1, 1);

        long start = System.nanoTime();
        while (plot.getDataset().getSeriesCount() == 0 && System.nanoTime() - start < 5_000_000_000L) {
            Thread.sleep(SimpleChart.MILLISECONDS_BETWEEN_UPDATES);
        }
        // Read it on the Swing thread, where the chart is changed
        int[] points = {0};
        SwingUtilities.invokeAndWait(() -> points[0] = plot.getDataset().getItemCount(0));
        Assertions.assertEquals(1, points[0]);
    }

    @Test
    public void testANewUnitWhilePointsAreWaiting() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        XYPlot plot = chart.createChart().getXYPlot();
        chart.addPoint("a", new Duration(60, Duration.Unit.s), new Length(1, Length.Unit.km));
        chart.setXAxis("Time", Duration.Unit.min);
        chart.addPoint("a", new Duration(120, Duration.Unit.s), new Length(2, Length.Unit.km));
        waitForTheOpenChart(chart);

        Assertions.assertEquals(2, plot.getDataset().getItemCount(0), "each point once");
        Assertions.assertEquals(1, plot.getDataset().getXValue(0, 0), 0.001);
        Assertions.assertEquals(2, plot.getDataset().getXValue(0, 1), 0.001);
    }

    @Test
    public void testTheFirstPointGivesTheAxesTheirLabels() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        chart.setYAxis("Height", Length.Unit.km);
        XYPlot plot = chart.createChart().getXYPlot();
        chart.addPoint("a", ONE_SECOND, new Length(1, Length.Unit.km));
        waitForTheOpenChart(chart);

        Assertions.assertEquals("Duration (s)", plot.getDomainAxis().getLabel());
        Assertions.assertEquals("Height (km)", plot.getRangeAxis().getLabel());
        Assertions.assertEquals(1, plot.getDataset().getItemCount(0), "the point once");
    }

    @Test
    public void testTheLinesGetTheirStyleOnlyWhenItChanges() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", 0, 0);
        chart.addPoint("a", 1, 1);
        XYPlot plot = chart.createChart().getXYPlot();
        int[] restyles = {0};
        plot.getRenderer().addChangeListener(change -> restyles[0]++);

        for (int i = 2; i < 12; i++) {
            chart.addPoint("a", i, i);
            waitForTheOpenChart(chart);
        }
        Assertions.assertEquals(0, restyles[0], "line a already has its style");

        chart.addPoint("b", 0, 5);
        waitForTheOpenChart(chart);
        chart.addPoint("b", 1, 6);
        waitForTheOpenChart(chart);
        XYLineAndShapeRenderer renderer = (XYLineAndShapeRenderer) plot.getRenderer();
        Assertions.assertEquals(SimpleChart.COLORS[1], renderer.getSeriesPaint(1));
        Assertions.assertFalse(renderer.getItemShapeVisible(1, 0), "two points make a line, not dots");
        Assertions.assertEquals(2, restyles[0], "once as a dot, once as a line");
    }

    @Test
    public void testInfinityIsRefused() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", 0, 1);
        IllegalArgumentException refused =
                Assertions.assertThrows(IllegalArgumentException.class, () -> chart.addPoint("a", 1, 1.0 / 0));
        Assertions.assertTrue(refused.getMessage().contains("division by 0"), refused.getMessage());
        Assertions.assertThrows(IllegalArgumentException.class, () -> chart.addPoint("a", Double.NaN, 1));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> chart.addPoint("a", ONE_SECOND, new Temperature(Double.POSITIVE_INFINITY, Temperature.Unit.K)));

        // The chart still works: it never got the wrong points
        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals(1, plot.getDataset().getItemCount(0));
    }

    @Test
    public void testTwoWindowsBothStayLive() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", 0, 1);
        XYPlot first = chart.createChart().getXYPlot();
        chart.addPoint("a", 1, 2);
        XYPlot second = chart.createChart().getXYPlot();
        chart.addPoint("a", 2, 3);
        waitForTheOpenChart(chart);

        Assertions.assertEquals(3, first.getDataset().getItemCount(0));
        Assertions.assertEquals(3, second.getDataset().getItemCount(0));

        chart.setXAxis("Count");
        chart.addPoint("a", 3, 4);
        waitForTheOpenChart(chart);
        for (XYPlot plot : new XYPlot[] {first, second}) {
            Assertions.assertEquals(4, plot.getDataset().getItemCount(0));
            Assertions.assertEquals("Count", plot.getDomainAxis().getLabel());
        }
    }

    @Test
    public void testAClosedWindowGetsNoNewPoints() throws Exception {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", 0, 1);
        ChartPanel closed = chartIn(chart.inside());
        ChartPanel open = chartIn(chart.inside());
        closed.removeNotify();
        chart.addPoint("a", 1, 2);
        waitForTheOpenChart(chart);

        Assertions.assertEquals(1, closed.getChart().getXYPlot().getDataset().getItemCount(0));
        Assertions.assertEquals(2, open.getChart().getXYPlot().getDataset().getItemCount(0));
    }

    @Test
    public void testATemperatureWithItsOwnUnitAndZero() {
        // 20 K above 0 °C is 293.15 K, and 20 °C above 0 K is -253.15 °C
        SimpleChart kelvin = new SimpleChart("test");
        kelvin.addPoint("a", Duration.ZERO,
                new Temperature(new TemperatureDifference(20, Temperature.Unit.K), Temperature.Reference.CELSIUS));
        XYPlot plot = kelvin.createChart().getXYPlot();
        Assertions.assertEquals("Temperature (K)", plot.getRangeAxis().getLabel());
        Assertions.assertEquals(293.15, plot.getDataset().getYValue(0, 0), 0.001);

        SimpleChart celsius = new SimpleChart("test");
        celsius.addPoint("a", Duration.ZERO,
                new Temperature(new TemperatureDifference(20, Temperature.Unit.degC), Temperature.Reference.KELVIN));
        plot = celsius.createChart().getXYPlot();
        Assertions.assertEquals("Temperature (°C)", plot.getRangeAxis().getLabel());
        Assertions.assertEquals(-253.15, plot.getDataset().getYValue(0, 0), 0.001);
    }

    @Test
    public void testTemperatures() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("tea", Duration.ZERO, new Temperature(80, Temperature.Unit.degC));
        // The same scale, also in kelvin: 300 K is 26.85 °C
        chart.addPoint("tea", new Duration(1, Duration.Unit.h), new Temperature(300, Temperature.Unit.K));

        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals("Temperature (°C)", plot.getRangeAxis().getLabel());
        Assertions.assertEquals(80, plot.getDataset().getYValue(0, 0), 0.001);
        Assertions.assertEquals(26.85, plot.getDataset().getYValue(0, 1), 0.001);
    }

    @Test
    public void testTheUnitOfATemperatureChoosesItsZero() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("tea", Duration.ZERO, new Temperature(20, Temperature.Unit.degC));
        chart.setYAxis("Tea", Temperature.Unit.K);
        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals("Tea (K)", plot.getRangeAxis().getLabel());
        Assertions.assertEquals(293.15, plot.getDataset().getYValue(0, 0), 0.001);

        chart.setYAxis("Tea", Temperature.Unit.degF);
        Assertions.assertEquals(68, chart.createChart().getXYPlot().getDataset().getYValue(0, 0), 0.001);
        chart.setYAxis("Tea");
        Assertions.assertEquals(20, chart.createChart().getXYPlot().getDataset().getYValue(0, 0), 0.001);
    }

    @Test
    public void testTimeOnTheClock() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", new Time(new Duration(90, Duration.Unit.s), Time.Reference.UNIX), new Length(1, Length.Unit.m));
        chart.setXAxis("Time", Duration.Unit.min);
        chart.addPoint("a", new Time(new Duration(3, Duration.Unit.min), Time.Reference.UNIX), new Length(2, Length.Unit.m));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> chart.addPoint("a", ONE_SECOND, new Length(1, Length.Unit.m)));

        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals("Time (min)", plot.getDomainAxis().getLabel());
        Assertions.assertEquals(1.5, plot.getDataset().getXValue(0, 0), 0.001);
        Assertions.assertEquals(3, plot.getDataset().getXValue(0, 1), 0.001);
    }

    @Test
    public void testATemperatureOnTheClock() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("tea", new Time(new Duration(60, Duration.Unit.s), Time.Reference.UNIX),
                new Temperature(80, Temperature.Unit.degC));
        chart.setXAxis("Time", Duration.Unit.min);

        XYPlot plot = chart.createChart().getXYPlot();
        Assertions.assertEquals("Time (min)", plot.getDomainAxis().getLabel());
        Assertions.assertEquals("Temperature (°C)", plot.getRangeAxis().getLabel());
        Assertions.assertEquals(1, plot.getDataset().getXValue(0, 0), 0.001);
        Assertions.assertEquals(80, plot.getDataset().getYValue(0, 0), 0.001);
    }

    @Test
    public void testTemperaturesFromAFixedPointAndDifferencesDontMix() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("tea", ONE_SECOND, new Temperature(20, Temperature.Unit.degC));
        IllegalArgumentException mixed = Assertions.assertThrows(IllegalArgumentException.class,
                () -> chart.addPoint("tea", ONE_SECOND, new TemperatureDifference(5, Temperature.Unit.K)));
        Assertions.assertEquals("The y-axis of this chart shows Temperature (°C), so you cannot add TemperatureDifference (K) to it.",
                mixed.getMessage());
        Assertions.assertThrows(IllegalArgumentException.class, () -> chart.setYAxis("Tea", Length.Unit.m));
    }

    @Test
    public void testTwoClocksThatDontFit() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", new Time(Duration.ZERO, Time.Reference.UNIX), Dimensionless.ONE);
        IllegalArgumentException other = Assertions.assertThrows(IllegalArgumentException.class,
                () -> chart.addPoint("a", new Time(Duration.ZERO, Time.Reference.GPS), Dimensionless.ONE));
        Assertions.assertEquals("The x-axis of this chart counts from UNIX, but 0 s counts from GPS, and one can't be turned "
                + "into the other. Use Time.Reference.UNIX for all points.", other.getMessage());
    }

    @Test
    public void testNoZoomIfYouTurnItOff() {
        SimpleChart chart = new SimpleChart("test");
        chart.addPoint("a", 0, 1);
        chart.noZoom();
        ChartPanel inside = Assertions.assertInstanceOf(ChartPanel.class, chart.inside());

        Assertions.assertFalse(inside.isDomainZoomable());
        Assertions.assertFalse(inside.isRangeZoomable());
        Assertions.assertFalse(inside.isMouseWheelEnabled());
        Assertions.assertFalse(inside.getChart().getXYPlot().isDomainPannable());
    }

    @Test
    public void testZoomAndMove() {
        SimpleChart chart = new SimpleChart("test");
        for (int x = 0; x <= 100; x++) {
            chart.addPoint("a", x, x * x);
        }
        JPanel inside = Assertions.assertInstanceOf(JPanel.class, chart.inside());
        ChartPanel panel = Assertions.assertInstanceOf(ChartPanel.class, inside.getComponent(0));
        JPanel buttons = (JPanel) inside.getComponent(1);
        XYPlot plot = panel.getChart().getXYPlot();

        Assertions.assertTrue(panel.isDomainZoomable());
        Assertions.assertTrue(panel.isRangeZoomable());
        Assertions.assertTrue(panel.isMouseWheelEnabled());
        Assertions.assertTrue(plot.isDomainPannable());
        Assertions.assertTrue(plot.isRangePannable());
        Assertions.assertEquals(List.of("+", "\u2212", "Reset"),
                Arrays.stream(buttons.getComponents()).map(button -> ((JButton) button).getText()).toList());

        // JFreeChart only knows where the data is after it drew the chart
        SimpleAnimationTest.painted(panel, 800, 600);
        Range whole = plot.getDomainAxis().getRange();
        ((JButton) buttons.getComponent(0)).doClick(0);
        Range zoomed = plot.getDomainAxis().getRange();
        Assertions.assertEquals(whole.getLength() / PanZoom.ZOOM_PER_KEY, zoomed.getLength(), 1e-6 * whole.getLength());
        Assertions.assertTrue(plot.getRangeAxis().getRange().getLength() < 100 * 100, "also the y-axis");

        PanZoomTest.press(panel, KeyStroke.getKeyStroke("LEFT"));
        Assertions.assertTrue(plot.getDomainAxis().getLowerBound() < zoomed.getLowerBound(), "the left arrow looks to the left");
        Assertions.assertEquals(zoomed.getLength(), plot.getDomainAxis().getRange().getLength(), 1e-6 * whole.getLength());

        ((JButton) buttons.getComponent(2)).doClick(0);
        Assertions.assertEquals(whole, plot.getDomainAxis().getRange(), "Reset shows the whole chart again");

        // What is under the point stays there, such as where a line crosses a limit
        Rectangle2D area = panel.getScreenDataArea();
        double x = plot.getDomainAxis().valueToJava2D(25, area, plot.getDomainAxisEdge());
        double y = plot.getRangeAxis().valueToJava2D(2000, area, plot.getRangeAxisEdge());
        SimpleChart.zoomTarget(panel).zoom(PanZoom.ZOOM_PER_KEY, new Point2D.Double(x, y));
        Assertions.assertTrue(plot.getDomainAxis().getRange().getLength() < whole.getLength());
        Assertions.assertEquals(25, plot.getDomainAxis().java2DToValue(x, area, plot.getDomainAxisEdge()),
                onePixel(whole, area.getWidth()));
        Assertions.assertEquals(2000, plot.getRangeAxis().java2DToValue(y, area, plot.getRangeAxisEdge()),
                onePixel(plot.getRangeAxis().getRange(), area.getHeight()), "JFreeChart rounds to a whole pixel");
    }

    /// The chart in the window, above the buttons for zooming.
    private static ChartPanel chartIn(JComponent inside) {
        return Assertions.assertInstanceOf(ChartPanel.class, inside.getComponent(0));
    }

    private static double onePixel(Range range, double pixels) {
        return range.getLength() / pixels;
    }

    /** The open chart changes on the Swing thread, about 30 times a second. This gives it all changes so far now. */
    private static void waitForTheOpenChart(SimpleChart chart) throws Exception {
        SwingUtilities.invokeAndWait(chart::updateTheOpenChart);
    }
}
