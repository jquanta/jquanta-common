package jquanta.common.charts;

import java.awt.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Locale;
import javax.swing.*;

/// Plays an animation that goes on by itself, such as a grid or particles in a box. It shows the moment that belongs to the
/// clock of the computer, so a slow computer doesn't make the animation slower. Below it are the buttons Again and Pause,
/// and the sliders.
///
/// If your program fails while it plays, for example with a division by 0, the animation stops and shows what went wrong.
final class Stage extends JPanel {

    /// What a [Stage] plays.
    interface Scene {

        /// Back to the start, for the button Again.
        void restart();

        /// Goes on to this moment, in seconds of the animation. The moments only go forward, until the next restart.
        void advance(double seconds);

        /// The last moment, in seconds of the animation, or infinity if it goes on until the window closes.
        double end();

        /// Draws the moment that it is at now.
        void draw(Graphics2D g, int width, int height);
    }

    /// The space around the drawing, for the numbers along the sides.
    static final int MARGIN = 70;
    private static final int MILLISECONDS_PER_PICTURE = 16;
    private static final Color PROBLEM = new Color(0xB00020);

    final Timer timer = new Timer(MILLISECONDS_PER_PICTURE, tick -> next(System.nanoTime()));
    final JButton pause = new JButton("Pause");
    private final Scene scene;
    private final double pace;
    /// The clock of the computer when it started, or went on after a pause, in nanoseconds.
    long start;
    /// The moment of the animation at that time.
    private double startSeconds;
    /// The moment of the animation that it shows now.
    double seconds;
    /// What went wrong in your program, or null.
    String problem;

    /// A stage that plays this scene.
    ///
    /// @param pace the number of seconds of the animation in one second on the screen
    Stage(Scene scene, double pace) {
        this.scene = scene;
        this.pace = pace;
        pause.setFocusable(false);
        pause.addActionListener(click -> pauseOrGoOn());
    }

    /// Plays it from the start.
    void play() {
        problem = null;
        seconds = 0;
        startSeconds = 0;
        try {
            scene.restart();
            scene.advance(0);
        } catch (RuntimeException e) {
            fail(e);
            return;
        }
        start = System.nanoTime();
        pause.setText("Pause");
        timer.start();
        repaint();
    }

    /// Stops for a while, or goes on after that.
    void pauseOrGoOn() {
        if (timer.isRunning()) {
            timer.stop();
            pause.setText("Go on");
        } else if (seconds < scene.end() && problem == null) {
            startSeconds = seconds;
            start = System.nanoTime();
            pause.setText("Pause");
            timer.start();
        }
    }

    /// Goes to the moment that belongs to this time on the clock of the computer, in nanoseconds.
    void next(long now) {
        seconds = Math.min(scene.end(), startSeconds + (now - start) / 1e9 * pace);
        try {
            scene.advance(seconds);
        } catch (RuntimeException e) {
            fail(e);
            return;
        }
        if (seconds >= scene.end()) {
            timer.stop();
        }
        repaint();
    }

    /// Stops, and tells what went wrong: on the screen, and with all details in the console.
    private void fail(RuntimeException e) {
        timer.stop();
        problem = e.getMessage() == null ? e.toString() : e.getMessage();
        e.printStackTrace();
        repaint();
    }

