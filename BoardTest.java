import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * BoardTest class
 * Behavior tests for the board pieces added with the Dec 13 endless run:
 * the STAIRS descent tile ('>' in layouts, walkable) and the clear-time
 * coin sweep (leftover chips vanish when the champion falls - grabbing them
 * is a mid-fight risk decision, never a free cleanup phase). All tests run
 * window-free: they only touch Board, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class BoardTest {

    @Test
    void stairsCharParsesToStairsTile() {
        char[][] layout = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                layout[row][col] = '.';
            }
        }
        layout[0][3] = '>';
        Board board = new Board(layout);
        assertEquals(Board.TileType.STAIRS, board.getTile(0, 3));
    }

    @Test
    void stairsAreWalkable() {
        char[][] layout = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                layout[row][col] = '.';
            }
        }
        layout[0][3] = '>';
        Board board = new Board(layout);
        assertTrue(board.isWalkable(0, 3));
    }

    @Test
    void voidCharParsesAndIsNotWalkable() {
        char[][] layout = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                layout[row][col] = '.';
            }
        }
        layout[2][2] = '#';
        Board board = new Board(layout);
        assertEquals(Board.TileType.VOID, board.getTile(2, 2));
        org.junit.jupiter.api.Assertions.assertFalse(board.isWalkable(2, 2));
    }

    @Test
    void sweepCoinsRemovesOnlyCoins() {
        Board board = new Board(StagePlan.layoutFor(1)); // coins at (0,2), (6,2), (6,4)
        board.sweepCoins();
        assertEquals(Board.TileType.FLOOR, board.getTile(0, 2));
        assertEquals(Board.TileType.FLOOR, board.getTile(6, 2));
        assertEquals(Board.TileType.FLOOR, board.getTile(6, 4));
        // Tables and spikes are untouched.
        assertEquals(Board.TileType.TABLE, board.getTile(2, 1));
        assertEquals(Board.TileType.SPIKE, board.getTile(2, 3));
    }
}
