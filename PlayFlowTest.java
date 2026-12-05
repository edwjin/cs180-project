/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * PlayFlowTest class
 * Behavior tests for CardEffects.playFromHand, the entry point the card-play UI
 * flow uses to play the hand card at a given index. Covers: valid-index plays
 * (the selected card is played, costs one action point, and is discarded),
 * plays by index across a full hand, out-of-range indices (negative and at-or-
 * past the current hand size) throwing IllegalStateException, a shrinking hand
 * (played cards remove slots so the old last index goes out of range), and the
 * transactional guarantee that a failed play (bad index, zero action points, or
 * an unplayable card) spends no AP, discards nothing, and leaves the hand
 * untouched. All tests run window-free: they only use CardEffects, Player,
 * Enemy, Board, Deck, and Card, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class PlayFlowTest {

    /*
     * Builds a player at the default (5, 3) holding the given hand, seeded
     * directly through the package-private Player constructor.
     */
    private static Player playerWith(Card... handCards) {
        return new Player(Arrays.asList(handCards));
    }

    // --- Valid index plays and discards ---

    // Playing the hand card at a valid index applies its effect and discards it.
    @Test
    void playFromHandValidIndexPlaysAndDiscards() {
        Board board = new Board();
        Deck deck = new Deck(new Random(1));
        Card spade = new Card(Card.Suit.SPADES, 6);
        Player player = playerWith(spade);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4); // orthogonally adjacent

        CardEffects.playFromHand(player, enemy, board, deck, 0);

        assertEquals(30 - 6, enemy.getHealth());
        assertEquals(Player.MAX_ACTION_POINTS - 1, player.getActionPoints());
        assertEquals(1, deck.getDiscardPileCount());
        assertEquals(spade, deck.getDiscardPile().get(0));
        assertTrue(player.getHand().isEmpty());
    }

    // The index selects the correct card from a full hand of four.
    @Test
    void playFromHandPicksTheCardAtThatIndex() {
        Board board = new Board();
        Deck deck = new Deck(new Random(2));
        Card clubA = new Card(Card.Suit.CLUBS, 9);
        Card clubB = new Card(Card.Suit.CLUBS, 4);
        // Hand: [spade, clubA, clubB, heart]. Enemy shares the row so clubs are playable.
        Player player = playerWith(
                new Card(Card.Suit.SPADES, 2), clubA, clubB, new Card(Card.Suit.HEARTS, 3));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 0); // same row as (5, 3), distance 3

        CardEffects.playFromHand(player, enemy, board, deck, 2); // play clubB (value 4)

        // Ranged damage for a 4 at distance 3 = max(1, 4 - (4 - 3)) = 3.
        assertEquals(30 - 3, enemy.getHealth());
        assertEquals(Arrays.asList(new Card(Card.Suit.SPADES, 2), clubA,
                new Card(Card.Suit.HEARTS, 3)), player.getHand());
        assertEquals(clubB, deck.getDiscardPile().get(0));
    }

    // A full-hand turn: each played index removes that card, shrinking the hand.
    @Test
    void playFromHandSuccessiveValidIndicesShrinkTheHand() {
        Board board = new Board();
        Deck deck = new Deck(new Random(3));
        // Four clubs, all playable against a same-row enemy.
        Player player = playerWith(
                new Card(Card.Suit.CLUBS, 13),
                new Card(Card.Suit.CLUBS, 12),
                new Card(Card.Suit.CLUBS, 11),
                new Card(Card.Suit.CLUBS, 10));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 0); // same row

        // Three action points: play index 0 three times; the hand shrinks 4 -> 3 -> 2.
        for (int i = 0; i < Player.MAX_ACTION_POINTS; i++) {
            CardEffects.playFromHand(player, enemy, board, deck, 0);
        }

        assertEquals(1, player.getHand().size());
        assertEquals(3, deck.getDiscardPileCount());
        assertEquals(0, player.getActionPoints());
    }

    // --- Out-of-range index throws ---

    // A negative index throws and touches nothing.
    @Test
    void playFromHandNegativeIndexThrows() {
        Board board = new Board();
        Deck deck = new Deck(new Random(4));
        Player player = playerWith(new Card(Card.Suit.SPADES, 5));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        assertThrows(IllegalStateException.class, () ->
                CardEffects.playFromHand(player, enemy, board, deck, -1));

        assertEquals(Player.MAX_ACTION_POINTS, player.getActionPoints());
        assertEquals(1, player.getHand().size());
        assertEquals(0, deck.getDiscardPileCount());
    }

    // An index equal to the hand size (one past the end) throws.
    @Test
    void playFromHandIndexEqualToSizeThrows() {
        Board board = new Board();
        Deck deck = new Deck(new Random(5));
        Player player = playerWith(new Card(Card.Suit.SPADES, 5), new Card(Card.Suit.CLUBS, 5));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        assertThrows(IllegalStateException.class, () ->
                CardEffects.playFromHand(player, enemy, board, deck, 2)); // size is 2
    }

    // After playing cards down, the old highest index is now out of range.
    @Test
    void playFromHandOldHighIndexOutOfRangeAfterShrink() {
        Board board = new Board();
        Deck deck = new Deck(new Random(6));
        Player player = playerWith(
                new Card(Card.Suit.CLUBS, 13),
                new Card(Card.Suit.CLUBS, 12),
                new Card(Card.Suit.CLUBS, 11));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 0); // same row

        CardEffects.playFromHand(player, enemy, board, deck, 0);
        CardEffects.playFromHand(player, enemy, board, deck, 0); // hand now size 1

        assertThrows(IllegalStateException.class, () ->
                CardEffects.playFromHand(player, enemy, board, deck, 1)); // was valid, now not
    }

    // --- Failed play is transactional ---

    // An out-of-range index spends no AP and discards nothing (no hand mutation).
    @Test
    void failedPlayFromBadIndexIsTransactional() {
        Board board = new Board();
        Deck deck = new Deck(new Random(7));
        Player player = playerWith(new Card(Card.Suit.SPADES, 5), new Card(Card.Suit.HEARTS, 5));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        assertThrows(IllegalStateException.class, () ->
                CardEffects.playFromHand(player, enemy, board, deck, 9));

        assertEquals(Player.MAX_ACTION_POINTS, player.getActionPoints());
        assertEquals(0, deck.getDiscardPileCount());
        assertEquals(List.of(new Card(Card.Suit.SPADES, 5), new Card(Card.Suit.HEARTS, 5)),
                player.getHand());
    }

    // A valid index whose card is not currently playable throws transactionally.
    @Test
    void failedPlayFromUnplayableCardIsTransactional() {
        Board board = new Board();
        Deck deck = new Deck(new Random(8));
        Card spade = new Card(Card.Suit.SPADES, 5);
        Player player = playerWith(spade);
        Enemy farEnemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0); // not adjacent

        assertThrows(IllegalStateException.class, () ->
                CardEffects.playFromHand(player, farEnemy, board, deck, 0));

        assertEquals(Player.MAX_ACTION_POINTS, player.getActionPoints());
        assertEquals(0, deck.getDiscardPileCount());
        assertEquals(List.of(spade), player.getHand());
    }

    // A valid index whose card is playable but the player is at zero AP throws
    // transactionally (delegated to play(), which checks AP before any mutation).
    @Test
    void failedPlayFromZeroActionPointsIsTransactional() {
        Board board = new Board();
        Deck deck = new Deck(new Random(9));
        Card spade = new Card(Card.Suit.SPADES, 5);
        Player player = playerWith(spade);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);
        player.spendActionPoint();
        player.spendActionPoint();
        player.spendActionPoint();

        assertThrows(IllegalStateException.class, () ->
                CardEffects.playFromHand(player, enemy, board, deck, 0));

        assertEquals(0, player.getActionPoints());
        assertEquals(0, deck.getDiscardPileCount());
        assertEquals(List.of(spade), player.getHand());
    }
}
