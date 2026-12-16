/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * DeckTest class
 * Behavior tests for the deck backend: a new deck draws all 52 unique cards,
 * drawing reduces the draw pile count, discarding moves a card to the
 * face-up discard pile, an empty draw pile reshuffles the discard pile, and
 * drawing with both piles empty throws IllegalStateException. Determinism is
 * checked with a seeded Random. All tests run window-free: they only use Deck
 * and Card, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class DeckTest {

    // A freshly constructed deck starts with 52 cards in the draw pile.
    @Test
    void newDeckStartsFull() {
        Deck deck = new Deck(new Random(42));

        assertEquals(52, deck.getDrawPileCount());
        assertEquals(0, deck.getDiscardPileCount());
    }

    // Drawing all 52 cards from a new deck yields 52 distinct cards and empties
    // the draw pile without ever reshuffling (discard stays empty).
    @Test
    void drawingFiftyTwoFromNewDeckYieldsAllUniqueCardsAndEmptiesDrawPile() {
        Deck deck = new Deck(new Random(1));
        Set<Card> drawn = new HashSet<>();

        for (int i = 0; i < 52; i++) {
            drawn.add(deck.draw());
        }

        assertEquals(52, drawn.size());
        assertEquals(0, deck.getDrawPileCount());
        assertEquals(0, deck.getDiscardPileCount());
    }

    // Each draw removes exactly one card from the draw pile.
    @Test
    void drawReducesDrawPileCount() {
        Deck deck = new Deck(new Random(7));

        deck.draw();

        assertEquals(51, deck.getDrawPileCount());

        deck.draw();

        assertEquals(50, deck.getDrawPileCount());
    }

    // A drawn card is gone from the draw pile (draw is without replacement).
    @Test
    void drawDoesNotReturnTheSameCardTwice() {
        Deck deck = new Deck(new Random(9));
        Set<Card> drawn = new HashSet<>();

        for (int i = 0; i < 5; i++) {
            assertTrue(drawn.add(deck.draw()));
        }

        assertEquals(5, drawn.size());
    }

    // Discarding moves a card into the face-up discard pile.
    @Test
    void discardMovesCardToDiscardPile() {
        Deck deck = new Deck(new Random(3));
        Card card = deck.draw();

        deck.discard(card);

        assertEquals(1, deck.getDiscardPileCount());
        assertEquals(card, deck.getDiscardPile().get(0));
    }

    // The discard pile is visible: its accessors reflect every discard in order.
    @Test
    void discardPileContentsAreVisibleInOrder() {
        Deck deck = new Deck(new Random(5));
        Card first = deck.draw();
        Card second = deck.draw();

        deck.discard(first);
        deck.discard(second);

        assertEquals(2, deck.getDiscardPileCount());
        assertEquals(first, deck.getDiscardPile().get(0));
        assertEquals(second, deck.getDiscardPile().get(1));
    }

    // When the draw pile runs out, the discard pile is reshuffled into it, so
    // drawing continues without throwing and totals return to the draw pile.
    @Test
    void emptyDrawPileReshufflesDiscardIntoDraw() {
        Deck deck = new Deck(new Random(11));

        // Draw the whole deck into hand-sized discards one at a time.
        Card last = null;
        for (int i = 0; i < 52; i++) {
            last = deck.draw();
        }
        // Reshuffle the discard pile back into the draw pile by drawing again.
        // First, put all cards back via discard so the reshuffle has material.
        // (We only kept the last card here; rebuild by discarding what we have.)
        deck.discard(last);
        assertEquals(0, deck.getDrawPileCount());
        assertEquals(1, deck.getDiscardPileCount());

        Card redrawn = deck.draw();

        // Drawing triggered a reshuffle: the single discarded card came back,
        // the draw pile is empty again, and the discard pile was cleared.
        assertEquals(last, redrawn);
        assertEquals(0, deck.getDrawPileCount());
        assertEquals(0, deck.getDiscardPileCount());
    }

    // After reshuffling, the full set of discarded cards is recoverable by
    // drawing again with no duplicates.
    @Test
    void reshufflePreservesAllCards() {
        Deck deck = new Deck(new Random(13));
        Set<Card> original = new HashSet<>();

        // Drain and discard the entire deck.
        for (int i = 0; i < 52; i++) {
            Card c = deck.draw();
            original.add(c);
            deck.discard(c);
        }
        assertEquals(0, deck.getDrawPileCount());
        assertEquals(52, deck.getDiscardPileCount());

        // Drawing again triggers a reshuffle; collect 52 more.
        Set<Card> redrawn = new HashSet<>();
        for (int i = 0; i < 52; i++) {
            redrawn.add(deck.draw());
        }

        assertEquals(original, redrawn);
        assertEquals(0, deck.getDrawPileCount());
        assertEquals(0, deck.getDiscardPileCount());
    }

    // Drawing when both the draw pile and discard pile are empty throws.
    @Test
    void drawingFromBothEmptyPilesThrowsIllegalState() {
        Deck deck = new Deck(new Random(2));

        // Drain the deck without discarding anything back.
        for (int i = 0; i < 52; i++) {
            deck.draw();
        }

        assertThrows(IllegalStateException.class, deck::draw);
    }

    // Two draws from two empty piles: the first throws, and a second still throws.
    @Test
    void twoEmptyDrawsBothThrow() {
        Deck deck = new Deck(new Random(4));

        for (int i = 0; i < 52; i++) {
            deck.draw();
        }

        assertThrows(IllegalStateException.class, deck::draw);
        assertThrows(IllegalStateException.class, deck::draw);
    }

    // The same seed produces the same draw order (determinism for tests).
    @Test
    void sameSeedProducesSameDrawSequence() {
        Deck a = new Deck(new Random(99));
        Deck b = new Deck(new Random(99));

        for (int i = 0; i < 52; i++) {
            assertEquals(a.draw(), b.draw());
        }
    }
    // --- drawFirstMatch (Dec 14: SPADE UP SLEEVE) ---

    // The topmost matching card is removed and returned; the pile count drops
    // by exactly one, like a normal draw.
    @Test
    void drawFirstMatchRemovesTheTopmostMatch() {
        Deck deck = new Deck(new Random(42));
        int before = deck.getDrawPileCount();

        Card c = deck.drawFirstMatch(card -> card.getSuit() == Card.Suit.SPADES);

        assertEquals(Card.Suit.SPADES, c.getSuit());
        assertEquals(before - 1, deck.getDrawPileCount());
    }

    // A predicate nothing matches leaves the pile untouched and returns null.
    @Test
    void drawFirstMatchReturnsNullWhenNothingMatches() {
        Deck deck = new Deck(new Random(42));
        int before = deck.getDrawPileCount();

        assertNull(deck.drawFirstMatch(card -> false));
        assertEquals(before, deck.getDrawPileCount());
    }

    // An empty draw pile reshuffles the discard first, then serves the match.
    @Test
    void drawFirstMatchReshufflesTheDiscardWhenEmpty() {
        Deck deck = new Deck(new Random(42));
        // Empty the draw pile entirely, then discard a spade.
        while (deck.getDrawPileCount() > 0) {
            deck.draw();
        }
        deck.discard(new Card(Card.Suit.SPADES, 1));

        Card c = deck.drawFirstMatch(card -> card.getSuit() == Card.Suit.SPADES);

        assertEquals(Card.Suit.SPADES, c.getSuit());
    }
}
