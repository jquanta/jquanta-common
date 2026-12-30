package jquanta.common.examples;

import jquanta.common.atoms.Hydrogen;
import jquanta.common.charts.LevelAnimation;

/**
 * The electron of hydrogen falls to rung 2, and every fall gives light of its own color. Run it to see what LevelAnimation can do.
 */
public class ElectronExample {

    public static void main(String[] args) {
        create().show();
    }

    /** The animation, before it is shown. The tests use it too. */
    public static LevelAnimation create() {
        LevelAnimation hydrogen = new LevelAnimation("Hydrogen");
        for (int rung = 2; rung <= 5; rung++) {
            hydrogen.addLevel("" + rung, Hydrogen.energy(rung));
            hydrogen.setCloud("" + rung, Hydrogen.cloud(rung, rung == 2 ? 1 : 2, 200_000, rung));
        }
        hydrogen.addJump("3", "2");
        hydrogen.addJump("2", "4");
        hydrogen.addJump("4", "2");
        hydrogen.addJump("5", "2");
        return hydrogen;
    }
}
