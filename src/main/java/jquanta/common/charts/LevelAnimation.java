package jquanta.common.charts;

import org.djunits.quantity.Energy;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;

import java.awt.*;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.*;

import static org.djunits.util.Constants.LIGHTSPEED;
import static org.djunits.util.Constants.PLANCK;

/// An electron that jumps between the levels of an atom. If it falls, a photon comes out. If a photon with exactly the right energy
/// comes by, the electron jumps up, and the photon is gone. The light has its real color.
///
/// ```
/// LevelAnimation atom = new LevelAnimation("Hydrogen");
/// atom.addLevel("2", new Energy(-3.40, Energy.Unit.eV));
/// atom.addLevel("3", new Energy(-1.51, Energy.Unit.eV));
/// atom.addJump("3", "2");
/// atom.show();
/// ```
///
/// The levels are drawn to scale. Below them, every photon that came out leaves a line in the spectrum. With [#setCloud], you also
/// see the cloud of the electron, and how it changes. If all jumps go up, no light comes out, so there is no spectrum.
///
/// Are two levels very close together, such as those of the cesium clock? Then only the difference counts: give the highest one
/// the energy 0.
public final class LevelAnimation {

    private static final double REST = 1.0;
    private static final double JUMP = 0.7;
    private static final double FLIGHT = 1.9;
    /// What the electron does if the next jump starts at another level: it disappears, and you see another atom.
    private static final double OTHER_ATOM = 0.8;
    private static final double SHORTEST = 380e-9;
    private static final double LONGEST = 750e-9;
    /// From this wavelength on, in meters, it is not infrared anymore, but microwaves, and then radio waves.
    private static final double MICROWAVES = 1e-3;
    private static final double RADIO_WAVES = 1;
    /// If all levels are within this energy, in eV, their energies are shown in µeV.
    private static final double VERY_CLOSE = 0.01;
    /// For light that people can't see.
    private static final Color INVISIBLE = new Color(0xA9B2C8);
    private static final Color ELECTRON = new Color(0x4C9DFF);
    private static final int LINE_HEIGHT = 21;

    private final String title;
    /// After [#show()], nothing changes anymore: the window may be reading it on the Swing thread.
    private boolean shown;
    private final Map<String, Double> levels = new LinkedHashMap<>();
    private final Map<String, Glow> clouds = new LinkedHashMap<>();
    private final List<Jump> jumps = new ArrayList<>();

    /// A new, empty animation. Nothing is shown until you call [#show()].
    ///
    /// @param title the title of the window
    public LevelAnimation(String title) {
        this.title = title;
    }

    /// Adds a level with this energy. It is not above zero, because the electron can't leave the atom.
    public void addLevel(String name, Energy energy) {
        notShownYet();
        if (!Double.isFinite(energy.si)) {
            throw new IllegalArgumentException("Level " + name + " can't have the energy " + energy
                    + ". Is there a division by 0 in your program?");
        }
        if (levels.containsValue(energy.si) && !Double.valueOf(energy.si).equals(levels.get(name))) {
            throw new IllegalArgumentException("There is already a level with the energy of level " + name + ".");
        }
        levels.put(name, energy.si);
    }

    /// Shows this cloud while the electron is on this level. The points are places where you could find the electron, with the
    /// nucleus at (0, 0, 0). Use many points, for example 100,000.
    public void setCloud(String level, List<Vector3.Col<Length>> points) {
        notShownYet();
        known(level);
        if (points.isEmpty()) {
            throw new IllegalArgumentException("The cloud of level " + level + " has no points.");
        }
        clouds.put(level, AtomAnimation.glow("the cloud of level " + level, points));
    }

    /// Lets the electron jump from one level to another. The jumps play in the order in which you add them, again and again.
    public void addJump(String from, String to) {
        notShownYet();
        known(from);
        known(to);
        if (from.equals(to)) {
            throw new IllegalArgumentException("A jump goes to another level, not from " + from + " to " + to + ".");
        }
        jumps.add(new Jump(from, to, levels.get(from) - levels.get(to)));
    }

