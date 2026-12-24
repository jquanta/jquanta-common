package jquanta.common.charts;

import org.djunits.quantity.Duration;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

public class GridAnimationTest {

    /** The Game of Life: a cell lives on with 2 or 3 living neighbors, and is born with 3. */
    private static final GridAnimation.Rule LIFE = (cells, row, column) -> {
        int neighbors = cells.countNeighbors(row, column, 1);
        return neighbors == 3 || neighbors == 2 && cells.get(row, column) == 1 ? 1 : 0;
    };

    @Test
    public void testAllCellsChangeAtTheSameMoment() {
        GridAnimation grid = new GridAnimation("life", 5, 5);
        for (int column = 1; column <= 3; column++) {
            grid.set(2, column, 1);
        }
        grid.setRule(LIFE);
        GridAnimation.Model model = grid.new Model();
        model.restart();

        model.nextStep();
        for (int row = 0; row < 5; row++) {
            for (int column = 0; column < 5; column++) {
                assertEquals(column == 2 && row >= 1 && row <= 3 ? 1 : 0, model.now[row][column], row + ", " + column);
            }
        }
        model.nextStep();
        assertEquals(1, model.now[2][1], "a blinker turns back");
        assertEquals(0, model.now[1][2]);
        assertEquals(2, model.step);
    }

    @Test
    public void testTheTimeTellsTheStep() {
        GridAnimation grid = new GridAnimation("steps", 3, 3);
        grid.setRule((cells, row, column) -> cells.get(row, column) + 1);
        grid.setStepsPerSecond(4);
        grid.setSteps(10);
        GridAnimation.Model model = grid.new Model();
        model.restart();
        model.advance(1.1);
        assertEquals(4, model.step);
        assertEquals(4, model.now[1][1]);
        model.advance(100);
        assertEquals(10, model.step, "it stops after 10 steps");
        assertEquals(2.5, model.end(), 1e-9);

        model.restart();
        assertEquals(0, model.now[1][1], "Again starts with the first grid");
    }

    @Test
    public void testARuleGoesOnForever() {
        GridAnimation grid = new GridAnimation("forever", 2, 2);
        grid.setRule((cells, row, column) -> 0);
        assertEquals(Double.POSITIVE_INFINITY, grid.new Model().end());
        GridAnimation still = new GridAnimation("still", 2, 2);
        assertEquals(0, still.new Model().end(), "without a rule, there is only the first grid");
    }

    @Test
    public void testNeighborsAndTheOutside() {
        GridAnimation grid = new GridAnimation("edges", 3, 3);
        grid.set(0, 0, 2);
        grid.set(1, 1, 5);
        grid.setOutside(1);
        double[] seen = new double[4];
        grid.setRule((cells, row, column) -> {
            if (row == 0 && column == 0) {
                seen[0] = cells.sumOfNeighbors(0, 0);
                seen[1] = cells.countNeighbors(0, 0, 1);
                seen[2] = cells.get(-1, 7);
                seen[3] = cells.rows() * 10 + cells.columns();
            }
            return cells.get(row, column);
        });
        GridAnimation.Model model = grid.new Model();
        model.restart();
        model.nextStep();
        assertEquals(5 + 5, seen[0], "the middle, and 5 cells outside the grid");
        assertEquals(5, seen[1]);
        assertEquals(1, seen[2]);
        assertEquals(33, seen[3]);
    }

    @Test
    public void testTheSameSeedGivesTheSameRun() {
        GridAnimation grid = new GridAnimation("chance", 10, 10);
        grid.setSeed(42);
        grid.setRule((cells, row, column) -> cells.random() < 0.5 ? 1 : 0);
        GridAnimation.Model one = grid.new Model();
        GridAnimation.Model other = grid.new Model();
        one.restart();
        other.restart();
        one.nextStep();
        other.nextStep();
        assertArrayEquals(one.now, other.now);
        int ones = 0;
        for (double[] row : one.now) {
            for (double value : row) {
                ones += (int) value;
            }
        }
        assertTrue(ones > 20 && ones < 80, "about half: " + ones);
    }

    @Test
    public void testTheStartRuleRunsAtEveryStart() {
        GridAnimation grid = new GridAnimation("start", 4, 4);
        grid.set(0, 0, 7);
        Slider slider = grid.addSlider("Value", 0, 10, 3, "");
        grid.setStart((cells, row, column) -> cells.get(row, column) == 7 ? 7 : slider.value());
        assertEquals(7, cells(grid)[0][0]);
        assertEquals(3, cells(grid)[2][2]);
        slider.set(9);
        assertEquals(9, cells(grid)[2][2], "Again starts with the new value");
    }

    @Test
    public void testFramesPlayOneByOne() {
        GridAnimation grid = new GridAnimation("frames", 1, 2);
        grid.addFrame(new double[][] {{0, 1}});
        grid.addFrame(new double[][] {{2, 3}});
        grid.addFrame(new double[][] {{4, 5}});
        grid.setStepsPerSecond(2);
        GridAnimation.Model model = grid.new Model();
        model.restart();
        assertEquals(1, model.now[0][1]);
        model.advance(0.5);
        assertEquals(3, model.now[0][1]);
        model.advance(9);
        assertEquals(5, model.now[0][1]);
        assertEquals(1, model.end(), 1e-9);
    }

