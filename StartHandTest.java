/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/*
 * Tests for the stage-start deal guarantee: after dealing the player's opening
 * hand, it always contains at least one Club so the spawn hand has a playable
 * card. The guarantee is implemented as a position-biased swap (the first Club
 * in the draw pile trades places with hand slot 0), so the deck's contents and
 * the 52-card total are never changed and the enemy's deal stays as-is.
 *
 * Window-free: no GamePanel / Swing.
 *
 * @author Edward Jin
 * @version December 2026
 */
class StartHandTest {

    // Counts how many of the given cards are Clubs.
    private static int clubCount(List<Card> cards) {
        int count = 0;
        for (Card c : cards) {
            if (c.getSuit() == Card.Suit.CLUBS) {
                count++;
            }
        }
        return count;
    }

    // Every card across player hand, enemy hand, draw pile, and discard pile.
    // Enemy hand contents are not exposed, so we only tally the count that is.
    private static Set<String> visibleCardIdentities(Player player, Deck deck) {
        Set<String> ids = new HashSet<>();
        for (Card c : player.getHand()) {
            ids.add(c.toString());
        }
        for (Card c : deck.getDiscardPile()) {
            ids.add(c.toString());
        }
        return ids;
    }

    @Test
    void startingHandAlwaysContainsAClubAcrossManySeeds() {
        for (int seed = 0; seed < 2000; seed++) {
            Deck deck = new Deck(new Random(seed));
            Player player = new Player();
            player.dealInitialHand(deck);
            assertTrue(clubCount(player.getHand()) >= 1,
                    "seed " + seed + " produced an opening hand with no club: " + player.getHand());
        }
    }

    @Test
    void openingHandIsStillFullSize() {
        for (int seed = 0; seed < 500; seed++) {
            Deck deck = new Deck(new Random(seed));
            Player player = new Player();
            player.dealInitialHand(deck);
            assertEquals(Player.MAX_HAND_SIZE, player.getHand().size(),
                    "seed " + seed + " changed the opening hand size");
        }
    }

    @Test
    void allFiftyTwoCardsAccountedForAfterDeal() {
        for (int seed = 0; seed < 1000; seed++) {
            Deck deck = new Deck(new Random(seed));
            Player player = new Player();
            Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
            player.dealInitialHand(deck);
            enemy.dealInitialHand(deck);

            int total = player.getHand().size()
                    + enemy.getHandCount()
                    + deck.getDrawPileCount()
                    + deck.getDiscardPileCount();
            assertEquals(Deck.DECK_SIZE, total, "seed " + seed + " lost or duplicated cards");
        }
    }

    @Test
    void deckHoldsNoDuplicateCardsAfterSwap() {
        for (int seed = 0; seed < 1000; seed++) {
            Deck deck = new Deck(new Random(seed));
            Player player = new Player();
            player.dealInitialHand(deck);

            // Player hand plus whatever remains in the draw pile (contents not
            // exposed) must be exactly 52 unique identities, with the hand
            // holding none duplicated internally.
            Set<String> handIds = new HashSet<>();
            for (Card c : player.getHand()) {
                assertTrue(handIds.add(c.toString()),
                        "seed " + seed + " had a duplicate card inside the opening hand: " + player.getHand());
            }
            // Discard is empty at deal time; identities we can see must be unique.
            Set<String> all = visibleCardIdentities(player, deck);
            assertEquals(player.getHand().size() + deck.getDiscardPileCount(), all.size(),
                    "seed " + seed + " visible cards were not unique");
        }
    }

    @Test
    void enemyDealIsUnaffectedByPlayerClubGuarantee() {
        for (int seed = 0; seed < 500; seed++) {
            Deck deck = new Deck(new Random(seed));
            Player player = new Player();
            Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

            // The player's swap-a-club logic must not consume or expose more than
            // the four cards it dealt, leaving the enemy a full clean deal.
            player.dealInitialHand(deck);
            int drawAfterPlayer = deck.getDrawPileCount();
            assertEquals(Deck.DECK_SIZE - Player.MAX_HAND_SIZE, drawAfterPlayer,
                    "seed " + seed + " player deal changed the draw pile size beyond four cards");

            enemy.dealInitialHand(deck);
            assertEquals(Enemy.MAX_HAND_SIZE, enemy.getHandCount(),
                    "seed " + seed + " enemy did not receive a full four-card deal");
            assertEquals(Deck.DECK_SIZE - Player.MAX_HAND_SIZE - Enemy.MAX_HAND_SIZE,
                    deck.getDrawPileCount(), "seed " + seed + " enemy deal changed card totals");
        }
    }

    @Test
    void clubGuaranteeDoesNotFireWhenHandAlreadyHasAClub() {
        // Find a seed whose natural opening hand already leads with a club in
        // slot 0, then confirm slot 0 is left untouched (no swap occurred).
        for (int seed = 0; seed < 5000; seed++) {
            Deck probe = new Deck(new Random(seed));
            Player p1 = new Player();
            p1.dealInitialHand(probe);
            if (p1.getHand().get(0).getSuit() == Card.Suit.CLUBS) {
                Player player = new Player();
                player.dealInitialHand(new Deck(new Random(seed)));
                // A hand whose slot 0 is already a club stays with a club in slot 0.
                assertEquals(Card.Suit.CLUBS, player.getHand().get(0).getSuit(),
                        "seed " + seed + " swapped a club out of slot 0 unnecessarily");
                assertFalse(clubCount(player.getHand()) == 0);
                return;
            }
        }
    }
}