    private void known(String level) {
        if (!levels.containsKey(level)) {
            throw new IllegalArgumentException("There is no level " + level + ". First call addLevel(\"" + level + "\", ...).");
        }
    }

    private void notShownYet() {
        if (shown) {
            throw new IllegalStateException("This animation is shown already, so it can't change anymore. "
                    + "Add everything before show().");
        }
    }

    /// Opens a window, and plays the jumps. When all windows are closed and your main method is done, the program stops.
    ///
    /// Add everything before this. After it, the animation doesn't change anymore, so a change is an
    /// [IllegalStateException].
    public void show() {
        Play play = play();
        shown = true;
        SwingUtilities.invokeLater(() -> {
            Stage stage = new Stage(play, 1);
            Windows.open(title, stage.inside(List.of()), 1200, 800);
            stage.play();
        });
    }

    /// Everything that the window plays.
    Play play() {
        if (jumps.isEmpty()) {
            throw new IllegalStateException("There is nothing to show yet. First add levels and jumps to the animation.");
        }
        return new Play();
    }

    /// From one level to another. The energy is what the atom loses, so it is below zero if the electron jumps up.
    record Jump(String from, String to, double energy) {

        boolean down() {
            return energy > 0;
        }

        /// The wavelength of the photon, in meters.
        double wavelength() {
            return PLANCK.si * LIGHTSPEED.si / Math.abs(energy);
        }

        Color color() {
            return visible() ? colorOf(wavelength()) : INVISIBLE;
        }

        boolean visible() {
            return wavelength() >= SHORTEST && wavelength() <= LONGEST;
        }

        String light() {
            if (wavelength() >= RADIO_WAVES) {
                return String.format(Locale.ENGLISH, "%.2f m, radio waves", wavelength());
            }
            if (wavelength() >= MICROWAVES) {
                return String.format(Locale.ENGLISH, "%.2f cm, microwaves", wavelength() * 100);
            }
            double nanometers = wavelength() * 1e9;
            String kind = visible() ? "" : wavelength() < SHORTEST ? ", ultraviolet" : ", infrared";
            return String.format(Locale.ENGLISH, "%.0f nm%s", nanometers, kind);
        }
    }

    /// The color of light with this wavelength, in meters, as well as a screen can show it. It uses the formulas of Wyman, Sloan and
    /// Shirley (2013) for how the eye sees color.
    static Color colorOf(double wavelength) {
        // At the edges of what you can see, the color stays the same, and only gets darker
        double real = wavelength * 1e9;
        double nm = Math.clamp(real, 412, 650);
        double bright = 0.35 + 0.65 * Math.min(1, Math.min((real - 380) / 45, (750 - real) / 65));
        double x = 1.056 * hill(nm, 599.8, 37.9, 31.0) + 0.362 * hill(nm, 442.0, 16.0, 26.7) - 0.065 * hill(nm, 501.1, 20.4, 26.2);
        double y = 0.821 * hill(nm, 568.8, 46.9, 40.5) + 0.286 * hill(nm, 530.9, 16.3, 31.1);
        double z = 1.217 * hill(nm, 437.0, 11.8, 36.0) + 0.681 * hill(nm, 459.0, 26.0, 13.8);
        double[] rgb = {3.2406 * x - 1.5372 * y - 0.4986 * z, -0.9689 * x + 1.8758 * y + 0.0415 * z,
                0.0557 * x - 0.2040 * y + 1.0570 * z};
        // A screen can't show pure colors, so a part can be below 0. Then it is left out
        double most = Math.max(rgb[0], Math.max(rgb[1], rgb[2]));
        int[] parts = new int[3];
        for (int i = 0; i < 3; i++) {
            parts[i] = (int) Math.round(255 * Math.clamp(bright, 0, 1) * Math.pow(Math.max(0, rgb[i] / most), 1 / 2.2));
        }
        return new Color(parts[0], parts[1], parts[2]);
    }

    private static double hill(double x, double top, double left, double right) {
        double part = (x - top) / (x < top ? left : right);
        return Math.exp(-0.5 * part * part);
    }

