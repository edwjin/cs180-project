/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * HandTest class
 * Behavior tests for the player's card-hand logic: the initial deal of four
 * cards, the capped start-of-turn draw (full hand draws 0, a hand of three
 * draws 1, anything smaller draws 2), cycle behavior (costs one action point,
 * discards the cycled card face-up and draws one replacement at the same index),
 * cycle doing nothing at zero action points, the defensive getHand copy, and the
 * conservation invariant that hand + draw pile + discard pile always total 52.
 * All tests run window-free: they only use Player, Deck, and Card, never
 * GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class HandTest {

    // Builds a small list of distinct, easy-to-recognize cards for seeding hands.
    private static List<Card> cards(int count) {
        List<Card> out = new ArrayList<>();
        Card.Suit[] suits = Card.Suit.values();
        for (int i = 0; i < count; i++) {
            out.add(new Card(suits[i % suits.length], (i % 13) + 1));
        }
        return out;
    }

    // A brand-new player starts with an empty hand (the deal is explicit).
    @Test
    void newPlayerHasEmptyHand() {
        Player player = new Player();

        assertEquals(0, player.getHand().size());
    }

    // The max hand size constant is 4.
    @Test
    void maxHandSizeIsFour() {
        assertEquals(4, Player.MAX_HAND_SIZE);
    }

    // The initial deal puts exactly four cards from the deck into the hand.
    @Test
    void dealInitialHandDealsFourCards() {
        Deck deck = new Deck(new Random(42));
        Player player = new Player();

        player.dealInitialHand(deck);

        assertEquals(4, player.getHand().size());
        assertEquals(Deck.DECK_SIZE - 4, deck.getDrawPileCount());
    }

    // The dealt cards are removed from the draw pile (no duplicates with the deck).
    @Test
    void dealInitialHandRemovesCardsFromDrawPile() {
        Deck deck = new Deck(new Random(7));
        Player player = new Player();

        player.dealInitialHand(deck);

        Set<Card> all = new HashSet<>(player.getHand());
        // Hand cards are distinct.
        assertEquals(4, all.size());
        // Conservation still holds right after dealing.
        assertEquals(Deck.DECK_SIZE, all.size() + deck.getDrawPileCount() + deck.getDiscardPileCount());
    }

    // A full hand of four draws nothing at the start of a turn.
    @Test
    void startTurnWithFullHandDrawsZero() {
        Deck deck = new Deck(new Random(1));
        Player player = new Player(cards(Player.MAX_HAND_SIZE));

        int before = deck.getDrawPileCount();
        player.startTurn(deck);

        assertEquals(Player.MAX_HAND_SIZE, player.getHand().size());
        assertEquals(before, deck.getDrawPileCount());
    }

    // A hand of three draws exactly one (never overdrawing past the cap).
    @Test
    void startTurnWithThreeDrawsOne() {
        Deck deck = new Deck(new Random(2));
        Player player = new Player(cards(3));

        player.startTurn(deck);

        assertEquals(Player.MAX_HAND_SIZE, player.getHand().size());
    }

    // A hand of two draws two and fills to the cap.
    @Test
    void startTurnWithTwoDrawsTwo() {
        Deck deck = new Deck(new Random(3));
        Player player = new Player(cards(2));

        player.startTurn(deck);

        assertEquals(Player.MAX_HAND_SIZE, player.getHand().size());
    }

    // A hand of one draws two, ending at three (cap is not relevant at this size).
    @Test
    void startTurnWithOneDrawsTwo() {
        Deck deck = new Deck(new Random(4));
        Player player = new Player(cards(1));

        player.startTurn(deck);

        assertEquals(3, player.getHand().size());
    }

    // An empty hand draws two at the start of a turn.
    @Test
    void startTurnWithEmptyHandDrawsTwo() {
        Deck deck = new Deck(new Random(5));
        Player player = new Player();

        player.startTurn(deck);

        assertEquals(2, player.getHand().size());
    }

    // Cycling costs one action point and keeps the hand size stable.
    @Test
    void cycleCostsOneActionPointAndKeepsHandSize() {
        Deck deck = new Deck(new Random(6));
        Player player = new Player();
        player.dealInitialHand(deck);

        int apBefore = player.getActionPoints();
        player.cycle(deck, 0);

        assertEquals(apBefore - 1, player.getActionPoints());
        assertEquals(Player.MAX_HAND_SIZE, player.getHand().size());
    }

    // Cycling discards the chosen card to the face-up discard pile.
    @Test
    void cycleDiscardsTheChosenCardToDiscardPile() {
        Deck deck = new Deck(new Random(8));
        Player player = new Player();
        player.dealInitialHand(deck);

        Card cycled = player.getHand().get(2);
        player.cycle(deck, 2);

        List<Card> discard = deck.getDiscardPile();
        assertEquals(1, discard.size());
        assertEquals(cycled, discard.get(0));
    }

    // The replacement is drawn from the top and placed at the cycled index.
    @Test
    void cycleReplacesTheCycledIndexWithADrawnCard() {
        Deck deck = new Deck(new Random(9));
        Player player = new Player();
        player.dealInitialHand(deck);

        List<Card> before = player.getHand();
        Card cycled = before.get(1);

        player.cycle(deck, 1);

        List<Card> after = player.getHand();
        // The cycled card left the hand.
        assertFalse(after.contains(cycled));
        // The slot now holds the card drawn from the top of the deck.
        assertNotSame(cycled, after.get(1));
    }

    // Cycling at zero action points does nothing at all.
    @Test
    void cycleAtZeroActionPointsDoesNothing() {
        Deck deck = new Deck(new Random(10));
        Player player = new Player();
        player.dealInitialHand(deck);

        // Spend all action points first.
        Board board = new Board();
        player.move(board, 1, 0);
        player.move(board, -1, 0);
        player.move(board, 1, 0);
        assertEquals(0, player.getActionPoints());

        List<Card> handBefore = player.getHand();
        int discardBefore = deck.getDiscardPileCount();
        int drawBefore = deck.getDrawPileCount();

        player.cycle(deck, 0);

        assertEquals(handBefore, player.getHand());
        assertEquals(discardBefore, deck.getDiscardPileCount());
        assertEquals(drawBefore, deck.getDrawPileCount());
    }

    // An out-of-range index does nothing and costs no action point.
    @Test
    void cycleWithInvalidIndexDoesNothing() {
        Deck deck = new Deck(new Random(12));
        Player player = new Player();
        player.dealInitialHand(deck);

        int apBefore = player.getActionPoints();
        player.cycle(deck, 99);
        player.cycle(deck, -1);

        assertEquals(apBefore, player.getActionPoints());
        assertEquals(Player.MAX_HAND_SIZE, player.getHand().size());
    }

    // Conservation: hand + draw pile + discard pile equal 52 after a cycle.
    @Test
    void handDrawAndDiscardAddUpTo52AfterCycle() {
        Deck deck = new Deck(new Random(21));
        Player player = new Player();
        player.dealInitialHand(deck);

        player.cycle(deck, 1);

        int total = player.getHand().size()
                + deck.getDrawPileCount()
                + deck.getDiscardPileCount();
        assertEquals(Deck.DECK_SIZE, total);
    }

    // getHand returns a defensive copy: mutating it does not affect the player.
    @Test
    void getHandReturnsACopyNotTheLiveList() {
        Deck deck = new Deck(new Random(33));
        Player player = new Player();
        player.dealInitialHand(deck);

        List<Card> snapshot = player.getHand();
        assertNotSame(snapshot, player.getHand());

        snapshot.clear();
        assertEquals(Player.MAX_HAND_SIZE, player.getHand().size());
    }

    // The hand never exceeds the cap across several turns of drawing.
    @Test
    void repeatedStartTurnsNeverExceedCap() {
        Deck deck = new Deck(new Random(44));
        Player player = new Player();
        player.dealInitialHand(deck);

        for (int i = 0; i < 5; i++) {
            player.startTurn(deck);
            assertTrue(player.getHand().size() <= Player.MAX_HAND_SIZE);
        }
        assertEquals(Player.MAX_HAND_SIZE, player.getHand().size());
    }
}
