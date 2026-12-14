import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * EnemyTileBlockTest class
 * Pins the player-side guard against walking onto the enemy's tile: a move
 * whose destination is the enemy's current cell does not happen, costs no
 * action points, and still updates the facing (the same contract as a move
 * blocked by a table). All tests run window-free: only Player, Enemy, and
 * Board are used, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class EnemyTileBlockTest {

    // Stepping toward an adjacent enemy (directly below the player) leaves the
    // player in place with the action points unchanged; the facing still turns
    // toward the blocked tile.
    @Test
    void steppingTowardAdjacentEnemyLeavesPlayerInPlaceWithApUnchanged() {
        Board board = new Board();
        Player player = new Player();
        // Player spawns at (5, 3); put the Bouncer on the tile directly below.
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 6, 3);

        assertEquals(5, player.getRow());
        assertEquals(3, player.getCol());
        assertEquals(Player.MAX_ACTION_POINTS, player.getActionPoints());

        player.move(board, 1, 0, enemy);

        // The move did not happen.
        assertEquals(5, player.getRow());
        assertEquals(3, player.getCol());
        // No action point was spent.
        assertEquals(Player.MAX_ACTION_POINTS, player.getActionPoints());
        // The facing still updates to the direction pressed.
        assertEquals(Player.Facing.DOWN, player.getFacing());
    }

    // The enemy's tile blocks the same way a table does: a step toward an
    // adjacent enemy (directly to the player's right) is refused, and a step
    // away from the enemy still works normally and costs one action point.
    @Test
    void enemyTileBlocksLikeTableAndStepAwayStillMoves() {
        Board board = new Board();
        Player player = new Player();
        // Player spawns at (5, 3); put the Slinger on the tile directly right.
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 5, 4);

        // Blocked: stepping right onto the enemy's tile does nothing.
        player.move(board, 0, 1, enemy);
        assertEquals(5, player.getRow());
        assertEquals(3, player.getCol());
        assertEquals(Player.MAX_ACTION_POINTS, player.getActionPoints());
        assertEquals(Player.Facing.RIGHT, player.getFacing());

        // Not blocked: stepping left is still a normal, walkable move.
        player.move(board, 0, -1, enemy);
        assertEquals(5, player.getRow());
        assertEquals(2, player.getCol());
        assertEquals(Player.MAX_ACTION_POINTS - 1, player.getActionPoints());
        assertEquals(Player.Facing.LEFT, player.getFacing());
    }
}
