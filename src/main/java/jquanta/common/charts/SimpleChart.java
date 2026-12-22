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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.*;

/// Draws a chart in three steps: create it, add points, show it. You don't need to know how it works to use it.
///
/// ```
/// SimpleChart chart = new SimpleChart("My chart");
/// chart.addPoint("Name of the line", time, distance);
/// chart.show();
/// ```
///
/// Points with the same name are connected to a line. A name with only one point is drawn as a dot.
///
/// The chart is live: points that you add after [#show()] appear in the open window. So you can watch a line grow while
/// your program computes it, in an exercise or in a simulation. The window gets the new points about 30 times a second,
/// all at once, so even many points stay fast. You may add points from any thread; the window is always changed on the
/// Swing thread.
///
/// The real drawing is done by JFreeChart, see https://www.jfree.org/jfreechart/.
public class SimpleChart {

    static final Color[] COLORS = {
            new Color(0xC8452F), new Color(0x1F5FA8), new Color(0x2F8F4E), new Color(0x8E44AD), new Color(0xD98200), Color.DARK_GRAY
    };
    static final String LABEL_WITHOUT_UNIT = "Number";

    /// How long new points wait before they go to the open chart together, so it isn't redrawn for every point.
    static final int MILLISECONDS_BETWEEN_UPDATES = 30;

    private static final Shape DOT = new Ellipse2D.Double(-6, -6, 12, 12);

    private final String title;
    private final XYSeriesCollection lines = new XYSeriesCollection();
    private final Axis xAxis = new Axis("x");
    private final Axis yAxis = new Axis("y");

    /// The chart in the window, after [#show()] or [#createChart()]. Change it only on the Swing thread.
    private Live live;

    /// Points for the open chart that it doesn't have yet, in the units of the axes.
    private final List<NewPoint> waiting = new ArrayList<>();

    /// If the open chart needs all its points again, after a new axis name or unit.
    private boolean newAxes;

    private final Timer update = new Timer(MILLISECONDS_BETWEEN_UPDATES, tick -> updateTheOpenChart());

    /// A new, empty chart. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window and of the chart
    public SimpleChart(String title) {
        this.title = title;
        update.setRepeats(false);
    }

    /// Adds a point to the line with this name. The first time you use a name, a new line is created.
    public synchronized void addPoint(String lineName, Quantity<?> x, Quantity<?> y) {
        xAxis.check(x);
        yAxis.check(y);
        boolean firstPoint = xAxis.first == null;
        if (firstPoint) {
            xAxis.first = x;
            yAxis.first = y;
        }

        if (lines.getSeriesIndex(lineName) < 0) {
            // false: keep the points in the order in which they are added
            lines.addSeries(new XYSeries(lineName, false));
        }
        lines.getSeries(lineName).add(x.si, y.si);

        if (live != null && firstPoint) {
            // Only now the axes know what they show, so the open chart gets its labels, with this point
            redraw();
        } else if (live != null) {
            waiting.add(new NewPoint(lineName, xAxis.value(x.si), yAxis.value(y.si)));
            planUpdate();
        }
    }

    /// Adds a point with two plain numbers, so without a unit, to the line with this name.
    public void addPoint(String lineName, double x, double y) {
        addPoint(lineName, Dimensionless.ofSi(x), Dimensionless.ofSi(y));
    }

    /// Chooses the name and the unit of the horizontal axis, for example "Time" and Duration.Unit.min. You don't have to: without
    /// this, the chart uses the standard (SI) unit.
    public synchronized void setXAxis(String name, UnitInterface<?> unit) {
        xAxis.set(name, unit);
        redraw();
    }

    /// Chooses only the name of the horizontal axis. This is also what you need for plain numbers, such as "Ice cubes".
    public synchronized void setXAxis(String name) {
        xAxis.set(name, null);
        redraw();
    }

    /// Chooses the name and the unit of the vertical axis, for example "Speed" and Speed.Unit.km_h.
    public synchronized void setYAxis(String name, UnitInterface<?> unit) {
        yAxis.set(name, unit);
        redraw();
    }

    /// Chooses only the name of the vertical axis.
    public synchronized void setYAxis(String name) {
        yAxis.set(name, null);
        redraw();
    }

    /// Opens a window with the chart. The program stops when you close the window.
    public void show() {
        SwingUtilities.invokeLater(() -> Windows.open(title, inside(), 1024, 768));
    }

    /// What the window shows: the chart, which you can zoom into with the mouse.
    JComponent inside() {
        return new ChartPanel(createChart());
    }

