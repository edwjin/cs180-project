import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * DealerTest class
 * Behavior tests for the Dealer's card policy (the D2c pins, landed Dec 13
 * post-assignment). Each test drives single policy beats directly
 * (beginDealerTurn + doDealerAction) so the assertions are exact and never
 * depend on what a seeded deck happens to draw next. Hands are dealt with
 * the package-private dealForTest seam. Covered: the fitting-heart heal
 * (largest heart that does not overheal, not the largest heart), a melee
 * spade replacing the 4-damage punch (never both in one turn), the ranged
 * club firing on a clear line and staying home when a table blocks, the
 * lowest card cycled exactly once per turn, and the cardless adjacent punch
 * for 4. All tests run window-free: they only use Enemy, Player, Board,
 * Deck, and Card, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class DealerTest {

    // --- Heal: the largest heart that FITS, not the largest heart ---

    // Dealer at 18/26 (missing 8) holding heart 9 and heart 5: the 9 would
    // overheal, so the 5 is played. HP 18 -> 23, the 9 stays in hand.
    @Test
    void healPlaysLargestFittingHeartOnly() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(5, 5);
        Enemy dealer = new Enemy(Enemy.EnemyType.DEALER, 0, 0);
        dealer.dealForTest(deck, new Card(Card.Suit.HEARTS, 9));
        dealer.dealForTest(deck, new Card(Card.Suit.HEARTS, 5));
        dealer.takeDamage(8); // 26 -> 18, missing 8

        dealer.refreshActionPoints();
        dealer.beginDealerTurn();
        assertTrue(dealer.doDealerAction(board, player));

        assertEquals(23, dealer.getHealth());
        assertEquals(20, player.getHealth());
        // The 9 of hearts was kept; the 5 went to the face-up discard.
        assertEquals(1, dealer.getHandCount());
        assertEquals(Card.Suit.HEARTS, dealer.getCardAt(0).getSuit());
        assertEquals(9, dealer.getCardAt(0).getRank());
        assertEquals(1, deck.getDiscardPile().size());
        assertEquals(5, deck.getDiscardPile().get(0).getRank());
    }

    // --- Melee: a spade REPLACES the punch, never stacks with it ---

    // Dealer adjacent (5,4) to player (5,3), holding spade 12: the spade
    // plays for 12. The second beat must NOT punch (meleeUsed) - if it did,
    // the player would be at 8 - 4 = 4 instead of 8.
    @Test
    void spadeReplacesPunchNeverStacks() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(5, 3);
        Enemy dealer = new Enemy(Enemy.EnemyType.DEALER, 5, 4);
        dealer.dealForTest(deck, new Card(Card.Suit.SPADES, 12));

        dealer.refreshActionPoints();
        dealer.beginDealerTurn();
        assertTrue(dealer.doDealerAction(board, player)); // the spade
        assertFalse(dealer.doDealerAction(board, player)); // hand empty, melee used

        assertEquals(8, player.getHealth());
        assertEquals(0, dealer.getHandCount());
    }

    // --- Ranged: highest club on a clear line ---

    // Dealer (0,0), player (0,4): same row with a clear line through
    // (0,1),(0,2),(0,3) (the coin at (0,2) does not block). Club 10 fires at
    // distance 4 with no falloff: 20 - 10 = 10.
    @Test
    void clubFiresOnClearLine() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(0, 4);
        Enemy dealer = new Enemy(Enemy.EnemyType.DEALER, 0, 0);
        dealer.dealForTest(deck, new Card(Card.Suit.CLUBS, 10));

        dealer.refreshActionPoints();
        dealer.beginDealerTurn();
        assertTrue(dealer.doDealerAction(board, player));

        assertEquals(10, player.getHealth());
        assertEquals(0, dealer.getHandCount());
    }

    // Same geometry but a table at (0,2) blocks the line: no club fires. The
    // beat falls through to the cycle (the lowest card, club 9, is mucked),
    // and the club 10 stays in hand.
    @Test
    void clubStaysHomeWhenTableBlocks() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(0, 4);
        Enemy dealer = new Enemy(Enemy.EnemyType.DEALER, 0, 0);
        dealer.dealForTest(deck, new Card(Card.Suit.CLUBS, 10));
        dealer.dealForTest(deck, new Card(Card.Suit.CLUBS, 9));

        board.setTile(0, 2, Board.TileType.TABLE);

        dealer.refreshActionPoints();
        dealer.beginDealerTurn();
        assertTrue(dealer.doDealerAction(board, player)); // the cycle beat

        assertEquals(20, player.getHealth());
        // Cycle mucks-and-draws: hand size unchanged at 2, the 9 is in the
        // discard, and the 10 (with the drawn unknown card) stays in hand.
        assertEquals(2, dealer.getHandCount());
        assertEquals(10, dealer.getCardAt(0).getRank());
        assertEquals(1, deck.getDiscardPile().size());
        assertEquals(9, deck.getDiscardPile().get(0).getRank());
    }

    // --- Cycle: the lowest card, exactly once per turn ---

    // Dealer (0,0), player (5,5): no shared row/column, full HP, not
    // adjacent - nothing is playable, and the drawn replacement is
    // geometrically unplayable too (no line, full HP, no adjacency). Beat 1
    // cycles the lowest card (spade 3, below club 4 and heart 5). Beat 2 must
    // NOT cycle again: the discard pile stays at exactly one card.
    @Test
    void cycleMucksLowestCardOncePerTurn() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(5, 5);
        Enemy dealer = new Enemy(Enemy.EnemyType.DEALER, 0, 0);
        dealer.dealForTest(deck, new Card(Card.Suit.CLUBS, 4));
        dealer.dealForTest(deck, new Card(Card.Suit.HEARTS, 5));
        dealer.dealForTest(deck, new Card(Card.Suit.SPADES, 3));

        dealer.refreshActionPoints();
        dealer.beginDealerTurn();
        assertTrue(dealer.doDealerAction(board, player)); // the cycle

        assertEquals(1, deck.getDiscardPile().size());
        assertEquals(Card.Suit.SPADES, deck.getDiscardPile().get(0).getSuit());
        assertEquals(3, deck.getDiscardPile().get(0).getRank());
        assertEquals(3, dealer.getHandCount()); // 3 - 1 cycled + 1 drawn

        assertTrue(dealer.doDealerAction(board, player)); // a walk, not a cycle
        assertEquals(1, deck.getDiscardPile().size());    // still exactly one
    }

    // --- Fallback: the cardless punch for 4 ---

    // Dealer adjacent with an empty hand: the fallback punch lands for the
    // Dealer's attack value (4). 20 - 4 = 16.
    @Test
    void adjacentEmptyHandPunchesForFour() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy dealer = new Enemy(Enemy.EnemyType.DEALER, 5, 4);

        dealer.refreshActionPoints();
        dealer.beginDealerTurn();
        assertTrue(dealer.doDealerAction(board, player));

        assertEquals(16, player.getHealth());
    }
}
