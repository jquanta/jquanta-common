package jquanta.common.charts;

import org.djunits.quantity.*;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.plot.XYPlot;
import org.jfree.data.xy.XYDataset;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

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
}
