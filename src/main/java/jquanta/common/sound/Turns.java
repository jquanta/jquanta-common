package jquanta.common.sound;

import java.util.ArrayDeque;
import java.util.Deque;

/// Lets the windows of a program play one after the other, and never at the same time.
final class Turns {

    private static final Deque<Turn> WAITING = new ArrayDeque<>();
    private static Turn playing;
    private static Thread player;

    private Turns() {
    }

    /// The music of one window, that plays now or later.
    static final class Turn {
        private final SimpleSound sound;
        private volatile boolean over;

        private Turn(SimpleSound sound) {
            this.sound = sound;
        }

        /// Where the music is, or -1 if it doesn't play.
        double beat() {
            return sound.isPlaying() ? sound.beat() : -1;
        }

        private void play() {
            if (!over) {
                sound.start();
            }
            try {
                // Somebody can call stop while the sound starts
                while (!over && sound.isPlaying() && !Speakers.areOff()) {
                    Thread.sleep(5);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (over || Speakers.areOff()) {
                sound.stop();
            }
        }

        /// Stops the music now. If it waits for its turn, it never starts.
        void stop() {
            synchronized (Turns.class) {
                over = true;
                WAITING.remove(this);
            }
            sound.stop();
        }
    }

    /// Plays this when all the others are done.
    static synchronized Turn next(SimpleSound sound) {
        Turn turn = new Turn(sound);
        WAITING.add(turn);
        wakeUp();
        return turn;
    }

    /// Plays this now. The others stop, also those that still wait.
    static Turn now(SimpleSound sound) {
        Turn before;
        synchronized (Turns.class) {
            WAITING.clear();
            before = playing;
        }
        if (before != null) {
            before.stop();
        }
        return next(sound);
    }

    private static void wakeUp() {
        if (player == null) {
            // Not a daemon: Java waits until all the music is over
            player = Thread.ofPlatform().daemon(false).name("jquanta-turns").start(Turns::playAll);
        }
    }

    private static void playAll() {
        while (true) {
            Turn turn;
            synchronized (Turns.class) {
                playing = WAITING.poll();
                if (playing == null) {
                    player = null;
                    return;
                }
                turn = playing;
            }
            turn.play();
        }
    }
}
