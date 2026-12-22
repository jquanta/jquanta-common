package jquanta.common.charts;

import org.djunits.quantity.*;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.xy.XYDataset;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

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

        ChartPanel inside = Assertions.assertInstanceOf(ChartPanel.class, chart.inside());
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

    /** The open chart changes on the Swing thread, about 30 times a second. This gives it all changes so far now. */
    private static void waitForTheOpenChart(SimpleChart chart) throws Exception {
        SwingUtilities.invokeAndWait(chart::updateTheOpenChart);
    }
}
