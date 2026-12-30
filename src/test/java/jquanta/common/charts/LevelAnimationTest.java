package jquanta.common.charts;

import jquanta.common.atoms.Hydrogen;
import org.djunits.quantity.Energy;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LevelAnimationTest {

    private static LevelAnimation hydrogen() {
        LevelAnimation hydrogen = new LevelAnimation("Hydrogen");
        for (int rung = 1; rung <= 4; rung++) {
            hydrogen.addLevel("" + rung, Hydrogen.energy(rung));
        }
        return hydrogen;
    }

    private static BufferedImage picture(LevelAnimation.Play play, double seconds) {
        BufferedImage picture = new BufferedImage(900, 600, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        play.advance(seconds);
        play.draw(g, 900, 600);
        g.dispose();
        return picture;
    }

    @Test
    void aJumpHasTheLightOfItsEnergy() {
        LevelAnimation.Jump red = new LevelAnimation.Jump("3", "2", Hydrogen.photon(3, 2).si);
        assertEquals(656.5e-9, red.wavelength(), 0.1e-9);
        assertTrue(red.down() && red.visible());
        assertEquals("656 nm", red.light());

        LevelAnimation.Jump up = new LevelAnimation.Jump("1", "2", -Hydrogen.photon(2, 1).si);
        assertFalse(up.down() || up.visible());
        assertEquals("122 nm, ultraviolet", up.light());
        assertEquals("1876 nm, infrared", new LevelAnimation.Jump("4", "3", Hydrogen.photon(4, 3).si).light());

        // Hydrogen in space sends out this one
        assertEquals("21.11 cm, microwaves", new LevelAnimation.Jump("up", "down", 9.4117e-25).light());
        assertEquals("3.00 m, radio waves", new LevelAnimation.Jump("up", "down", 6.62607e-26).light());
    }

    @Test
    void lightHasItsRealColor() {
        Color red = LevelAnimation.colorOf(656e-9);
        assertTrue(red.getRed() > 240 && red.getGreen() < 60 && red.getBlue() < 60, red.toString());
        Color green = LevelAnimation.colorOf(530e-9);
        assertTrue(green.getGreen() > 240 && green.getBlue() < 100, green.toString());
        Color violet = LevelAnimation.colorOf(425e-9);
        assertTrue(violet.getBlue() > 240 && violet.getRed() > violet.getGreen(), violet.toString());
        assertTrue(LevelAnimation.colorOf(740e-9).getRed() < red.getRed());
    }

    @Test
    void aFallLeavesALineInTheSpectrumAndAJumpUpDoesNot() {
        LevelAnimation hydrogen = hydrogen();
        hydrogen.addJump("2", "3");
        hydrogen.addJump("3", "2");
        LevelAnimation.Play play = hydrogen.play();

        assertEquals(List.of(), play.photons());
        play.advance(play.round() - 0.01);
        assertEquals(1, play.photons().size());
        assertEquals("3", play.photons().getFirst().from());
        play.advance(play.round() + 0.01);
        assertEquals(1, play.photons().size());
        play.restart();
        assertEquals(List.of(), play.photons());

        int x = PlanetaryAnimation.MARGIN + (int) ((656.5 - 380) / 370 * (900 - 2 * PlanetaryAnimation.MARGIN));
        Color line = new Color(picture(play, play.round() - 0.01).getRGB(x, 600 - 75));
        assertTrue(line.getRed() > 200, line.toString());
        assertTrue(new Color(picture(play, 0.1).getRGB(x, 600 - 75)).getRed() < 100);
    }

    @Test
    void everyMomentCanBeDrawn() {
        LevelAnimation hydrogen = hydrogen();
        for (int rung = 1; rung <= 4; rung++) {
            hydrogen.setCloud("" + rung, Hydrogen.cloud(rung, rung == 1 ? 0 : 1, 5_000, rung));
        }
        hydrogen.addJump("4", "2");
        hydrogen.addJump("3", "1");
        hydrogen.addJump("1", "4");
        LevelAnimation.Play play = hydrogen.play();
        for (double seconds = 0; seconds < play.round() + 1; seconds += 0.4) {
            assertNotNull(picture(play, seconds));
        }
    }

    @Test
    void mistakesAreExplained() {
        LevelAnimation hydrogen = hydrogen();
        assertThrows(IllegalStateException.class, hydrogen::play);
        assertThrows(IllegalArgumentException.class, () -> hydrogen.addJump("2", "2"));
        assertThrows(IllegalArgumentException.class, () -> hydrogen.addJump("2", "9"));
        assertThrows(IllegalArgumentException.class, () -> hydrogen.addLevel("Two", Hydrogen.energy(2)));
        assertThrows(IllegalArgumentException.class, () -> hydrogen.addLevel("5", Energy.ofSi(Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> hydrogen.setCloud("1", List.of()));
        assertThrows(IllegalArgumentException.class, () -> hydrogen.setCloud("9", Hydrogen.cloud(1, 0, 10, 1)));
    }
}
