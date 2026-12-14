/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * CardEffectsTest class
 * Behavior tests for the card-effect backend: Spades melee damage (full value,
 * face cards included, Ace = 1), Clubs ranged falloff (4/5/6/7 for a 7 at
 * distances 1/2/3/4+, with the max(1, ...) floor for low cards up close),
 * Hearts healing capped at MAX_HEALTH, Diamonds shove tiers at their boundaries
 * (6 -> 1, 7 -> 2, 10 -> 2, J -> 3, Ace -> 1) with knockback blocked by tables,
 * spike bonus damage on landing, isPlayable true/false per suit, plays costing
 * one action point and discarding the card, invalid plays throwing, and the
 * 52-card conservation invariant. All tests run window-free: they only use
 * CardEffects, Player, Enemy, Board, Deck, and Card, never GamePanel or any
 * Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class CardEffectsTest {

    /*
     * Builds a player at the default (5, 3) holding the given hand. The deck is
     * irrelevant here; the hand is seeded directly through the package-private
     * Player constructor.
     */
    private static Player playerWith(Card... handCards) {
        return new Player(Arrays.asList(handCards));
    }

    // Damages a player down to the given health (assumes starting at MAX_HEALTH).
    private static void dropHealthTo(Player player, int health) {
        player.takeDamage(Player.MAX_HEALTH - health);
    }

    // --- Spades: melee ---

    // A spade deals its full value to an orthogonally adjacent enemy.
    @Test
    void spadeDealsFullValueToAdjacentEnemy() {
        Board board = new Board();
        Player player = playerWith(new Card(Card.Suit.SPADES, 7));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(1)));

        assertEquals(30 - 7, enemy.getHealth());
    }

    // Face cards deal their face value: J = 11, Q = 12, K = 13.
    @Test
    void spadeFaceCardsDealTheirFaceValue() {
        Board board = new Board();
        int[] expected = {11, 12, 13};
        for (int rank = 11; rank <= 13; rank++) {
            Player player = playerWith(new Card(Card.Suit.SPADES, rank));
            Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 2);

            CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(2)));

            assertEquals(30 - expected[rank - 11], enemy.getHealth(), "rank " + rank);
        }
    }

    // An Ace spade deals exactly 1.
    @Test
    void aceOfSpadesDealsOne() {
        Board board = new Board();
        Player player = playerWith(new Card(Card.Suit.SPADES, 1));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 4, 3);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(3)));

        assertEquals(29, enemy.getHealth());
    }

    // --- Clubs: ranged with distance falloff ---

    // A 7 of clubs deals 4/5/6/7 at distances 1/2/3/4 down the same row.
    @Test
    void clubSevenDealsFourFiveSixSevenByDistance() {
        Board board = new Board();
        int[] expectedDamage = {4, 5, 6, 7};
        for (int i = 0; i < 4; i++) {
            Player player = playerWith(new Card(Card.Suit.CLUBS, 7));
            int distance = i + 1;
            Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 3 + distance);

            CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(4)));

            assertEquals(30 - expectedDamage[i], enemy.getHealth(), "distance " + distance);
        }
    }

    // A 7 at distance 4 or more deals its full value (the falloff saturates).
    @Test
    void clubSevenDealsFullValueAtFarDistance() {
        Board board = new Board();
        // Player is at (5, 3); an enemy at (0, 3) shares the column at distance 5.
        Player player = playerWith(new Card(Card.Suit.CLUBS, 7));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 3); // distance 5

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(5)));

        assertEquals(30 - 7, enemy.getHealth());
    }

    // The max(1, ...) floor saves a low club up close: a 2 at distance 1 still deals 1.
    @Test
    void lowClubAtDistanceOneIsFlooredToOne() {
        Board board = new Board();
        Player player = playerWith(new Card(Card.Suit.CLUBS, 2));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(6)));

        assertEquals(30 - 1, enemy.getHealth());
    }

    // --- Hearts: heal ---

    // A heart heals the player by its value.
    @Test
    void heartHealsByCardValue() {
        Board board = new Board();
        Player player = playerWith(new Card(Card.Suit.HEARTS, 6));
        dropHealthTo(player, 10);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(7)));

        assertEquals(16, player.getHealth());
    }

    // Healing is capped at MAX_HEALTH: overshoot is clipped, not banked.
    @Test
    void healCapsAtMaxHealth() {
        Board board = new Board();
        Player player = playerWith(new Card(Card.Suit.HEARTS, 13));
        dropHealthTo(player, 15);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(8)));

        assertEquals(Player.MAX_HEALTH, player.getHealth());
    }

    // --- Diamonds: shove ---

    // Shove damage tiers at their boundaries: 6 -> 1, 7 -> 2, 10 -> 2, J -> 3, Ace -> 1.
    @Test
    void shoveTiersLandAtBoundaries() {
        Board board = new Board();
        int[][] rankToDamage = {{6, 1}, {7, 2}, {10, 2}, {11, 3}, {1, 1}};
        for (int[] pair : rankToDamage) {
            int rank = pair[0];
            int damage = pair[1];
            Player player = playerWith(new Card(Card.Suit.DIAMONDS, rank));
            Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

            CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(9)));

            assertEquals(30 - damage, enemy.getHealth(), "rank " + rank);
        }
    }

    // A shove pushes the enemy one tile directly away from the player.
    @Test
    void shovePushesEnemyOneTileAway() {
        Board board = new Board();
        Player player = playerWith(new Card(Card.Suit.DIAMONDS, 2));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(10)));

        assertEquals(5, enemy.getRow());
        assertEquals(5, enemy.getCol());
    }

    // A shove into a wall (table) deals damage without moving the enemy.
    // Amended Dec 14 (wall slam): a fully blocked shove now slams for +2.
    @Test
    void shoveIntoBlockedTileDealsDamageWithoutMoving() {
        Board board = new Board();
        board.setTile(5, 5, Board.TileType.TABLE);
        Player player = playerWith(new Card(Card.Suit.DIAMONDS, 7)); // tier damage 2
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(11)));

        assertEquals(4, enemy.getCol()); // did not move (knockback blocked)
        assertEquals(30 - 2 - CardEffects.WALL_SLAM_BONUS, enemy.getHealth()); // tier 2 + slam 2
    }

    // A shove onto a spike deals the tier damage plus the 3 spike damage.
    @Test
    void shoveOntoSpikeAddsSpikeDamage() {
        Board board = new Board();
        board.setTile(5, 5, Board.TileType.SPIKE);
        Player player = playerWith(new Card(Card.Suit.DIAMONDS, 11)); // J -> tier 3
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(12)));

        assertEquals(5, enemy.getCol()); // moved onto the spike
        assertEquals(30 - (3 + Player.SPIKE_DAMAGE), enemy.getHealth());
    }

    // A shove onto a spike deals tier 1 + spike for a low diamond.
    @Test
    void shoveLowDiamondOntoSpikeDealsOnePlusSpike() {
        Board board = new Board();
        // Enemy above the player; the spike sits one further up the same column.
        board.setTile(3, 3, Board.TileType.SPIKE);
        Player player = playerWith(new Card(Card.Suit.DIAMONDS, 3)); // tier 1
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 4, 3);

        CardEffects.play(player.getHand().get(0), player, enemy, board, new Deck(new Random(13)));

        assertEquals(3, enemy.getRow());
        assertEquals(30 - (1 + Player.SPIKE_DAMAGE), enemy.getHealth());
    }

    // --- isPlayable ---

    // Spades are playable only against an orthogonally adjacent enemy.
    @Test
    void isPlayableSpadesNeedsOrthogonalAdjacency() {
        Board board = new Board();
        Player player = playerWith();
        Card spade = new Card(Card.Suit.SPADES, 5);

        assertTrue(CardEffects.isPlayable(spade, player, new Enemy(Enemy.EnemyType.BOUNCER, 5, 4), board));
        assertTrue(CardEffects.isPlayable(spade, player, new Enemy(Enemy.EnemyType.BOUNCER, 4, 3), board));
        // Diagonal is not orthogonal.
        assertFalse(CardEffects.isPlayable(spade, player, new Enemy(Enemy.EnemyType.BOUNCER, 4, 4), board));
        // Far away is not orthogonal.
        assertFalse(CardEffects.isPlayable(spade, player, new Enemy(Enemy.EnemyType.BOUNCER, 5, 0), board));
    }

    // Clubs are playable only against an enemy in the same row or column.
    @Test
    void isPlayableClubsNeedsSharedRowOrColumn() {
        Board board = new Board();
        Player player = playerWith();
        Card club = new Card(Card.Suit.CLUBS, 5);

        assertTrue(CardEffects.isPlayable(club, player, new Enemy(Enemy.EnemyType.BOUNCER, 5, 0), board)); // same row
        assertTrue(CardEffects.isPlayable(club, player, new Enemy(Enemy.EnemyType.BOUNCER, 0, 3), board)); // same col
        assertFalse(CardEffects.isPlayable(club, player, new Enemy(Enemy.EnemyType.BOUNCER, 4, 4), board)); // diagonal
    }

    // Hearts are playable only while below max health.
    @Test
    void isPlayableHeartsNeedsMissingHealth() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);
        Card heart = new Card(Card.Suit.HEARTS, 5);

        Player full = playerWith();
        assertFalse(CardEffects.isPlayable(heart, full, enemy, board));

        Player hurt = playerWith();
        hurt.takeDamage(1);
        assertTrue(CardEffects.isPlayable(heart, hurt, enemy, board));
    }

    // Diamonds are playable adjacent (shove) or whenever a dash step toward
    // the enemy exists (Dec 14 diamond dash - amended from adjacency-only).
    @Test
    void isPlayableDiamondsShoveOrDash() {
        Board board = new Board();
        Player player = playerWith();
        Card diamond = new Card(Card.Suit.DIAMONDS, 5);

        assertTrue(CardEffects.isPlayable(diamond, player, new Enemy(Enemy.EnemyType.BOUNCER, 6, 3), board));
        // Distant with an open line: the dash makes it playable.
        assertTrue(CardEffects.isPlayable(diamond, player, new Enemy(Enemy.EnemyType.BOUNCER, 4, 4), board));
        // Distant but boxed in by tables: no shove, no dash step, not playable.
        Board boxed = new Board();
        boxed.setTile(4, 3, Board.TileType.TABLE);
        boxed.setTile(6, 3, Board.TileType.TABLE);
        boxed.setTile(5, 2, Board.TileType.TABLE);
        boxed.setTile(5, 4, Board.TileType.TABLE);
        assertFalse(CardEffects.isPlayable(diamond, player, new Enemy(Enemy.EnemyType.BOUNCER, 1, 3), boxed));
    }

    // isPlayable ignores action points (it reports the suit situation only).
    @Test
    void isPlayableIgnoresActionPoints() {
        Board board = new Board();
        Player player = playerWith(new Card(Card.Suit.SPADES, 3));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);
        Card spade = player.getHand().get(0);

        // Spend all action points.
        player.spendActionPoint();
        player.spendActionPoint();
        player.spendActionPoint();

        assertEquals(0, player.getActionPoints());
        assertTrue(CardEffects.isPlayable(spade, player, enemy, board));
    }

    // --- Costs, discard, and errors ---

    // Playing a card ticks AP down and sends the card to the face-up discard pile.
    @Test
    void playCostsOneActionPointAndDiscardsCard() {
        Board board = new Board();
        Deck deck = new Deck(new Random(14));
        Card spade = new Card(Card.Suit.SPADES, 4);
        Player player = playerWith(spade);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        CardEffects.play(spade, player, enemy, board, deck);

        assertEquals(Player.MAX_ACTION_POINTS - 1, player.getActionPoints());
        assertEquals(1, deck.getDiscardPileCount());
        assertEquals(spade, deck.getDiscardPile().get(0));
        assertTrue(player.getHand().isEmpty());
    }

    // Playing a card that is not currently playable throws.
    @Test
    void playingNonPlayableCardThrows() {
        Board board = new Board();
        Player player = playerWith(new Card(Card.Suit.SPADES, 4));
        Enemy farEnemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        assertThrows(IllegalStateException.class, () ->
                CardEffects.play(player.getHand().get(0), player, farEnemy, board, new Deck(new Random(15))));
    }

    // Playing with zero action points throws, and the card stays in hand.
    @Test
    void playingWithZeroActionPointsThrows() {
        Board board = new Board();
        Card spade = new Card(Card.Suit.SPADES, 4);
        Player player = playerWith(spade);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);
        player.spendActionPoint();
        player.spendActionPoint();
        player.spendActionPoint();

        assertThrows(IllegalStateException.class, () ->
                CardEffects.play(spade, player, enemy, board, new Deck(new Random(16))));

        assertEquals(List.of(spade), player.getHand());
    }

    // A failed play does not spend AP or touch the discard pile.
    @Test
    void failedPlayDoesNotSpendApOrDiscard() {
        Board board = new Board();
        Deck deck = new Deck(new Random(17));
        Card spade = new Card(Card.Suit.SPADES, 4);
        Player player = playerWith(spade);
        Enemy farEnemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        assertThrows(IllegalStateException.class, () ->
                CardEffects.play(spade, player, farEnemy, board, deck));

        assertEquals(Player.MAX_ACTION_POINTS, player.getActionPoints());
        assertEquals(0, deck.getDiscardPileCount());
    }

    // --- Conservation ---

    /*
     * Counts every card across all zones (player hand, enemy hand, draw pile,
     * discard pile) so tests can assert the 52-card invariant.
     */
    private static int totalCards(Player player, Enemy enemy, Deck deck) {
        return player.getHand().size() + enemy.getHandCount()
                + deck.getDrawPileCount() + deck.getDiscardPileCount();
    }

    /*
     * After dealing and playing, the total across player hand + enemy hand +
     * draw + discard stays 52. The enemy sits adjacent so every suit is playable
     * (spades/diamonds orthogonal, clubs same row, hearts after the player is
     * hurt), letting us spend all action points on real plays.
     */
    @Test
    void allFiftyTwoCardsAccountedForAfterPlays() {
        Board board = new Board();
        Deck deck = new Deck(new Random(18));
        Player player = new Player();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        player.dealInitialHand(deck); // 4 cards
        enemy.dealInitialHand(deck);  // 4 cards
        dropHealthTo(player, 5);      // makes hearts playable too

        assertEquals(52, totalCards(player, enemy, deck));

        for (int i = 0; i < Player.MAX_ACTION_POINTS; i++) {
            Card toPlay = player.getHand().get(0);
            assertTrue(CardEffects.isPlayable(toPlay, player, enemy, board));
            CardEffects.play(toPlay, player, enemy, board, deck);
        }

        assertEquals(52, totalCards(player, enemy, deck));
        assertEquals(3, deck.getDiscardPileCount());
    }
}