    /// Makes the chart. From now on, new points also go to this chart, on the Swing thread. [#show()] calls this on the Swing
    /// thread; a test may call it from its own thread, as long as it reads the chart after the Swing thread is done.
    synchronized JFreeChart createChart() {
        XYSeriesCollection shownLines = inChosenUnits();
        JFreeChart chart = ChartFactory.createXYLineChart(title, xAxis.label(), yAxis.label(), shownLines);
        XYLineAndShapeRenderer renderer = new XYLineAndShapeRenderer(true, false);

        for (int i = 0; i < shownLines.getSeriesCount(); i++) {
            style(renderer, i, shownLines.getItemCount(i));
        }

        chart.getXYPlot().setRenderer(renderer);
        chart.getXYPlot().setBackgroundPaint(Color.WHITE);
        chart.getXYPlot().setDomainGridlinePaint(Color.LIGHT_GRAY);
        chart.getXYPlot().setRangeGridlinePaint(Color.LIGHT_GRAY);
        live = new Live(chart, renderer);
        // This chart already has every point
        waiting.clear();
        newAxes = false;
        return chart;
    }

    /// Gives line i its color, a thick stroke, and a dot when it has only one point. Only what changes is set, because
    /// every change makes the chart draw itself again.
    private static void style(XYLineAndShapeRenderer renderer, int i, int points) {
        if (renderer.getSeriesPaint(i) == null) {
            // false: the chart doesn't have to know yet, the line below tells it
            renderer.setSeriesPaint(i, COLORS[i % COLORS.length], false);
            renderer.setSeriesStroke(i, new BasicStroke(3), false);
            renderer.setSeriesShape(i, DOT, false);
        }
        Boolean dot = points == 1;
        if (!dot.equals(renderer.getSeriesShapesVisible(i))) {
            renderer.setSeriesShapesVisible(i, dot);
        }
    }

    /// After a new axis name or unit, an open chart gets new labels, and all its points in the new unit.
    private void redraw() {
        if (live != null) {
            // All points come again, so the waiting ones too
            newAxes = true;
            waiting.clear();
            planUpdate();
        }
    }

    /// The open chart gets the changes soon, all together. Call this only while you hold the lock of this chart.
    private void planUpdate() {
        if (!update.isRunning()) {
            update.start();
        }
    }

    /// Gives the open chart what changed since the last time. The timer runs this on the Swing thread; a test may run it
    /// there itself, so it doesn't have to wait.
    void updateTheOpenChart() {
        Live shown;
        List<NewPoint> points;
        XYSeriesCollection allPoints = null;
        String xLabel = null;
        String yLabel = null;
        // Take the changes at one moment, so no point is lost or added twice
        synchronized (this) {
            shown = live;
            points = List.copyOf(waiting);
            waiting.clear();
            if (newAxes) {
                // All points come again, also the ones that were waiting
                points = List.of();
                allPoints = inChosenUnits();
                xLabel = xAxis.label();
                yLabel = yAxis.label();
                newAxes = false;
            }
        }
        if (shown == null) {
            return;
        }
        if (allPoints != null) {
            shown.replace(allPoints, xLabel, yLabel);
        }
        shown.add(points);
    }

    /// A point for the open chart, in the units of the axes.
    private record NewPoint(String lineName, double x, double y) {
    }

    /// The chart that is shown. Use it only on the Swing thread.
    private record Live(JFreeChart chart, XYLineAndShapeRenderer renderer) {

        XYSeriesCollection lines() {
            return (XYSeriesCollection) chart.getXYPlot().getDataset();
        }

        /// Adds the points quietly, and then tells the chart once for each line, so it is redrawn only once.
        void add(List<NewPoint> points) {
            XYSeriesCollection shownLines = lines();
            // The numbers of the lines, because a line counts as equal to another line with the same points
            Set<Integer> changed = new LinkedHashSet<>();
            for (NewPoint point : points) {
                int i = shownLines.getSeriesIndex(point.lineName());
                if (i < 0) {
                    shownLines.addSeries(new XYSeries(point.lineName(), false));
                    i = shownLines.getSeriesCount() - 1;
                }
                shownLines.getSeries(i).add(point.x(), point.y(), false);
                changed.add(i);
            }
            for (int i : changed) {
                XYSeries line = shownLines.getSeries(i);
                line.fireSeriesChanged();
                style(renderer, i, line.getItemCount());
            }
        }

        void replace(XYSeriesCollection shownLines, String xLabel, String yLabel) {
            chart.getXYPlot().setDataset(shownLines);
            chart.getXYPlot().getDomainAxis().setLabel(xLabel);
            chart.getXYPlot().getRangeAxis().setLabel(yLabel);
            for (int i = 0; i < shownLines.getSeriesCount(); i++) {
                style(renderer, i, shownLines.getItemCount(i));
            }
        }
    }

    /// The points are kept in standard units. Here they are converted to the units of the axes.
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

    /// One of the two axes: what it shows, and in which unit.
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

        /// The value in the unit of this axis.
        double value(double si) {
            return unit == null ? si : unit.fromBaseValue(si);
        }

        /// For example "Length (m)", or the name and the unit that you chose.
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
