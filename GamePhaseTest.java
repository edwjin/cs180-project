import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * GamePhaseTest class
 * Behavior tests for GamePhase.evaluate, the static method that determines the
 * state of the game from a player and an enemy: WON when the enemy is dead,
 * LOST when the player's health is zero or below, otherwise PLAYING. Enemy
 * death takes priority over player death, so a simultaneously dead enemy and
 * dead player evaluates to WON. All tests run window-free: they only use
 * GamePhase, Player, and Enemy, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class GamePhaseTest {

    // --- PLAYING: both sides alive ---

    // Fresh player and fresh enemy: the game is still in progress.
    @Test
    void freshPlayerAndEnemyArePlaying() {
        Player player = new Player();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        assertEquals(GamePhase.Phase.PLAYING, GamePhase.evaluate(player, enemy));
    }

    // Both sides have taken damage but neither is dead: still playing.
    @Test
    void bothDamagedButAliveIsPlaying() {
        Player player = new Player();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        player.takeDamage(10);
        enemy.takeDamage(20);

        assertEquals(GamePhase.Phase.PLAYING, GamePhase.evaluate(player, enemy));
    }

    // --- WON: the enemy is dead ---

    // A dead enemy with a healthy player: the stage is cleared.
    @Test
    void deadEnemyWithHealthyPlayerIsWon() {
        Player player = new Player();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        enemy.takeDamage(30); // Bouncer starts at 30 HP; now dead

        assertEquals(GamePhase.Phase.WON, GamePhase.evaluate(player, enemy));
    }

    // Enemy death takes priority: a dead enemy and a dead player both at once
    // evaluate to WON.
    @Test
    void deadEnemyAndDeadPlayerIsWon() {
        Player player = new Player();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        enemy.takeDamage(30);
        player.takeDamage(20); // player at 0 HP

        assertEquals(GamePhase.Phase.WON, GamePhase.evaluate(player, enemy));
    }

    // --- LOST: the player is dead, the enemy alive ---

    // A player at 0 HP with a living enemy: the run is over.
    @Test
    void deadPlayerWithAliveEnemyIsLost() {
        Player player = new Player();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        player.takeDamage(20); // player starts at 20 HP; now dead

        assertEquals(GamePhase.Phase.LOST, GamePhase.evaluate(player, enemy));
    }
}