    /// One part of the story: a jump with the photon before or after it, or another atom.
    private record Scene(Jump jump, double start, double jumpStart, double lightStart, double end, boolean otherAtom) {

        /// 0 before the jump, and 1 after it.
        double jumped(double seconds) {
            double part = Math.clamp((seconds - jumpStart) / JUMP, 0, 1);
            return part * part * (3 - 2 * part);
        }
    }

    /// Plays all jumps, and starts again.
    final class Play implements Stage.Scene {

        private final List<Scene> scenes = new ArrayList<>();
        private final double round;
        private final double lowest;
        private final double highest;
        private final double cloudSize;
        private double seconds;

        private Play() {
            double time = 0;
            for (int i = 0; i < jumps.size(); i++) {
                Jump jump = jumps.get(i);
                String before = jumps.get((i + jumps.size() - 1) % jumps.size()).to;
                boolean otherAtom = !before.equals(jump.from);
                double start = time;
                time += (otherAtom ? OTHER_ATOM : 0) + REST;
                double jumpStart = jump.down() ? time : time + FLIGHT / 2;
                double lightStart = jump.down() ? time + JUMP / 2 : time;
                time = (jump.down() ? lightStart + FLIGHT : jumpStart + JUMP) + 0.3;
                scenes.add(new Scene(jump, start, jumpStart, lightStart, time, otherAtom));
            }
            round = time;
            lowest = levels.values().stream().mapToDouble(Double::doubleValue).min().orElse(0);
            highest = Math.max(0, levels.values().stream().mapToDouble(Double::doubleValue).max().orElse(0));
            cloudSize = clouds.values().stream().mapToDouble(cloud -> cloud.radius).max().orElse(1);
        }

        @Override
        public void restart() {
            seconds = 0;
        }

        @Override
        public void advance(double seconds) {
            this.seconds = seconds;
        }

        @Override
        public double end() {
            return Double.POSITIVE_INFINITY;
        }

        /// How long it takes to play all jumps once.
        double round() {
            return round;
        }

        private double now() {
            return seconds % round;
        }

        private Scene scene() {
            double now = now();
            return scenes.stream().filter(scene -> now < scene.end).findFirst().orElse(scenes.getLast());
        }

        /// The jumps of which the photon has left the atom.
        List<Jump> photons() {
            return scenes.stream()
                    .filter(scene -> scene.jump.down() && (seconds >= round || now() > scene.lightStart + 0.75 * FLIGHT))
                    .map(Scene::jump).distinct().toList();
        }

        @Override
        public void draw(Graphics2D g, int width, int height) {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            AtomAnimation.drawBackground(g, width, height);
            g.setColor(PlanetaryAnimation.TEXT);
            g.setFont(PlanetaryAnimation.font(Font.PLAIN, 26));
            g.drawString(title, PlanetaryAnimation.MARGIN, PlanetaryAnimation.MARGIN + 16);

            Scene scene = scene();
            boolean lightComesOut = jumps.stream().anyMatch(Jump::down);
            int bottom = height - (lightComesOut ? 150 : 50);
            double atomX = width * 0.6;
            double atomY = (60 + bottom) / 2.0;
            drawAtom(g, width, height, scene, atomX, atomY, 0.46 * (bottom - 60));
            drawLadder(g, scene, 100, (int) (width * 0.3), 110, bottom - 25);
            drawPhoton(g, width, scene, atomX, atomY);
            if (lightComesOut) {
                drawSpectrum(g, PlanetaryAnimation.MARGIN, width - PlanetaryAnimation.MARGIN, height - 95, 45);
            }
        }

        /// How well you see the electron: it fades if you go to another atom.
        private double visible(Scene scene) {
            return scene.otherAtom ? Math.clamp((now() - scene.start) / OTHER_ATOM, 0, 1) : 1;
        }

