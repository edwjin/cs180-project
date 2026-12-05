/**
 * Card class
 * An immutable playing card holding one of four suits and an integer rank
 * from 1 to 13 (Ace = 1, Jack = 11, Queen = 12, King = 13). Cards compare by
 * value so they can be matched in the deck's piles. Window-free: no UI here.
 *
 * @author Edward Jin
 * @version December 2026
 */

class Card {

    // The four suits
    public enum Suit {
        HEARTS, DIAMONDS, CLUBS, SPADES
    }

    private final Suit suit;
    private final int rank;

    public Card(Suit suit, int rank) {
        if (rank < 1 || rank > 13) {
            throw new IllegalArgumentException("Rank must be between 1 and 13: " + rank);
        }
        this.suit = suit;
        this.rank = rank;
    }

    public Suit getSuit() {
        return suit;
    }

    public int getRank() {
        return rank;
    }

    // Two cards are equal when they share a suit and rank
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Card)) {
            return false;
        }
        Card card = (Card) other;
        return rank == card.rank && suit == card.suit;
    }

    @Override
    public int hashCode() {
        return 31 * suit.hashCode() + rank;
    }

    @Override
    public String toString() {
        return suit + "-" + rank;
    }
}
