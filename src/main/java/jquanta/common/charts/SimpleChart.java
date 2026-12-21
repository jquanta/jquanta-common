package jquanta.common.charts;

import org.djunits.quantity.Dimensionless;
import org.djunits.quantity.def.Quantity;
import org.djunits.unit.UnitInterface;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import javax.swing.*;

/**
 * Draws a chart in three steps: create it, add points, show it. You don't need to know how it works to use it.
 *
 * <pre>
 * SimpleChart chart = new SimpleChart("My chart");
 * chart.addPoint("Name of the line", time, distance);
 * chart.show();
 * </pre>
 *
 * Points with the same name are connected to a line. A name with only one point is drawn as a dot.
 *
 * The real drawing is done by JFreeChart, see https://www.jfree.org/jfreechart/.
 */
public class SimpleChart {

    static final Color[] COLORS = {
            new Color(0xC8452F), new Color(0x1F5FA8), new Color(0x2F8F4E), new Color(0x8E44AD), new Color(0xD98200), Color.DARK_GRAY
    };
    static final String LABEL_WITHOUT_UNIT = "Number";

    private static final Shape DOT = new Ellipse2D.Double(-6, -6, 12, 12);

    private final String title;
    private final XYSeriesCollection lines = new XYSeriesCollection();
    private final Axis xAxis = new Axis("x");
    private final Axis yAxis = new Axis("y");

    public SimpleChart(String title) {
        this.title = title;
    }

    /**
     * Adds a point to the line with this name. The first time you use a name, a new line is created.
     */
    public void addPoint(String lineName, Quantity<?> x, Quantity<?> y) {
        xAxis.check(x);
        yAxis.check(y);
        if (xAxis.first == null) {
            xAxis.first = x;
            yAxis.first = y;
        }

        if (lines.getSeriesIndex(lineName) < 0) {
            // false: keep the points in the order in which they are added
            lines.addSeries(new XYSeries(lineName, false));
        }
        lines.getSeries(lineName).add(x.si, y.si);
    }

    /**
     * Adds a point with two plain numbers, so without a unit, to the line with this name.
     */
    public void addPoint(String lineName, double x, double y) {
        addPoint(lineName, Dimensionless.ofSi(x), Dimensionless.ofSi(y));
    }

    /**
     * Chooses the name and the unit of the horizontal axis, for example "Time" and Duration.Unit.min. You don't have to: without
     * this, the chart uses the standard (SI) unit.
     */
    public void setXAxis(String name, UnitInterface<?> unit) {
        xAxis.set(name, unit);
    }

    /**
     * Chooses only the name of the horizontal axis. This is also what you need for plain numbers, such as "Ice cubes".
     */
    public void setXAxis(String name) {
        xAxis.set(name, null);
    }

    /**
     * Chooses the name and the unit of the vertical axis, for example "Speed" and Speed.Unit.km_h.
     */
    public void setYAxis(String name, UnitInterface<?> unit) {
        yAxis.set(name, unit);
    }

    /**
     * Chooses only the name of the vertical axis.
     */
    public void setYAxis(String name) {
        yAxis.set(name, null);
    }

    /**
     * Opens a window with the chart. The program stops when you close the window.
     */
    public void show() {
        SwingUtilities.invokeLater(() -> {
            JFrame window = new JFrame(title);
            window.add(new ChartPanel(createChart()));
            window.setSize(1024, 768);
            window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            window.setLocationRelativeTo(null);
            window.setVisible(true);
        });
    }

    JFreeChart createChart() {
        JFreeChart chart = ChartFactory.createXYLineChart(title, xAxis.label(), yAxis.label(), inChosenUnits());
        XYLineAndShapeRenderer renderer = new XYLineAndShapeRenderer(true, false);

        for (int i = 0; i < lines.getSeriesCount(); i++) {
            renderer.setSeriesPaint(i, COLORS[i % COLORS.length]);
            renderer.setSeriesStroke(i, new BasicStroke(3));
            renderer.setSeriesShape(i, DOT);
            renderer.setSeriesShapesVisible(i, lines.getItemCount(i) == 1);
        }

        chart.getXYPlot().setRenderer(renderer);
        chart.getXYPlot().setBackgroundPaint(Color.WHITE);
        chart.getXYPlot().setDomainGridlinePaint(Color.LIGHT_GRAY);
        chart.getXYPlot().setRangeGridlinePaint(Color.LIGHT_GRAY);
        return chart;
    }

    /** The points are kept in standard units. Here they are converted to the units of the axes. */
    private XYSeriesCollection inChosenUnits() {
        XYSeriesCollection converted = new XYSeriesCollection();
        for (int i = 0; i < lines.getSeriesCount(); i++) {
            XYSeries line = new XYSeries(lines.getSeriesKey(i), false);
            for (int j = 0; j < lines.getItemCount(i); j++) {
                line.add(xAxis.value(lines.getXValue(i, j)), yAxis.value(lines.getYValue(i, j)));
            }
            converted.addSeries(line);
        }
        return converted;
    }

    /** One of the two axes: what it shows, and in which unit. */
    private static class Axis {

        private final String letter;
        private Quantity<?> first;
        private String name;
        private UnitInterface<?> unit;

        Axis(String letter) {
            this.letter = letter;
        }

        void set(String name, UnitInterface<?> unit) {
            checkUnit(first, unit);
            this.name = name;
            this.unit = unit;
        }

        void check(Quantity<?> quantity) {
            if (first != null && !describe(first).equals(describe(quantity))) {
                throw new IllegalArgumentException("The " + letter + "-axis of this chart shows " + describe(first)
                        + ", so you cannot add " + describe(quantity) + " to it.");
            }
            checkUnit(quantity, unit);
        }

        private void checkUnit(Quantity<?> quantity, UnitInterface<?> unit) {
            if (quantity != null && unit != null && !quantity.siUnit().equals(unit.siUnit())) {
                throw new IllegalArgumentException("The " + letter + "-axis of this chart shows " + describe(quantity)
                        + ", so its unit cannot be " + unit.getDisplayAbbreviation() + ".");
            }
        }

        /** The value in the unit of this axis. */
        double value(double si) {
            return unit == null ? si : unit.fromBaseValue(si);
        }

        /** For example "Length (m)", or the name and the unit that you chose. */
        String label() {
            if (first == null) {
                return name;
            }
            if (name == null) {
                return describe(first);
            }
            if (first instanceof Dimensionless) {
                return name;
            }
            return name + " (" + (unit == null ? standardUnit(first) : unit.getDisplayAbbreviation()) + ")";
        }

        private static String describe(Quantity<?> quantity) {
            if (quantity instanceof Dimensionless) {
                return LABEL_WITHOUT_UNIT;
            }
            return quantity.getClass().getSimpleName() + " (" + standardUnit(quantity) + ")";
        }

        private static String standardUnit(Quantity<?> quantity) {
            return quantity.getDisplayUnit().getBaseUnit().getDisplayAbbreviation();
        }
    }
}
