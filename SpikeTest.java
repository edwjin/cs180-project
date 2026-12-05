/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * SpikeTest class
 * Behavior tests for spike-tile damage: entering a spike deals 3 damage, the
 * spike tile remains a spike after damaging, stepping off and back on damages
 * again, entering a spike still costs 1 action point, and spike damage respects
 * the health clamp at 0. All tests run window-free: they only use Player and
 * Board, never GamePanel or any Swing component. Spikes are placed with
 * Board.setTile next to the player's starting cell because the default layout's
 * spikes are not adjacent to it.
 *
 * @author Edward Jin
 * @version December 2026
 */
class SpikeTest {

    // Stepping onto a spike deals three damage.
    @Test
    void walkingOntoASpikeDealsThreeDamage() {
        Board board = new Board();
        Player player = new Player();

        board.setTile(6, 3, Board.TileType.SPIKE);

        player.move(board, 1, 0);

        assertEquals(17, player.getHealth());
    }

    // A spike tile is not removed when it damages the player: it remains a spike.
    @Test
    void spikeTileRemainsASpikeAfterDamaging() {
        Board board = new Board();
        Player player = new Player();

        board.setTile(6, 3, Board.TileType.SPIKE);

        player.move(board, 1, 0);

        assertEquals(Board.TileType.SPIKE, board.getTile(6, 3));
    }

    // Stepping off a spike and back on deals damage again.
    @Test
    void steppingOffAndOnASpikeDamagesAgain() {
        Board board = new Board();
        Player player = new Player();

        board.setTile(6, 3, Board.TileType.SPIKE);

        player.move(board, 1, 0);   // onto spike: 20 -> 17
        player.move(board, -1, 0);  // back to (5, 3): no change
        player.move(board, 1, 0);   // onto spike again: 17 -> 14

        assertEquals(14, player.getHealth());
    }

    // Entering a spike tile still costs one action point.
    @Test
    void walkingOntoASpikeCostsOneActionPoint() {
        Board board = new Board();
        Player player = new Player();

        board.setTile(6, 3, Board.TileType.SPIKE);

        player.move(board, 1, 0);

        assertEquals(Player.MAX_ACTION_POINTS - 1, player.getActionPoints());
    }

    // Spike damage cannot push health below 0.
    @Test
    void spikeDamageClampsHealthAtZero() {
        Board board = new Board();
        Player player = new Player();

        // Pre-damage the player so a single spike step would overshoot 0.
        player.takeDamage(Player.MAX_HEALTH - 2);
        assertEquals(2, player.getHealth());

        board.setTile(6, 3, Board.TileType.SPIKE);

        player.move(board, 1, 0);

        assertEquals(0, player.getHealth());
    }

    // Walking onto a plain floor tile does not deal any damage.
    @Test
    void walkingOnFloorDoesNotDealDamage() {
        Board board = new Board();
        Player player = new Player();

        // (6, 3) is plain floor in the default layout.
        assertEquals(Board.TileType.FLOOR, board.getTile(6, 3));

        player.move(board, 1, 0);

        assertEquals(20, player.getHealth());
    }
}