        private void drawAtom(Graphics2D g, int width, int height, Scene scene, double x, double y, double radius) {
            double jumped = scene.jumped(now());
            double visible = visible(scene);
            drawCloud(g, width, height, scene.jump.from, (1 - jumped) * visible, x, y, radius);
            drawCloud(g, width, height, scene.jump.to, jumped, x, y, radius);
            PlanetaryAnimation.drawBody(g, new Point2D.Double(x, y), clouds.isEmpty() ? 12 : 3, new Color(0xFF8A5C));
        }

        private void drawCloud(Graphics2D g, int width, int height, String level, double strength, double x, double y,
                double radius) {
            Glow cloud = clouds.get(level);
            if (cloud == null) {
                return;
            }
            double pixelsPerMeter = radius / cloudSize;
            double around = Math.toRadians(-60 + 12 * seconds);
            double above = Math.toRadians(16);
            cloud.draw(g, width, height, (pointX, pointY, pointZ, pixel) -> {
                double right = pointY * Math.cos(around) - pointX * Math.sin(around);
                double outward = pointX * Math.cos(around) + pointY * Math.sin(around);
                pixel[0] = x + right * pixelsPerMeter;
                pixel[1] = y - (pointZ * Math.cos(above) - outward * Math.sin(above)) * pixelsPerMeter;
                return true;
            }, ELECTRON, strength);
        }

