import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * PathfindTest class
 * Behavior tests for the click-to-move BFS (Dec 13): shortest paths over
 * walkable tiles, around tables and voids, respecting the blocked enemy
 * cell, with the step list excluding the start and including the goal, and
 * an empty list when the goal is unreachable. All tests run window-free:
 * they only touch Pathfind and Board, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class PathfindTest {

    private static Board openBoard() {
        char[][] layout = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                layout[row][col] = '.';
            }
        }
        return new Board(layout);
    }

    @Test
    void straightLinePathLengthAndEndpoints() {
        Board board = openBoard();
        List<int[]> path = Pathfind.shortestPath(board, 5, 3, 1, 3, -1, -1);
        assertEquals(4, path.size()); // four steps up
        assertEquals(4, path.get(0)[0]); // start (5,3) is excluded
        assertEquals(1, path.get(3)[0]); // goal (1,3) is included
        assertEquals(3, path.get(3)[1]);
    }

    @Test
    void startEqualsGoalIsEmpty() {
        Board board = openBoard();
        assertTrue(Pathfind.shortestPath(board, 3, 3, 3, 3, -1, -1).isEmpty());
    }

    @Test
    void pathRoutesAroundATable() {
        Board board = openBoard();
        board.setTile(2, 1, Board.TileType.TABLE); // wall off the direct line
        board.setTile(2, 2, Board.TileType.TABLE);
        board.setTile(2, 3, Board.TileType.TABLE);
        List<int[]> path = Pathfind.shortestPath(board, 3, 2, 1, 2, -1, -1);
        // The 3-wide table wall forces a detour out to column 0 (or 4) and
        // back: 2 direct + 4 around = 6 steps.
        assertEquals(6, path.size());
        for (int[] step : path) {
            assertTrue(board.isWalkable(step[0], step[1]));
        }
    }

    @Test
    void voidCellsAreNotWalkedThrough() {
        Board board = openBoard();
        board.setTile(2, 2, Board.TileType.VOID);
        List<int[]> path = Pathfind.shortestPath(board, 3, 2, 1, 2, -1, -1);
        assertEquals(4, path.size()); // detour around the void
        for (int[] step : path) {
            assertTrue(board.isWalkable(step[0], step[1]));
        }
    }

    @Test
    void blockedCellIsAvoidedAndUnwalkableGoalIsEmpty() {
        Board board = openBoard();
        // The enemy's tile is the goal: unreachable as a destination.
        assertTrue(Pathfind.shortestPath(board, 3, 3, 2, 3, 2, 3).isEmpty());
        // The enemy's tile en route is routed around.
        List<int[]> path = Pathfind.shortestPath(board, 3, 3, 1, 3, 2, 3);
        assertEquals(4, path.size()); // up the side instead of through (2,3)
        for (int[] step : path) {
            assertTrue(!(step[0] == 2 && step[1] == 3));
        }
    }

    @Test
    void fullyBoxedGoalIsEmpty() {
        Board board = openBoard();
        board.setTile(0, 1, Board.TileType.TABLE);
        board.setTile(1, 0, Board.TileType.TABLE);
        assertTrue(Pathfind.shortestPath(board, 3, 3, 0, 0, -1, -1).isEmpty());
    }
}
