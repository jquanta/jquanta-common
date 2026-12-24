package jquanta.common.charts;

import org.djunits.quantity.Dimensionless;
import org.djunits.quantity.Temperature;
import org.djunits.quantity.def.AbsQuantity;
import org.djunits.quantity.def.Quantity;
import org.djunits.quantity.def.Reference;
import org.djunits.unit.UnitInterface;
import org.djunits.unit.si.SIUnit;
import org.djunits.value.Value;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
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
/// A [Temperature] works too, and every other quantity that is counted from a fixed point, such as a time on the
/// clock. A temperature in °C and one in K end up on the same scale.
///
/// The chart is live: points that you add after [#show()] appear in the open window. So you can watch a line grow while
/// your program computes it, in an exercise or in a simulation. The window gets the new points about 30 times a second,
/// all at once, so even many points stay fast. You may add points from any thread; the window is always changed on the
/// Swing thread.
///
/// You can zoom in to look closer at a part of the chart, for example where a line crosses a limit. [#noZoom()] turns
/// that off.
///
/// The real drawing is done by JFreeChart, see https://www.jfree.org/jfreechart/.
public final class SimpleChart {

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

    /// The charts in the windows, one for every [#show()] or [#createChart()].
    private final List<Live> shown = new ArrayList<>();
    private boolean zoomable = true;

    private final Timer update = new Timer(MILLISECONDS_BETWEEN_UPDATES, tick -> updateTheOpenChart());

    /// A new, empty chart. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window and of the chart
    public SimpleChart(String title) {
        this.title = title;
        update.setRepeats(false);
    }

    /// Adds a point to the line with this name. The first time you use a name, a new line is created.
    ///
    /// @throws IllegalArgumentException if a value is infinite or not a number, or doesn't fit on the axis
    public void addPoint(String lineName, Quantity<?> x, Quantity<?> y) {
        add(lineName, x, y);
    }

    /// Adds a point with a vertical value that is counted from a fixed point, such as a temperature over time.
    ///
    /// @throws IllegalArgumentException if a value is infinite or not a number, or doesn't fit on the axis
    public void addPoint(String lineName, Quantity<?> x, AbsQuantity<?, ?, ?> y) {
        add(lineName, x, y);
    }

    /// Adds a point with a horizontal value that is counted from a fixed point, such as a time on the clock.
    ///
    /// @throws IllegalArgumentException if a value is infinite or not a number, or doesn't fit on the axis
    public void addPoint(String lineName, AbsQuantity<?, ?, ?> x, Quantity<?> y) {
        add(lineName, x, y);
    }

    /// Adds a point with two values that are counted from a fixed point, such as a temperature at a time on the clock.
    ///
    /// @throws IllegalArgumentException if a value is infinite or not a number, or doesn't fit on the axis
    public void addPoint(String lineName, AbsQuantity<?, ?, ?> x, AbsQuantity<?, ?, ?> y) {
        add(lineName, x, y);
    }

