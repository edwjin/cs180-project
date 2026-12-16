import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Deck class
 * A standard 52-card deck split into a face-down draw pile and a face-up
 * discard pile. The deck is shuffled on construction using an injected
 * java.util.Random so tests can pass a seeded generator for determinism
 * while production passes a real one. Operations: draw() without replacement,
 * discard(card) to the discard pile, and an automatic reshuffle of the discard
 * pile back into the draw pile whenever the draw pile runs out. Drawing when
 * both piles are empty throws IllegalStateException. Window-free: no UI here.
 *
 * @author Edward Jin
 * @version December 2026
 */

class Deck {

    public static final int DECK_SIZE = 52;

    // Face-down draw pile; the top is the last element of the list.
    private final List<Card> drawPile;

    // Face-up discard pile; visible to callers.
    private final List<Card> discardPile;

    // Random source used for every shuffle so behavior is reproducible.
    private final Random random;

    public Deck(Random random) {
        this.random = random;
        this.drawPile = new ArrayList<>(DECK_SIZE);
        this.discardPile = new ArrayList<>();

        // Build a fresh, ordered standard deck.
        for (Card.Suit suit : Card.Suit.values()) {
            for (int rank = 1; rank <= 13; rank++) {
                drawPile.add(new Card(suit, rank));
            }
        }
        // Shuffle once at construction.
        Collections.shuffle(drawPile, random);
    }

    /*
     * Removes and returns the top card of the draw pile without replacement.
     * If the draw pile is empty, the discard pile is reshuffled into it first.
     * If both piles are empty, throws IllegalStateException.
     */
    public Card draw() {
        if (drawPile.isEmpty()) {
            if (discardPile.isEmpty()) {
                throw new IllegalStateException("Cannot draw: draw and discard piles are both empty");
            }
            reshuffleDiscardIntoDraw();
        }
        return drawPile.remove(drawPile.size() - 1);
    }

    /*
     * Removes and returns the TOPMOST draw-pile card matching the predicate
     * (the one that would be drawn soonest), without replacement. The draw
     * pile is reshuffled from the discard first if empty, exactly as draw()
     * does. Returns null when no draw-pile card matches. On success the deck's
     * total card count drops by one, exactly like draw(). Used by the
     * SPADE-UP-SLEEVE perk (Dec 14): a guaranteed floor-start spade.
     */
    public Card drawFirstMatch(java.util.function.Predicate<Card> predicate) {
        if (drawPile.isEmpty()) {
            if (discardPile.isEmpty()) {
                return null;
            }
            reshuffleDiscardIntoDraw();
        }
        for (int i = drawPile.size() - 1; i >= 0; i--) {
            if (predicate.test(drawPile.get(i))) {
                return drawPile.remove(i);
            }
        }
        return null;
    }

    // Places a card face-up onto the discard pile.
    public void discard(Card card) {
        discardPile.add(card);
    }

    // Moves the whole discard pile into the draw pile and shuffles it.
    private void reshuffleDiscardIntoDraw() {
        drawPile.addAll(discardPile);
        discardPile.clear();
        Collections.shuffle(drawPile, random);
    }

    // Number of cards remaining in the hidden draw pile.
    public int getDrawPileCount() {
        return drawPile.size();
    }

    // Number of cards in the visible discard pile.
    public int getDiscardPileCount() {
        return discardPile.size();
    }

    // A defensive copy of the face-up discard pile, in discard order.
    public List<Card> getDiscardPile() {
        return new ArrayList<>(discardPile);
    }

    /*
     * If any card in the draw pile matches the predicate, replaces the FIRST
     * match (the lowest index) with swapIn and returns the matched card;
     * otherwise leaves the pile untouched and returns null. This only relocates a
     * single card (position bias): the deck's contents and total card count never
     * change. Package-private seam used by the opening-hand club guarantee.
     */
    Card swapFirstMatch(Card swapIn, Predicate<Card> match) {
        for (int i = 0; i < drawPile.size(); i++) {
            if (match.test(drawPile.get(i))) {
                Card matched = drawPile.get(i);
                drawPile.set(i, swapIn);
                return matched;
            }
        }
        return null;
    }
}
