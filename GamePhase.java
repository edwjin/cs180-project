import java.util.List;

/**
 * GamePhase class
 * A tiny class that determines the state of the game via a static evaluate
 * method. The Phase enum has three values: PLAYING, WON, and LOST.
 *
 * @author Edward Jin
 * @version December 2026
 */

class GamePhase {

    // The three possible states of the game.
    enum Phase {
        PLAYING, WON, LOST
    }

    /*
     * Evaluates the game state: WON when the enemy is dead, LOST when the
     * player's health is 0 or below, otherwise PLAYING. Enemy death takes
     * priority over player death.
     */
    public static Phase evaluate(Player player, Enemy enemy) {
        if (!enemy.isAlive()) {
            return Phase.WON;
        }
        if (player.getHealth() <= 0) {
            return Phase.LOST;
        }
        return Phase.PLAYING;
    }

    // Group overload: one kill never clears a table; every body must be down.
    // As in the singleton API, a simultaneous House/player wipe is a win.
    public static Phase evaluate(Player player, List<Enemy> enemies) {
        boolean allDead = true;
        for (Enemy enemy : enemies) {
            if (enemy.isAlive()) {
                allDead = false;
                break;
            }
        }
        if (allDead) {
            return Phase.WON;
        }
        if (player.getHealth() <= 0) {
            return Phase.LOST;
        }
        return Phase.PLAYING;
    }
}
