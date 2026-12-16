/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * PlayerTest class
 * Behavior tests for the player's health and coin counters and the
 * coin-pickup behavior at the end of a move. All tests run window-free:
 * they only use Player and Board, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class PlayerTest {

    // A brand-new player has full health, no coins, and a full pool of AP.
    @Test
    void newPlayerStartsWithFullHealthNoCoinsAndFullActionPoints() {
        Player player = new Player();

        assertEquals(20, player.getHealth());
        assertEquals(0, player.getCoins());
        assertEquals(Player.MAX_ACTION_POINTS, player.getActionPoints());
    }

    // The health preset/max is 20.
    @Test
    void maxHealthIsTwenty() {
        assertEquals(20, Player.MAX_HEALTH);
    }

    // takeDamage reduces the player's health by the given amount.
    @Test
    void takeDamageReducesHealth() {
        Player player = new Player();

        player.takeDamage(5);

        assertEquals(15, player.getHealth());
    }

    // Health never goes below 0, no matter how large the damage.
    @Test
    void takeDamageClampsHealthAtZero() {
        Player player = new Player();

        player.takeDamage(100);

        assertEquals(0, player.getHealth());
    }

    // Stepping onto a coin collects it: the counter goes up and the
    // tile becomes floor.
    @Test
    void walkingOntoACoinCollectsItAndTurnsTileToFloor() {
        Board board = new Board();
        Player player = new Player();

        // Place a coin directly below the player's starting cell (5, 3).
        board.setTile(6, 3, Board.TileType.COIN);

        player.move(board, 1, 0);

        assertEquals(1, player.getCoins());
        assertEquals(Board.TileType.FLOOR, board.getTile(6, 3));
    }

    // Walking onto a normal floor tile does not collect any coins.
    @Test
    void walkingOnFloorDoesNotCollectCoins() {
        Board board = new Board();
        Player player = new Player();

        // (6, 3) is plain floor in the default layout.
        assertEquals(Board.TileType.FLOOR, board.getTile(6, 3));

        player.move(board, 1, 0);

        assertEquals(0, player.getCoins());
    }

    // Each coin stepped on increments the currency counter independently.
    @Test
    void collectingTwoCoinsIncrementsCounterTwice() {
        Board board = new Board();
        Player player = new Player();

        // Two adjacent coins reachable in consecutive moves from (5, 3).
        board.setTile(6, 3, Board.TileType.COIN);
        board.setTile(6, 2, Board.TileType.COIN);

        player.move(board, 1, 0);  // step onto (6, 3)
        player.move(board, 0, -1); // step onto (6, 2)

        assertEquals(2, player.getCoins());
        assertEquals(Board.TileType.FLOOR, board.getTile(6, 3));
        assertEquals(Board.TileType.FLOOR, board.getTile(6, 2));
    }

    // --- Post-clear free walk (Dec 14) ---

    // moveFree walks with zero AP and spends nothing; coins still collect.
    @Test
    void moveFreeIgnoresActionPoints() {
        Board board = new Board();
        Player player = new Player(5, 3);
        while (player.getActionPoints() > 0) {
            player.move(board, 0, -1); // drain to 0 AP
        }
        assertEquals(0, player.getActionPoints());

        player.moveFree(board, 0, 1, null);

        // The drain walked left to the edge: (5,3) -> (5,0); the free step
        // right lands on (5,1).
        assertEquals(5, player.getRow());
        assertEquals(1, player.getCol());
        assertEquals(0, player.getActionPoints()); // nothing spent
    }

    // A dead enemy does not block its tile (Dec 14 playtest: the champion's
    // invisible corpse at (1,3) walled off the corridor to the stairs).
    @Test
    void deadEnemyTileIsWalkable() {
        Board board = new Board();
        Player player = new Player(3, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 2, 3);
        enemy.takeDamage(enemy.getHealth());

        player.move(board, -1, 0, enemy);

        assertEquals(2, player.getRow());
        assertEquals(3, player.getCol());
    }

    // --- Free-cycle query (Dec 14 auto-end guard) ---

    @Test
    void freeCycleTracksPerkAndUse() {
        Player player = new Player();
        assertFalse(player.hasFreeCycleLeft());
        player.applyPerk(Perk.CHEAP_CYCLE);
        assertTrue(player.hasFreeCycleLeft());
    }
}
