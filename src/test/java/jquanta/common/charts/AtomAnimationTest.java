package jquanta.common.charts;

import jquanta.common.atoms.Crystal;
import jquanta.common.atoms.Hydrogen;
import org.djunits.quantity.Angle;
import org.djunits.quantity.Duration;
import org.djunits.quantity.Length;
import org.djunits.vecmat.d3.Vector3;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.*;

import static org.junit.jupiter.api.Assertions.*;

class AtomAnimationTest {

    private static Length pm(double number) {
        return new Length(number, Length.Unit.pm);
    }

    private static Vector3.Col<Length> at(double x, double y, double z) {
        return Vector3.Col.of(pm(x), pm(y), pm(z));
    }

    private static BufferedImage picture(Stage.Scene scene, double seconds) {
        BufferedImage picture = new BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        scene.advance(seconds);
        scene.draw(g, 600, 400);
        g.dispose();
        return picture;
    }

    @Test
    void aBallIsInTheMiddleAndHasItsColor() {
        AtomAnimation one = new AtomAnimation("One");
        one.setKind("Red", pm(100), Color.RED);
        one.addAtom("Red", at(5, 6, 7));

        Color middle = new Color(picture(one.flight(), 100).getRGB(300, 200));

        assertTrue(middle.getRed() > 120 && middle.getRed() > 2 * middle.getBlue(), middle.toString());
    }

    @Test
    void whatIsInFrontHidesWhatIsBehind() {
        AtomAnimation two = new AtomAnimation("Two");
        two.setKind("Red", pm(100), Color.RED);
        two.setKind("Green", pm(100), Color.GREEN);
        two.addAtom("Red", at(300, 0, 0));
        two.addAtom("Green", at(-300, 0, 0));
        two.lookFrom(Angle.ofSi(0), Angle.ofSi(0));
        two.turnCamera(Angle.ofSi(0));

        Color middle = new Color(picture(two.flight(), 100).getRGB(300, 200));
        assertTrue(middle.getRed() > middle.getGreen());

        two.drag(-450, 0);
        middle = new Color(picture(two.flight(), 100).getRGB(300, 200));
        assertTrue(middle.getGreen() > middle.getRed());
    }

    @Test
    void theCameraFliesOut() {
        AtomAnimation salt = new AtomAnimation("Salt");
        salt.addCrystal(Crystal.salt(), 3, 3, 3);
        salt.setFlyingTime(Duration.ofSi(10));
        AtomAnimation.Flight flight = salt.flight();

        double start = flight.cameraDistance();
        flight.advance(5);
        double halfway = flight.cameraDistance();
        flight.advance(10);
        double outside = flight.cameraDistance();
        flight.advance(20);

        assertTrue(start < halfway && halfway < outside);
        assertEquals(7, outside / start, 1e-9);
        assertEquals(outside, flight.cameraDistance());
        flight.restart();
        assertEquals(start, flight.cameraDistance());
        salt.zoom(2);
        assertEquals(start / 2, flight.cameraDistance(), 1e-20);
    }

    @Test
    void bondsAreBetweenNeighborsOnly() {
        AtomAnimation water = new AtomAnimation("Water");
        water.setKind("Oxygen", pm(62), Color.RED);
        water.setKind("Hydrogen", pm(36), Color.WHITE);
        water.addAtom("Oxygen", at(0, 0, 0));
        water.addAtom("Hydrogen", at(76, 59, 0));
        water.addAtom("Hydrogen", at(-76, 59, 0));
        water.addBonds("Oxygen", "Hydrogen", pm(110));
        assertEquals(2, water.findBonds().size());
        water.addBonds("Hydrogen", "Hydrogen", pm(160));
        assertEquals(3, water.findBonds().size());

        AtomAnimation ice = new AtomAnimation("Ice");
        ice.addCrystal(Crystal.ice(), 2, 2, 2);
        ice.addBonds("Oxygen", "Hydrogen", pm(110));
        assertEquals(2 * 8 * 8, ice.findBonds().size());
        assertNotNull(picture(ice.flight(), 3));
    }

    @Test
    void aCloudGlows() {
        AtomAnimation hydrogen = new AtomAnimation("Hydrogen");
        hydrogen.addCloud("The electron", Hydrogen.cloud(1, 0, 50_000, 1), Color.BLUE);

        BufferedImage picture = picture(hydrogen.flight(), 100);

        assertTrue(new Color(picture.getRGB(300, 200)).getBlue() > 200);
        assertTrue(new Color(picture.getRGB(20, 200)).getBlue() < 80);
    }

    @Test
    void mistakesAreExplained() {
        AtomAnimation animation = new AtomAnimation("Mistakes");
        assertThrows(IllegalStateException.class, animation::flight);
        assertThrows(IllegalArgumentException.class, () -> animation.addAtom("Gold", at(0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> animation.setKind("Gold", pm(0), Color.YELLOW));
        animation.setKind("Gold", pm(144), Color.YELLOW);
        assertThrows(IllegalArgumentException.class, () -> animation.addAtom("Gold", at(Double.NaN, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> animation.addCloud("Empty", List.of(), Color.BLUE));
        assertThrows(IllegalArgumentException.class, () -> animation.addBonds("Gold", "Gold", pm(-1)));
        assertThrows(IllegalArgumentException.class, () -> animation.setFlyingTime(Duration.ofSi(0)));
        animation.addAtom("Gold", at(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> animation.repeat(pm(400), pm(400), pm(400), 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> animation.repeat(pm(0), pm(400), pm(400), 2, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> animation.repeat(pm(400), pm(400), pm(400), 100, 100, 100));
        assertThrows(IllegalStateException.class, () -> animation.addCrystal(Crystal.salt(), 1, 1, 1));
    }

    @Test
    void theMouseTurnsThePicture() {
        AtomAnimation salt = new AtomAnimation("Salt");
        salt.addCrystal(Crystal.salt(), 1, 1, 1);
        AtomAnimation.Flight flight = salt.flight();
        Stage stage = new Stage(flight, 1);
        JPanel inside = salt.inside(stage);
        BufferedImage before = picture(flight, 100);

        for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED}) {
            stage.dispatchEvent(new MouseEvent(stage, id, 0, MouseEvent.BUTTON1_DOWN_MASK, id == MouseEvent.MOUSE_PRESSED ? 10 : 90,
                    10, 1, false, MouseEvent.BUTTON1));
        }

        JPanel buttons = (JPanel) ((BorderLayout) inside.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
        assertEquals(5, buttons.getComponentCount());
        BufferedImage after = picture(flight, 100);
        boolean changed = false;
        for (int x = 0; x < 600; x++) {
            changed |= before.getRGB(x, 200) != after.getRGB(x, 200);
        }
        assertTrue(changed);
    }
}