        private void drawLadder(Graphics2D g, Scene scene, int left, int right, int top, int bottom) {
            double pixelsPerJoule = (bottom - top) / (highest - lowest);
            g.setFont(PlanetaryAnimation.font(Font.PLAIN, 15));
            FontMetrics metrics = g.getFontMetrics();
            List<Map.Entry<String, Double>> fromLow = levels.entrySet().stream().sorted(Map.Entry.comparingByValue()).toList();
            double lastText = Double.POSITIVE_INFINITY;
            for (Map.Entry<String, Double> level : fromLow) {
                double y = bottom - (level.getValue() - lowest) * pixelsPerJoule;
                boolean busy = level.getKey().equals(scene.jump.from) || level.getKey().equals(scene.jump.to);
                g.setColor(busy ? PlanetaryAnimation.TEXT : PlanetaryAnimation.SOFT_TEXT);
                g.setStroke(new BasicStroke(busy ? 2.4f : 1.4f));
                g.draw(new Line2D.Double(left, y, right, y));
                // High levels are close together. Then the text moves up, with a thin line to its level
                double text = Math.min(y, lastText - LINE_HEIGHT);
                lastText = text;
                g.setStroke(new BasicStroke(0.8f));
                g.draw(new Line2D.Double(left - 14, text, left, y));
                g.draw(new Line2D.Double(right, y, right + 14, text));
                g.drawString(level.getKey(), left - 20 - metrics.stringWidth(level.getKey()), (float) text + 5);
                g.drawString(energyText(level.getValue()), right + 18, (float) text + 5);
            }

            double jumped = scene.jumped(now());
            double from = bottom - (levels.get(scene.jump.from) - lowest) * pixelsPerJoule;
            double to = bottom - (levels.get(scene.jump.to) - lowest) * pixelsPerJoule;
            double middle = (left + right) / 2.0;
            if (jumped > 0) {
                g.setColor(PlanetaryAnimation.transparent(scene.jump.color(), 170));
                g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(middle, from, middle, from + jumped * (to - from)));
            }
            Composite before = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) visible(scene)));
            PlanetaryAnimation.drawBody(g, new Point2D.Double(middle, from + jumped * (to - from)), 9, ELECTRON);
            g.setComposite(before);
        }

        /// An energy in joule, in a unit in which you see the difference between the levels.
        String energyText(double energy) {
            double electronvolts = Energy.ofSi(energy).getInUnit(Energy.Unit.eV);
            boolean close = Energy.ofSi(highest - lowest).getInUnit(Energy.Unit.eV) < VERY_CLOSE;
            return close ? String.format(Locale.ENGLISH, "%.1f µeV", electronvolts * 1e6)
                    : String.format(Locale.ENGLISH, "%.2f eV", electronvolts);
        }

        /// A photon flies from the atom to the right, or from the left to the atom.
        private void drawPhoton(Graphics2D g, int width, Scene scene, double atomX, double atomY) {
            boolean down = scene.jump.down();
            double part = (now() - scene.lightStart) / (down ? FLIGHT : FLIGHT / 2 + JUMP / 2);
            if (part <= 0 || part >= 1) {
                return;
            }
            double length = 210;
            double head = down ? atomX + part * (width - atomX + length) : width + length - part * (width - atomX + length);
            Color color = scene.jump.color();
            // A longer wave is a longer wave on the screen as well, but invisible light would be much too long or too short
            double wave = 34 * Math.clamp(scene.jump.wavelength() / 550e-9, 0.4, 2.4);
            double pixelStep = 1.5;
            for (int glow = 0; glow < 3; glow++) {
                float thickness = new float[] {15, 7, 2.6f}[glow];
                int strength = new int[] {30, 70, 255}[glow];
                for (double at = 0; at < length; at += pixelStep) {
                    double x = down ? head - at : head - length + at;
                    double nextX = x - pixelStep;
                    if (nextX < atomX) {
                        continue;
                    }
                    double fade = Math.pow(Math.sin(Math.PI * at / length), 2);
                    double fadeAtAtom = Math.clamp((x - atomX) / 40, 0, 1);
                    g.setColor(PlanetaryAnimation.transparent(color, (int) (strength * Math.sqrt(fade) * fadeAtAtom)));
                    g.setStroke(new BasicStroke(thickness, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
                    double nextFade = Math.pow(Math.sin(Math.PI * (at + pixelStep) / length), 2);
                    g.draw(new Line2D.Double(x, atomY + 26 * fade * Math.sin(2 * Math.PI * (x - head) / wave), nextX,
                            atomY + 26 * nextFade * Math.sin(2 * Math.PI * (nextX - head) / wave)));
                }
            }
            g.setFont(PlanetaryAnimation.font(Font.PLAIN, 17));
            g.setColor(PlanetaryAnimation.mix(color, Color.WHITE, 0.7));
            String text = scene.jump.light();
            double textX = Math.clamp((down ? head - length / 2 : head - length / 2) - g.getFontMetrics().stringWidth(text) / 2.0,
                    atomX + 40, Math.max(atomX + 40, width - 20.0 - g.getFontMetrics().stringWidth(text)));
            g.drawString(text, (float) textX, (float) atomY - 52);
        }

        /// All colors that you can see, and a line for every photon that came out.
        private void drawSpectrum(Graphics2D g, int left, int right, int top, int height) {
            for (int x = left; x < right; x++) {
                Color color = colorOf(SHORTEST + (LONGEST - SHORTEST) * (x - left) / (right - left));
                g.setColor(PlanetaryAnimation.mix(color, new Color(0x070A14), 0.2));
                g.fillRect(x, top, 1, height);
            }
            g.setFont(PlanetaryAnimation.font(Font.PLAIN, 14));
            FontMetrics metrics = g.getFontMetrics();
            List<String> invisible = new ArrayList<>();
            for (Jump photon : photons()) {
                if (!photon.visible()) {
                    invisible.add(photon.light());
                    continue;
                }
                double x = left + (photon.wavelength() - SHORTEST) / (LONGEST - SHORTEST) * (right - left);
                for (int glow = 0; glow < 3; glow++) {
                    double half = new double[] {9, 4, 1.4}[glow];
                    g.setColor(PlanetaryAnimation.transparent(photon.color(), new int[] {45, 100, 255}[glow]));
                    g.fill(new Rectangle2D.Double(x - half, top, 2 * half, height));
                }
                g.setColor(PlanetaryAnimation.TEXT);
                g.drawString(photon.light(), (float) x - metrics.stringWidth(photon.light()) / 2f, top + height + 20);
            }
            g.setColor(PlanetaryAnimation.SOFT_TEXT);
            String text = "The light that came out" + (invisible.isEmpty() ? "" : ". You can't see " + String.join(" and ", invisible));
            g.drawString(text, left, top - 10);
        }
    }
}
