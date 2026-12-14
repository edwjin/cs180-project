import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * EnemyCardPlayTest class
 * Behavior tests for the Dec 13 card-play pass (signature primacy): the
 * Bouncer and Slinger spend their leftover AP on cards per the locked
 * policies. Each test runs one full headless takeTurn with a hand dealt
 * through the dealForTest seam so the assertions never depend on what a
 * seeded deck draws next.
 *
 * Bouncer: charge > walk > melee once (highest spade REPLACES the punch) >
 *          fitting heart > diamond ONLY onto its own spikes > cycle lowest.
 * Slinger: highest club if falloff > Snipe else Snipe > flee while AP > 1 >
 *          last AP: diamond escape / fitting heart > cycle lowest.
 * All tests run window-free: they only use Enemy, Player, Board, Deck, and
 * Card, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class EnemyCardPlayTest {

    // --- Bouncer: melee, heal, and the spike-gated shove ---

    // Adjacent Bouncer holding spade 12: the spade plays for 12 through the
    // enemy-to-player path, replacing the 5-damage punch (never both - the
    // player would be at 3 if it stacked).
    @Test
    void bouncerHighestSpadeReplacesThePunch() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(3, 4);
        Enemy b = new Enemy(Enemy.EnemyType.BOUNCER, 3, 3);
        b.dealForTest(deck, new Card(Card.Suit.SPADES, 12));

        b.takeTurn(board, player);

        assertEquals(8, player.getHealth());
        assertEquals(0, b.getHandCount());
        assertEquals(1, deck.getDiscardPileCount());
        assertEquals(12, deck.getDiscardPile().get(0).getRank());
    }

    // Hurt adjacent Bouncer holding heart 3: bare punch (no spade), then the
    // fitting heart with the spare AP.
    @Test
    void bouncerHealsWithLeftoverAPWhenHurt() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(3, 4);
        Enemy b = new Enemy(Enemy.EnemyType.BOUNCER, 3, 3);
        b.dealForTest(deck, new Card(Card.Suit.HEARTS, 3));
        b.takeDamage(4); // 30 -> 26, missing 4

        b.takeTurn(board, player);

        assertEquals(15, player.getHealth());
        assertEquals(29, b.getHealth());
    }

    // Diamond 7 with a plain floor landing: never a shove that frees the
    // player, so the diamond is NOT played (the cycle beat mucks it instead).
    @Test
    void bouncerDiamondStaysWhenLandingIsFloor() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(3, 4);
        Enemy b = new Enemy(Enemy.EnemyType.BOUNCER, 3, 3);
        b.dealForTest(deck, new Card(Card.Suit.DIAMONDS, 7));

        b.takeTurn(board, player);

        assertEquals(15, player.getHealth()); // punch only
        assertEquals(3, player.getRow());
        assertEquals(4, player.getCol());
    }

    // Same diamond 7 with a spike at the landing tile: the shove plays -
    // punch 5, then tier(7) = 2 + spike 3 through the push.
    @Test
    void bouncerShovesThePlayerOntoItsSpikes() {
        Board board = new Board();
        board.setTile(3, 5, Board.TileType.SPIKE);
        Deck deck = new Deck(new Random(42));
        Player player = new Player(3, 4);
        Enemy b = new Enemy(Enemy.EnemyType.BOUNCER, 3, 3);
        b.dealForTest(deck, new Card(Card.Suit.DIAMONDS, 7));

        b.takeTurn(board, player);

        assertEquals(10, player.getHealth());
        assertEquals(3, player.getRow());
        assertEquals(5, player.getCol());
        assertEquals(0, b.getHandCount());
    }

    // --- Slinger: club-over-snipe, snipe-over-weak-club, escape shove ---

    // Distance 4 with a clear line holding club 8: falloff = 8 > Snipe 3, so
    // the club plays instead of the fixed shot.
    @Test
    void slingerPlaysTheClubWhenFalloffBeatsTheSnipe() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(0, 4);
        Enemy s = new Enemy(Enemy.EnemyType.SLINGER, 0, 0);
        s.dealForTest(deck, new Card(Card.Suit.CLUBS, 8));

        s.takeTurn(board, player);

        assertEquals(12, player.getHealth());
        assertEquals(0, s.getHandCount());
    }

    // Distance 2 holding club 4: falloff = 2 <= Snipe 3, so the fixed Snipe
    // fires and the weak club stays in hand.
    @Test
    void slingerKeepsTheWeakClubAndSnipes() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(0, 2);
        Enemy s = new Enemy(Enemy.EnemyType.SLINGER, 0, 0);
        s.dealForTest(deck, new Card(Card.Suit.CLUBS, 4));

        s.takeTurn(board, player);

        assertEquals(17, player.getHealth());
        assertEquals(1, s.getHandCount());
        assertEquals(Card.Suit.CLUBS, s.getCardAt(0).getSuit());
    }

    // Cornered adjacent (table below, board edge above, player beside): no
    // flee exit exists, so the reserved last AP buys the diamond escape
    // shove instead of holding position.
    @Test
    void slingerDiamondEscapeWhenCorneredAdjacent() {
        Board board = new Board();
        board.setTile(1, 0, Board.TileType.TABLE);
        Deck deck = new Deck(new Random(42));
        Player player = new Player(0, 1);
        Enemy s = new Enemy(Enemy.EnemyType.SLINGER, 0, 0);
        s.dealForTest(deck, new Card(Card.Suit.DIAMONDS, 5));

        s.takeTurn(board, player);

        assertEquals(19, player.getHealth()); // tier(5) = 1
        assertEquals(0, player.getRow());
        assertEquals(2, player.getCol());
        assertEquals(0, s.getHandCount());
        assertTrue(s.isAlive());
    }
}
