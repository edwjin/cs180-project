/*
 * NEW TEST FILE — tile highlight zone geometry (CardEffects.affectedTiles).
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * ZoneTest class
 * Behavior tests for CardEffects.affectedTiles, the window-free zone geometry
 * the renderer uses to highlight the tiles a selected hand card can affect.
 * Per suit: Spades and Diamonds cover the four orthogonally adjacent tiles
 * around the player (clipped at board edges), Clubs cover the player's whole
 * row and column out to the edges excluding the player's own tile, and Hearts
 * cover only the player's own tile. Affects no game state and never opens a
 * window: it uses only CardEffects, Player, and Board.
 *
 * @author Edward Jin
 * @version December 2026
 */
class ZoneTest {

    // Renders a {row, col} pair to a comparable "r,c" key.
    private static String key(int[] tile) {
        return tile[0] + "," + tile[1];
    }

    // Maps every returned tile to its key so order does not matter in assertions.
    private static List<String> keys(List<int[]> tiles) {
        List<String> out = new ArrayList<>();
        for (int[] t : tiles) {
            out.add(key(t));
        }
        return out;
    }

    // Asserts the returned tiles are exactly the expected {row, col} pairs,
    // independent of order.
    private static void assertSameSet(List<int[]> actual, int[][] expected) {
        List<String> actualKeys = keys(actual);
        assertEquals(expected.length, actualKeys.size(),
                "size mismatch: " + actualKeys);
        for (int[] e : expected) {
            assertTrue(actualKeys.contains(key(e)),
                    "missing tile " + key(e) + " in " + actualKeys);
        }
    }

    // --- Spades: orthogonally adjacent, clipped at edges ---

    // A spade at a center tile highlights all four orthogonal neighbors.
    @Test
    void spadesAtCenterReturnsFourNeighbors() {
        Board board = new Board();
        Player player = new Player(3, 3); // interior: every neighbor is on the board

        List<int[]> zone = CardEffects.affectedTiles(
                new Card(Card.Suit.SPADES, 5), player, board);

        assertSameSet(zone, new int[][] {{2, 3}, {4, 3}, {3, 2}, {3, 4}});
    }

    // A spade in a corner clips to the two in-bounds neighbors.
    @Test
    void spadesInCornerReturnsTwoClippedNeighbors() {
        Board board = new Board();
        Player player = new Player(0, 0); // top-left corner: up and left fall off the board

        List<int[]> zone = CardEffects.affectedTiles(
                new Card(Card.Suit.SPADES, 5), player, board);

        assertSameSet(zone, new int[][] {{1, 0}, {0, 1}});
    }

    // --- Clubs: full row and column, excluding the player's own tile ---

    // A club highlights its entire row and column to the edges: 6 + 6 = 12 tiles.
    @Test
    void clubsReturnsTwelveLaneTilesExcludingSelf() {
        Board board = new Board();
        Player player = new Player(3, 3);

        List<int[]> zone = CardEffects.affectedTiles(
                new Card(Card.Suit.CLUBS, 5), player, board);

        // Center of a 7x7 board: 6 other columns in the row + 6 other rows in the column.
        assertEquals(12, zone.size(), "expected the 12 lane tiles");

        List<String> actualKeys = keys(zone);
        // Whole row 3 except the player's own (3, 3).
        for (int c = 0; c < Board.SIZE; c++) {
            String tileKey = "3," + c;
            if (c == 3) {
                assertTrue(!actualKeys.contains(tileKey),
                        "lane must exclude the player's own tile");
            } else {
                assertTrue(actualKeys.contains(tileKey),
                        "missing row lane tile " + tileKey);
            }
        }
        // Whole column 3 except the player's own (3, 3).
        for (int r = 0; r < Board.SIZE; r++) {
            String tileKey = r + ",3";
            if (r != 3) {
                assertTrue(actualKeys.contains(tileKey),
                        "missing column lane tile " + tileKey);
            }
        }
    }

    // --- Hearts: only the player's own tile ---

    // A heart highlights exactly the tile the player stands on.
    @Test
    void heartsReturnsOnlyThePlayersOwnTile() {
        Board board = new Board();
        Player player = new Player(2, 5);

        List<int[]> zone = CardEffects.affectedTiles(
                new Card(Card.Suit.HEARTS, 5), player, board);

        assertSameSet(zone, new int[][] {{2, 5}});
    }

    // --- Diamonds: same target set as Spades ---

    // A diamond highlights the same tiles as a spade from the same position
    // (the shove targets are adjacent; the landing tile is not separately drawn).
    @Test
    void diamondsReturnsSameSetAsSpades() {
        Board board = new Board();
        Player player = new Player(3, 3);

        List<int[]> spades = CardEffects.affectedTiles(
                new Card(Card.Suit.SPADES, 5), player, board);
        List<int[]> diamonds = CardEffects.affectedTiles(
                new Card(Card.Suit.DIAMONDS, 5), player, board);

        // Same tiles, order-independent: each set contains the other.
        List<String> spadeKeys = keys(spades);
        List<String> diamondKeys = keys(diamonds);
        assertEquals(spadeKeys.size(), diamondKeys.size(),
                "diamonds and spades should cover the same number of tiles");
        assertTrue(diamondKeys.containsAll(spadeKeys),
                "diamonds should highlight the same tiles as spades");
        assertTrue(spadeKeys.containsAll(diamondKeys),
                "spades should highlight the same tiles as diamonds");
    }
}