    /// The window: this stage, and below it the buttons and the sliders.
    JPanel inside(List<Slider> sliders) {
        JButton again = new JButton("Again");
        again.setFocusable(false);
        again.addActionListener(click -> play());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 6));
        bottom.add(again);
        bottom.add(pause);
        sliders.forEach(slider -> bottom.add(slider.createControl()));

        JPanel inside = new JPanel(new BorderLayout());
        inside.add(this);
        inside.add(bottom, BorderLayout.SOUTH);
        return inside;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        scene.draw(g, getWidth(), getHeight());
        if (problem != null) {
            drawProblem(g, getWidth(), getHeight());
        }
        g.dispose();
    }

    private void drawProblem(Graphics2D g, int width, int height) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, 16f));
        FontMetrics metrics = g.getFontMetrics();
        String text = "Your program stopped the animation: " + problem;
        int textWidth = Math.min(width - 40, metrics.stringWidth(text));
        int x = (width - textWidth) / 2;
        int y = height / 2;
        g.setColor(new Color(255, 255, 255, 235));
        g.fillRect(x - 12, y - 28, textWidth + 24, 44);
        g.setColor(PROBLEM);
        g.drawRect(x - 12, y - 28, textWidth + 24, 44);
        g.drawString(text, x, y);
    }

    /// The window closes, so stop. Otherwise the program would keep going.
    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    /// Smooth lines and letters, on a white background.
    static void begin(Graphics2D g, int width, int height) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);
    }

    /// The large clock at the top left, and a smaller text next to it.
    static void header(Graphics2D g, String clock, String rest) {
        g.setColor(Color.DARK_GRAY);
        g.setFont(g.getFont().deriveFont(Font.BOLD, 22f));
        g.drawString(clock, MARGIN, 36);
        int clockWidth = Math.max(160, g.getFontMetrics().stringWidth(clock));
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 14f));
        g.drawString(rest, MARGIN + clockWidth + 30, 35);
    }

    /// A list of names with their colors, such as the kinds of particles, at the top right.
    static void legend(Graphics2D g, int right, int top, List<String> names, List<Color> colors) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, 15f));
        int widest = names.stream().mapToInt(name -> g.getFontMetrics().stringWidth(name)).max().orElse(0);
        for (int i = 0; i < names.size(); i++) {
            int y = top + 22 * i;
            g.setColor(colors.get(i));
            g.fillRoundRect(right - widest - 24, y - 11, 14, 14, 4, 4);
            g.setColor(Color.DARK_GRAY);
            g.drawString(names.get(i), right - widest, y + 1);
        }
    }

    /// The color of the line or the ball with this number.
    static Color color(int number) {
        return SimpleChart.COLORS[number % SimpleChart.COLORS.length];
    }

    /// The same color, but you can see through it. 0 is invisible, and 255 is solid.
    static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    /// A moment in a unit that fits it: 3.20 ms, 12.50 s, 4 min 05 s, 3 h 20 min or 12.5 days.
    static String clock(double seconds) {
        double size = Math.abs(seconds);
        if (size == 0) {
            return "0 s";
        } else if (size < 1e-12) {
            return String.format(Locale.ENGLISH, "%.1f fs", seconds * 1e15);
        } else if (size < 1e-9) {
            return String.format(Locale.ENGLISH, "%.1f ps", seconds * 1e12);
        } else if (size < 1e-6) {
            return String.format(Locale.ENGLISH, "%.1f ns", seconds * 1e9);
        } else if (size < 1e-3) {
            return String.format(Locale.ENGLISH, "%.1f µs", seconds * 1e6);
        } else if (size < 1) {
            return String.format(Locale.ENGLISH, "%.1f ms", seconds * 1e3);
        } else if (size < 60) {
            return String.format(Locale.ENGLISH, "%.2f s", seconds);
        } else if (size < 3600) {
            return String.format(Locale.ENGLISH, "%d min %02d s", (long) (seconds / 60), (long) (seconds % 60));
        } else if (size < 2 * 86400) {
            return String.format(Locale.ENGLISH, "%d h %02d min", (long) (seconds / 3600), (long) (seconds % 3600 / 60));
        } else if (size < 3 * 365.25 * 86400) {
            return String.format(Locale.ENGLISH, "%.1f days", seconds / 86400);
        }
        return String.format(Locale.ENGLISH, "%.1f years", seconds / (365.25 * 86400));
    }

    /// How much faster or slower than reality, such as "10 times as fast", or an empty text for the real pace.
    static String pace(double pace) {
        if (Math.abs(pace - 1) < 1e-9) {
            return "real time";
        }
        return pace > 1 ? number(pace) + " times as fast" : number(1 / pace) + " times as slow";
    }

    /// A number with at most three digits that matter, such as 0.25, 440 or 6.67E-11.
    static String number(double number) {
        return Slider.number(number);
    }

    /// A length in a unit that fits the size of a whole range of lengths, so all numbers along a side have the same unit.
    record LengthScale(String unit, double meters) {

        /// The unit for numbers in a range of this many meters.
        static LengthScale of(double range) {
            double size = Math.abs(range);
            if (size >= 5e3) {
                return new LengthScale("km", 1e3);
            } else if (size >= 1) {
                return new LengthScale("m", 1);
            } else if (size >= 1e-2) {
                return new LengthScale("cm", 1e-2);
            } else if (size >= 1e-3) {
                return new LengthScale("mm", 1e-3);
            } else if (size >= 1e-6) {
                return new LengthScale("µm", 1e-6);
            } else if (size >= 1e-9) {
                return new LengthScale("nm", 1e-9);
            }
            return new LengthScale("pm", 1e-12);
        }

        /// A length in this unit, such as "2.5 cm".
        String text(double length) {
            double value = new BigDecimal(length / meters).round(new MathContext(6)).doubleValue();
            return number(value) + " " + unit;
        }
    }
}
