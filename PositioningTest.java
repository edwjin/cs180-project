import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * PositioningTest class
 * Behavior tests for the Dec 14 positioning bundle - the mechanics that make
 * the grid a feature rather than a container. Flanking: +2 melee damage from
 * the tile the defender's facing points away from, SYMMETRIC between player
 * and enemy (Edward's fairness ruling). Wall slam: a shove that cannot move
 * its target deals +2, also symmetric. Diamond dash: a diamond played from
 * beyond adjacency dashes the player up to 2 tiles toward the enemy,
 * collecting coins and taking spikes per step. All tests run window-free:
 * they only touch CardEffects, Player, Enemy, Board, Deck, and Card, never
 * GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class PositioningTest {

    private static Board openBoard() {
        char[][] layout = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                layout[row][col] = '.';
            }
        }
        return new Board(layout);
    }

    private static Player playerAt(int row, int col, Card... cards) {
        List<Card> hand = new ArrayList<>();
        for (Card c : cards) {
            hand.add(c);
        }
        Player p = new Player(hand);
        p.setPosition(row, col);
        return p;
    }

    // --- Flanking, player side ---

    // The enemy default-faces DOWN (toward row+1), so a spade from the tile
    // above is behind it. No facing setup needed: defaults do the work.
    @Test
    void spadeFromBehindEnemyFacingFlanks() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 3);
        Player player = playerAt(2, 3, new Card(Card.Suit.SPADES, 10)); // above = behind

        CardEffects.play(player.getHand().get(0), player, enemy, board,
                new Deck(new Random(42)));

        assertEquals(30 - 10 - CardEffects.FLANK_BONUS, enemy.getHealth());
    }

    // Same spade from the tile the enemy faces (below it): no bonus.
    @Test
    void spadeFromTheFrontDoesNotFlank() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 3);
        Player player = playerAt(4, 3, new Card(Card.Suit.SPADES, 10)); // below = front

        CardEffects.play(player.getHand().get(0), player, enemy, board,
                new Deck(new Random(42)));

        assertEquals(30 - 10, enemy.getHealth());
    }

    // --- Flanking, enemy side (symmetric) ---

    // The player default-faces DOWN; a punch from the tile above is a flank.
    @Test
    void enemyPunchFromBehindPlayerFacingFlanks() {
        Board board = new Board();
        Player player = new Player(3, 3); // faces DOWN by default
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 2, 3); // above = behind

        enemy.refreshActionPoints();
        assertTrue(enemy.doAttackIfAdjacent(player));

        assertEquals(20 - 5 - CardEffects.FLANK_BONUS, player.getHealth());
    }

    // --- Wall slam ---

    // Enemy pinned against a table: the shove cannot move it, so +2.
    @Test
    void shovePinnedAgainstTableSlams() {
        Board board = new Board();
        board.setTile(3, 5, Board.TileType.TABLE);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 4);
        Player player = playerAt(3, 3, new Card(Card.Suit.DIAMONDS, 7)); // tier 2

        CardEffects.play(player.getHand().get(0), player, enemy, board,
                new Deck(new Random(42)));

        assertEquals(3, enemy.getRow());
        assertEquals(4, enemy.getCol()); // no movement
        assertEquals(30 - 2 - CardEffects.WALL_SLAM_BONUS, enemy.getHealth());
    }

    // --- A shove never turns (Dec 14 trap-loop fix) ---

    // Pinned against a table, default-facing DOWN: the shove slams, the enemy
    // stays put, and its facing is UNCHANGED - the follow-up spade from the
    // same side must NOT flank. This pins the fix for the pinned-trap loop
    // (shove turns back -> free flank every turn).
    @Test
    void shoveDoesNotOpenAFlank() {
        Board board = new Board();
        board.setTile(3, 5, Board.TileType.TABLE); // pin against the table
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 4); // faces DOWN
        Player player = playerAt(3, 3,
                new Card(Card.Suit.DIAMONDS, 7), new Card(Card.Suit.SPADES, 10));

        CardEffects.play(player.getHand().get(0), player, enemy, board,
                new Deck(new Random(42))); // shove right into the table: slam
        assertEquals(3, enemy.getRow());
        assertEquals(4, enemy.getCol());
        assertEquals(Enemy.Facing.DOWN, enemy.getFacing()); // pushed, not spun

        // The spade from the same side is from the enemy's LEFT flank, not
        // its back (DOWN-facing: behind = above): no flank bonus.
        CardEffects.play(player.getHand().get(0), player, enemy, board,
                new Deck(new Random(43)));
        // 30 - (tier 2 + slam 2) - plain 10.
        assertEquals(30 - 2 - CardEffects.WALL_SLAM_BONUS - 10, enemy.getHealth());
    }

    // --- Diamond dash ---

    // A distant diamond dashes 2 tiles toward the enemy and deals no damage.
    @Test
    void distantDiamondDashesTwoTiles() {
        Board board = openBoard(); // the default board has a table at (4,3)
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        Player player = playerAt(5, 3, new Card(Card.Suit.DIAMONDS, 5));

        CardEffects.play(player.getHand().get(0), player, enemy, board,
                new Deck(new Random(42)));

        assertEquals(3, player.getRow()); // (5,3) -> (4,3) -> (3,3)
        assertEquals(3, player.getCol());
        assertEquals(30, enemy.getHealth()); // dash is movement only
        assertEquals(20, player.getHealth());
    }

    // The dash stops at the enemy's tile rather than entering it, and picks
    // up a coin on the path like any voluntary step.
    @Test
    void dashStopsBesideEnemyAndCollectsCoins() {
        char[][] layout = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                layout[row][col] = '.';
            }
        }
        layout[4][3] = 'C';
        Board board = new Board(layout);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 3);
        Player player = playerAt(5, 3, new Card(Card.Suit.DIAMONDS, 5));

        CardEffects.play(player.getHand().get(0), player, enemy, board,
                new Deck(new Random(42)));

        // Two steps would land ON the enemy at (3,3); the second step is
        // refused, so the player stops adjacent at (4,3) with the coin.
        assertEquals(4, player.getRow());
        assertEquals(3, player.getCol());
        assertEquals(1, player.getCoins());
    }
}
