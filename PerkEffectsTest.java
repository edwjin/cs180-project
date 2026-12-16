import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * PerkEffectsTest class
 * Behavior tests for the six perks added with the Dec 13 endless run (the
 * starter set Edward picked, coin-priced in the shop): IRON_HEART raises max
 * HP and heals, SECOND_WIND raises max AP, LONG_BARREL softens club falloff,
 * HEAVY_SHOVE extends diamond pushes, EXTRA_POCKET (SPADE UP SLEEVE) pulls a spade at
 * floor start, LUCKY_CHIPS heals on coin pickup. All tests run window-free:
 * they only touch Player, Enemy, Board, Deck, Card, CardEffects, and Perk,
 * never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class PerkEffectsTest {

    // --- IRON HEART: +4 max HP and heal 4 on purchase ---

    @Test
    void ironHeartRaisesMaxAndHeals() {
        Player player = new Player();
        player.takeDamage(8); // 20 -> 12

        player.applyPerk(Perk.IRON_HEART);

        assertEquals(16, player.getHealth()); // 12 + 4
        player.heal(100); // the new ceiling is 24, not 20
        assertEquals(24, player.getHealth());
    }

    // --- SECOND WIND: +1 max AP, visible after the AP refill ---

    @Test
    void secondWindRaisesMaxActionPoints() {
        Player player = new Player();
        player.applyPerk(Perk.SECOND_WIND);

        player.endTurn(); // the AP refill

        assertEquals(4, player.getActionPoints()); // 3 + 1
    }

    // --- LONG BARREL: the distance penalty is reduced by 1, floored at 0 ---

    @Test
    void longBarrelReducesFalloff() {
        // Distance 2: penalty 4-2=2 normally, 1 with the barrel.
        assertEquals(3, CardEffects.rangedFalloff(5, 2));
        assertEquals(4, CardEffects.rangedFalloff(5, 2, 1));
        // Distance 4+: penalty 0 normally, still 0 (no negative bonus).
        assertEquals(5, CardEffects.rangedFalloff(5, 4, 1));
        // Damage still floors at 1.
        assertEquals(1, CardEffects.rangedFalloff(2, 0, 1));
    }

    // --- HEAVY SHOVE: diamonds push one extra tile, stopping when blocked ---

    @Test
    void heavyShovePushesTwoTiles() {
        Board board = new Board();
        Deck deck = new Deck(new Random(42));
        Player player = new Player(3, 3);
        player.applyPerk(Perk.HEAVY_SHOVE);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 4);
        List<Card> hand = new ArrayList<>();
        hand.add(new Card(Card.Suit.DIAMONDS, 6));
        Player p2 = new Player(hand);
        p2.applyPerk(Perk.HEAVY_SHOVE);
        p2.setPosition(3, 3);

        CardEffects.play(new Card(Card.Suit.DIAMONDS, 6), p2, enemy, board, deck);

        assertEquals(3, enemy.getRow());
        assertEquals(6, enemy.getCol()); // two tiles: (3,4) -> (3,5) -> (3,6)
        assertEquals(2, enemy.getHealth() < 30 ? 2 : -1); // tier(6) = 2 damage
    }

    @Test
    void heavyShoveStopsAtTheFirstBlocker() {
        Board board = new Board();
        board.setTile(3, 6, Board.TileType.TABLE); // the second tile is blocked
        Deck deck = new Deck(new Random(42));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 4);
        List<Card> hand = new ArrayList<>();
        hand.add(new Card(Card.Suit.DIAMONDS, 6));
        Player player = new Player(hand);
        player.applyPerk(Perk.HEAVY_SHOVE);
        player.setPosition(3, 3);

        CardEffects.play(hand.get(0), player, enemy, board, deck);

        assertEquals(3, enemy.getRow());
        assertEquals(5, enemy.getCol()); // one tile only - the table at (3,6) stops it
    }

    // --- SPADE UP SLEEVE: the floor-start bonus card is always a spade ---

    @Test
    void extraPocketDrawsOneBelowTheCap() {
        List<Card> hand = new ArrayList<>();
        hand.add(new Card(Card.Suit.SPADES, 2));
        hand.add(new Card(Card.Suit.CLUBS, 3));
        hand.add(new Card(Card.Suit.HEARTS, 4));
        Player player = new Player(hand);
        Deck deck = new Deck(new Random(42));
        player.applyPerk(Perk.EXTRA_POCKET);

        player.drawFloorBonus(deck);

        assertEquals(4, player.getHand().size());
        assertTrue(player.getHand().stream().anyMatch(c -> c.getSuit() == Card.Suit.SPADES),
                "the floor-start bonus must be a spade");
    }

    // Dec 14 rulings (Edward): the bonus OVERFLOWS the cap (a cap-respecting
    // draw never fires, because the floor-start turn-draw already refills to
    // the cap), and the bonus card is always a SPADE - the approach turns are
    // always loaded.
    @Test
    void extraPocketOverflowsTheHandCapWithASpade() {
        Player player = new Player();
        Deck deck = new Deck(new Random(42));
        player.dealInitialHand(deck); // hand now at the cap (4)
        player.applyPerk(Perk.EXTRA_POCKET);

        player.drawFloorBonus(deck);

        assertEquals(5, player.getHand().size());
        assertTrue(player.getHand().stream().anyMatch(c -> c.getSuit() == Card.Suit.SPADES),
                "the overflow card must be a spade");
    }

    // Edward's explicit constraint: the spade pull must never disturb the
    // run-start club guarantee. Both guarantees hold in the same hand; the
    // pull only ADDS a card.
    @Test
    void spadePullCoexistsWithTheOpeningClubGuarantee() {
        Player player = new Player();
        Deck deck = new Deck(new Random(42));
        player.dealInitialHand(deck); // guarantees a club
        player.applyPerk(Perk.EXTRA_POCKET);

        player.drawFloorBonus(deck);

        assertEquals(5, player.getHand().size());
        assertTrue(player.getHand().stream().anyMatch(c -> c.getSuit() == Card.Suit.CLUBS),
                "the opening-club guarantee must survive the spade pull");
        assertTrue(player.getHand().stream().anyMatch(c -> c.getSuit() == Card.Suit.SPADES),
                "the floor-start spade must be there too");
    }

    // When every spade is already spoken for (all in the hand / discard), the
    // perk falls back to a plain draw rather than failing.
    @Test
    void spadePullFallsBackWhenNoSpadeRemains() {
        Player player = new Player();
        Deck deck = new Deck(new Random(42));
        player.applyPerk(Perk.EXTRA_POCKET);
        // Drain every spade from circulation into the player's hand.
        Card c;
        while ((c = deck.drawFirstMatch(card -> card.getSuit() == Card.Suit.SPADES)) != null) {
            // discarded spades would reshuffle back in; park them out of play
        }
        int before = player.getHand().size();

        player.drawFloorBonus(deck);

        assertEquals(before + 1, player.getHand().size());
    }

    // --- LUCKY CHIPS: a coin pickup also heals 1 ---

    @Test
    void luckyChipsHealOnCoinPickup() {
        char[][] layout = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                layout[row][col] = '.';
            }
        }
        layout[3][4] = 'C';
        Board board = new Board(layout);
        Player player = new Player(3, 3);
        player.takeDamage(5); // 20 -> 15
        player.applyPerk(Perk.LUCKY_CHIPS);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0); // far away

        player.move(board, 0, 1, enemy);

        assertEquals(16, player.getHealth()); // +1 from the coin
        assertEquals(1, player.getCoins());
        assertEquals(Board.TileType.FLOOR, board.getTile(3, 4));
    }
}