    private synchronized void add(String lineName, Value<?> x, Value<?> y) {
        if (!Double.isFinite(Axis.ownSi(x)) || !Double.isFinite(Axis.ownSi(y))) {
            throw new IllegalArgumentException("A chart can't show a point at " + x + ", " + y
                    + ". Is there a division by 0 in your program?");
        }
        xAxis.check(x);
        yAxis.check(y);
        boolean firstPoint = xAxis.first == null;
        double xSi = xAxis.si(x);
        double ySi = yAxis.si(y);
        if (firstPoint) {
            xAxis.first = x;
            yAxis.first = y;
        }

        if (lines.getSeriesIndex(lineName) < 0) {
            // false: keep the points in the order in which they are added
            lines.addSeries(new XYSeries(lineName, false));
        }
        lines.getSeries(lineName).add(xSi, ySi);

        if (firstPoint) {
            // Only now the axes know what they show, so an open chart gets its labels, with this point
            redraw();
        } else if (!shown.isEmpty()) {
            NewPoint point = new NewPoint(lineName, xAxis.value(xSi), yAxis.value(ySi));
            shown.forEach(live -> live.waiting.add(point));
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

    /// Always shows the whole chart. Without this, you can zoom in and out with the scroll wheel, toward the mouse, and
    /// zoom in on a part if you drag a box around it. You move the chart if you drag it with Ctrl (Alt on a Mac). The keys
    /// +, - and 0, the arrow keys and the buttons below the chart do the same. Call it before [#show()]: it is for the
    /// windows that open after it.
    public synchronized void noZoom() {
        zoomable = false;
    }

    /// Opens a window with the chart. You may do this more than once: every window shows the same chart, and gets the new
    /// points. When all windows are closed and your main method is done, the program stops.
    public void show() {
        SwingUtilities.invokeLater(() -> Windows.open(title, inside(), 1024, 768));
    }

    /// What the window shows: the chart, and if you may zoom, the buttons for it below the chart. When the window closes, the
    /// chart gets no new points anymore.
    JComponent inside() {
        JFreeChart chart = createChart();
        boolean zoom;
        synchronized (this) {
            zoom = zoomable;
        }
        ChartPanel panel = new ChartPanel(chart, true, true, true, zoom, true) {
            @Override
            public void removeNotify() {
                super.removeNotify();
                forget(chart);
            }
        };
        panel.setMouseZoomable(zoom);
        if (!zoom) {
            return panel;
        }
        XYPlot plot = chart.getXYPlot();
        plot.setDomainPannable(true);
        plot.setRangePannable(true);
        panel.setMouseWheelEnabled(true);
        panel.setZoomInFactor(1 / PanZoom.ZOOM_PER_KEY);
        panel.setZoomOutFactor(PanZoom.ZOOM_PER_KEY);
        // Otherwise the keys and buttons zoom around the middle of the axes, and not toward the point
        panel.setZoomAroundAnchor(true);
        Zoomable target = zoomTarget(panel);
        PanZoom.addKeys(panel, target);
        JPanel buttons = new JPanel();
        PanZoom.buttons(panel, target).forEach(buttons::add);
        JPanel inside = new JPanel(new BorderLayout());
        inside.add(panel);
        inside.add(buttons, BorderLayout.SOUTH);
        return inside;
    }

    /// The keys and the buttons for zooming and moving, done by JFreeChart.
    static Zoomable zoomTarget(ChartPanel panel) {
        return new Zoomable() {
            @Override
            public void zoom(double factor, Point2D toward) {
                if (factor > 1) {
                    panel.zoomInBoth(toward.getX(), toward.getY());
                } else if (factor < 1) {
                    panel.zoomOutBoth(toward.getX(), toward.getY());
                }
            }

            @Override
            public void pan(double pixelsRight, double pixelsDown) {
                Rectangle2D area = panel.getScreenDataArea();
                if (area.getWidth() <= 0 || area.getHeight() <= 0) {
                    return;
                }
                XYPlot plot = panel.getChart().getXYPlot();
                Point2D middle = new Point2D.Double(area.getCenterX(), area.getCenterY());
                // The same as when you drag the chart: the axes go the other way
                plot.panDomainAxes(-pixelsRight / area.getWidth(), panel.getChartRenderingInfo().getPlotInfo(), middle);
                plot.panRangeAxes(pixelsDown / area.getHeight(), panel.getChartRenderingInfo().getPlotInfo(), middle);
            }

            @Override
            public void reset() {
                panel.restoreAutoBounds();
            }
        };
    }

    /// A closed window doesn't need the new points anymore.
    private synchronized void forget(JFreeChart chart) {
        shown.removeIf(live -> live.chart == chart);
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
        // This chart already has every point, so it waits for nothing yet
        shown.add(new Live(chart, renderer));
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
        for (Live live : shown) {
            // All points come again, so the waiting ones too
            live.newAxes = true;
            live.waiting.clear();
        }
        if (!shown.isEmpty()) {
            planUpdate();
        }
    }

    /// The open chart gets the changes soon, all together. Call this only while you hold the lock of this chart.
    private void planUpdate() {
        if (!update.isRunning()) {
            update.start();
        }
    }

    /// Gives the open charts what changed since the last time. The timer runs this on the Swing thread; a test may run it
    /// there itself, so it doesn't have to wait.
    void updateTheOpenChart() {
        List<Change> changes = new ArrayList<>();
        // Take the changes at one moment, so no point is lost or added twice
        synchronized (this) {
            for (Live live : shown) {
                if (live.newAxes) {
                    // All points come again, also the ones that were waiting
                    changes.add(new Change(live, List.of(), inChosenUnits(), xAxis.label(), yAxis.label()));
                    live.newAxes = false;
                } else {
                    changes.add(new Change(live, List.copyOf(live.waiting), null, null, null));
                }
                live.waiting.clear();
            }
        }
        for (Change change : changes) {
            if (change.allPoints() != null) {
                change.live().replace(change.allPoints(), change.xLabel(), change.yLabel());
            }
            change.live().add(change.points());
        }
    }

    /// A point for the open chart, in the units of the axes.
    private record NewPoint(String lineName, double x, double y) {
    }

    /// What one open chart gets: new points, or all points again with new labels.
    private record Change(Live live, List<NewPoint> points, XYSeriesCollection allPoints, String xLabel, String yLabel) {
    }

    /// A chart that is shown. Change the chart only on the Swing thread, and the rest only while you hold the lock of
    /// the SimpleChart.
    private static final class Live {

        private final JFreeChart chart;
        private final XYLineAndShapeRenderer renderer;
        /// Points that this chart doesn't have yet, in the units of the axes.
        private final List<NewPoint> waiting = new ArrayList<>();
        /// If this chart needs all its points again, after a new axis name or unit.
        private boolean newAxes;

        Live(JFreeChart chart, XYLineAndShapeRenderer renderer) {
            this.chart = chart;
            this.renderer = renderer;
        }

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

    /// One of the two axes: what it shows, and in which unit. A value is a Quantity, or an AbsQuantity that is counted
    /// from a fixed point. That fixed point is the reference of DJUnits.
    private static class Axis {

        private final String letter;
        private Value<?> first;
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

        void check(Value<?> value) {
            if (first != null && !sameKind(first, value)) {
                throw new IllegalArgumentException("The " + letter + "-axis of this chart shows " + describe(first)
                        + ", so you cannot add " + describe(value) + " to it.");
            }
            checkUnit(value, unit);
        }

        /// A temperature in °C and one in K are the same kind, but a temperature and a temperature difference are not.
        private static boolean sameKind(Value<?> one, Value<?> other) {
            if (one instanceof AbsQuantity<?, ?, ?> || other instanceof AbsQuantity<?, ?, ?>) {
                return one.getClass().equals(other.getClass());
            }
            return describe(one).equals(describe(other));
        }

        private void checkUnit(Value<?> value, UnitInterface<?> unit) {
            if (value != null && unit != null && !siUnit(value).equals(unit.siUnit())) {
                throw new IllegalArgumentException("The " + letter + "-axis of this chart shows " + describe(value)
                        + ", so its unit cannot be " + unit.getDisplayAbbreviation() + ".");
            }
        }

        /// The value in standard units. Something from a fixed point is counted from the fixed point of the first value,
        /// so 300 K is 26.85 on an axis that started with 20 °C.
        @SuppressWarnings({"rawtypes", "unchecked"})
        double si(Value<?> value) {
            if (value instanceof AbsQuantity absolute && first instanceof AbsQuantity firstAbsolute) {
                try {
                    return absolute.relativeTo(firstAbsolute.getReference()).si();
                } catch (IllegalArgumentException e) {
                    String kind = first.getClass().getSimpleName() + ".Reference.";
                    String zero = firstAbsolute.getReference().getId();
                    throw new IllegalArgumentException("The " + letter + "-axis of this chart counts from " + zero + ", but "
                            + value + " counts from " + absolute.getReference().getId() + ", and one can't be turned into "
                            + "the other. Use " + kind + zero + " for all points.", e);
                }
            }
            return ownSi(value);
        }

        /// The value in standard units, from its own fixed point if it has one.
        static double ownSi(Value<?> value) {
            return value instanceof Quantity<?> quantity ? quantity.si() : ((AbsQuantity<?, ?, ?>) value).si();
        }

        private static SIUnit siUnit(Value<?> value) {
            return value instanceof Quantity<?> quantity ? quantity.siUnit() : ((AbsQuantity<?, ?, ?>) value).siUnit();
        }

        /// The value in the unit of this axis. For a temperature, that unit also chooses the zero: 0 °C or 0 K.
        @SuppressWarnings({"rawtypes", "unchecked"})
        double value(double si) {
            if (first instanceof AbsQuantity firstAbsolute) {
                UnitInterface<?> shownUnit = unit == null ? firstAbsolute.getDisplayUnit() : unit;
                if (shownUnit instanceof Temperature.Unit temperatureUnit) {
                    Reference zero = new Temperature(0, temperatureUnit).getReference();
                    AbsQuantity value = firstAbsolute.getReference().instantiate(firstAbsolute.getQuantity().instantiateSi(si));
                    return value.relativeTo(zero).getInUnit(temperatureUnit);
                }
                return shownUnit.fromBaseValue(si);
            }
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

        private static String describe(Value<?> value) {
            if (value instanceof Dimensionless) {
                return LABEL_WITHOUT_UNIT;
            }
            return value.getClass().getSimpleName() + " (" + standardUnit(value) + ")";
        }

        /// The standard unit, or for something from a fixed point the unit of its own value: 20 °C is in °C.
        private static String standardUnit(Value<?> value) {
            if (value instanceof AbsQuantity<?, ?, ?>) {
                return value.getDisplayUnit().getDisplayAbbreviation();
            }
            return value.getDisplayUnit().getBaseUnit().getDisplayAbbreviation();
        }
    }
}