    @Test
    public void testGroupsHaveTheirColorAndAreCounted() {
        GridAnimation grid = new GridAnimation("groups", 10, 10);
        grid.set(5, 5, 1);
        grid.set(0, 0, 9);
        grid.setColor(0, Color.GREEN, "Healthy");
        grid.setColor(1, Color.RED, "Ill");
        GridAnimation.Model model = grid.new Model();
        model.restart();
        BufferedImage cells = model.image();
        assertEquals(Color.RED.getRGB(), cells.getRGB(5, 5));
        assertEquals(Color.GREEN.getRGB(), cells.getRGB(4, 5));
        assertEquals(new Color(0xB0B0B0).getRGB(), cells.getRGB(0, 0), "a number without a color is gray");

        BufferedImage picture = StageTest.picture(model, 900, 600);
        assertTrue(StageTest.count(picture, Color.RED) > 100, "one large red cell");
        assertTrue(StageTest.count(picture, Color.GREEN) > 98 * 100);
    }

    @Test
    public void testAHeatMapGoesFromBlueToRed() {
        GridAnimation grid = new GridAnimation("heat", 1, 3);
        grid.set(0, 1, 50);
        grid.set(0, 2, 100);
        GridAnimation.Model model = grid.new Model();
        model.restart();
        BufferedImage cells = model.image();
        assertEquals(new Color(0x1B2A6B).getRGB(), cells.getRGB(0, 0));
        assertEquals(new Color(0x9AD1D4).getRGB(), cells.getRGB(1, 0));
        assertEquals(new Color(0xD7301F).getRGB(), cells.getRGB(2, 0));

        GridAnimation fixed = new GridAnimation("range", 1, 1);
        fixed.set(0, 0, 500);
        fixed.setRange(0, 1000);
        GridAnimation.Model fixedModel = fixed.new Model();
        fixedModel.restart();
        assertEquals(new Color(0x9AD1D4).getRGB(), fixedModel.image().getRGB(0, 0));
        assertEquals(GridAnimation.heat(1), GridAnimation.heat(7), "beyond the end, the color of the end");
        assertNotNull(StageTest.picture(model, 600, 400));
    }

    @Test
    public void testTheClockShowsTheTimeOfAStep() {
        GridAnimation grid = new GridAnimation("days", 3, 3);
        grid.setTimePerStep(new Duration(1, Duration.Unit.day));
        grid.setRule((cells, row, column) -> 0);
        GridAnimation.Model model = grid.new Model();
        model.restart();
        model.advance(0.5);
        BufferedImage early = StageTest.picture(model, 600, 400);
        model.advance(30);
        assertFalse(SimpleAnimationTest.sameImage(early, StageTest.picture(model, 600, 400)), "the clock moved on");
    }

    @Test
    public void testARuleWithADivisionByZeroIsExplained() {
        GridAnimation grid = new GridAnimation("zero", 2, 2);
        grid.setRule((cells, row, column) -> 1 / cells.get(row, column));
        GridAnimation.Model model = grid.new Model();
        model.restart();
        IllegalArgumentException problem = assertThrows(IllegalArgumentException.class, model::nextStep);
        assertEquals("The rule gives Infinity for row 0, column 0 in step 0. Is there a division by 0 in your program?",
                problem.getMessage());
    }

    @Test
    public void testRefusesWrongInput() {
        assertEquals("A grid needs 1 to 2000 rows and columns, not 0 rows and 5 columns.",
                assertThrows(IllegalArgumentException.class, () -> new GridAnimation("", 0, 5)).getMessage());
        GridAnimation grid = new GridAnimation("", 3, 4);
        assertEquals("The grid has rows 0 to 2 and columns 0 to 3, so there is no cell at row 3, column 0.",
                assertThrows(IllegalArgumentException.class, () -> grid.set(3, 0, 1)).getMessage());
        assertEquals("The grid can't show NaN at row 0, column 0. Is there a division by 0 in your program?",
                assertThrows(IllegalArgumentException.class, () -> grid.set(0, 0, Double.NaN)).getMessage());
        assertEquals("A frame of this grid needs 3 rows and 4 columns, not 1 rows and 1 columns.",
                assertThrows(IllegalArgumentException.class, () -> grid.addFrame(new double[][] {{1}})).getMessage());
        assertThrows(IllegalArgumentException.class, () -> grid.setRange(5, 5));
        assertThrows(IllegalArgumentException.class, () -> grid.setStepsPerSecond(0));
        assertThrows(IllegalArgumentException.class, () -> grid.setTimePerStep(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> grid.setSteps(-1));
        grid.addSlider("a", 0, 1, 0, "");
        grid.addSlider("b", 0, 1, 0, "");
        assertEquals("An animation has room for 2 sliders, and this one has 2 already.",
                assertThrows(IllegalStateException.class, () -> grid.addSlider("c", 0, 1, 0, "")).getMessage());
        grid.setRule((cells, row, column) -> 0);
        grid.addFrame(new double[3][4]);
        assertEquals("Give the grid a rule or frames, but not both.",
                assertThrows(IllegalStateException.class, grid::show).getMessage());
    }

    private static double[][] cells(GridAnimation grid) {
        GridAnimation.Model model = grid.new Model();
        model.restart();
        return model.now;
    }
}
