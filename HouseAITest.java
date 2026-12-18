import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * HouseAITest class
 * Behavior pins for shared House resources, round-robin activation, card
 * ownership, occupancy, and legacy-signature parity. All tests are window-free.
 *
 * @author Edward Jin
 * @version December 2026
 */
class HouseAITest {

    private static Board openBoard() {
        char[][] grid = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                grid[row][col] = '.';
            }
        }
        return new Board(grid);
    }

    private static HouseAI house(Deck deck, Enemy... enemies) {
        return new HouseAI(List.of(enemies), deck);
    }

    private static Card card(Card.Suit suit, int rank) {
        return new Card(suit, rank);
    }

    @Test
    void dealerAndDuplicateBodiesAreRejected() {
        Deck deck = new Deck(new Random(1));
        Enemy dealer = new Enemy(Enemy.EnemyType.DEALER, 1, 3);
        assertThrows(IllegalArgumentException.class, () -> house(deck, dealer));

        Enemy bouncer = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        assertThrows(IllegalArgumentException.class, () -> house(deck, bouncer, bouncer));
    }

    @Test
    void oneInitialHandIsSharedAndBodiesStayHandless() {
        Deck deck = new Deck(new Random(2));
        Enemy bouncer = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        Enemy slinger = new Enemy(Enemy.EnemyType.SLINGER, 1, 5);
        HouseAI house = house(deck, bouncer, slinger);

        house.dealInitialHand();

        assertEquals(4, house.getHandCount());
        assertEquals(48, deck.getDrawPileCount());
        assertEquals(0, bouncer.getHandCount());
        assertEquals(0, slinger.getHandCount());
        house.drawUpTo(); // already full: no second deal or per-body draw
        assertEquals(4, house.getHandCount());
        assertEquals(48, deck.getDrawPileCount());
    }

    @Test
    void sharedDrawUsesTheNormalTwoCardCapOnce() {
        Deck deck = new Deck(new Random(3));
        HouseAI house = house(deck, new Enemy(Enemy.EnemyType.BOUNCER, 1, 3));
        house.dealForTest(card(Card.Suit.CLUBS, 2));
        house.dealForTest(card(Card.Suit.HEARTS, 3));

        house.drawUpTo();

        assertEquals(4, house.getHandCount());
        assertEquals(50, deck.getDrawPileCount());
    }

    @Test
    void actorsRotateAndSpendOneCommonApPool() {
        Board board = openBoard();
        Player player = new Player(5, 5);
        Enemy bouncer = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        Enemy slinger = new Enemy(Enemy.EnemyType.SLINGER, 1, 5);
        HouseAI house = house(new Deck(new Random(4)), bouncer, slinger);
        house.beginTurn();

        HouseAI.HouseAction first = house.doNextBeat(board, player);
        assertSame(bouncer, first.actor);
        assertEquals(HouseAI.HouseAction.Kind.CHARGE, first.kind);
        assertEquals(2, house.getActionPoints());
        assertEquals(2, bouncer.getActionPoints());
        assertEquals(2, slinger.getActionPoints());

        HouseAI.HouseAction second = house.doNextBeat(board, player);
        assertSame(slinger, second.actor);
        assertEquals(HouseAI.HouseAction.Kind.SNIPE, second.kind);
        assertEquals(1, house.getActionPoints());
        assertEquals(1, bouncer.getActionPoints());
        assertEquals(1, slinger.getActionPoints());

        HouseAI.HouseAction third = house.doNextBeat(board, player);
        assertSame(bouncer, third.actor);
        assertEquals(HouseAI.HouseAction.Kind.MOVE, third.kind);
        assertEquals(0, house.getActionPoints());
        assertNull(house.doNextBeat(board, player));
        assertEquals(17, player.getHealth());
    }

    @Test
    void twoActorsConsumeDifferentSharedCardsExactlyOnce() {
        Board board = openBoard();
        Player player = new Player(5, 5);
        Enemy bouncer = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);
        Enemy slinger = new Enemy(Enemy.EnemyType.SLINGER, 1, 5);
        Deck deck = new Deck(new Random(5));
        HouseAI house = house(deck, bouncer, slinger);
        house.dealForTest(card(Card.Suit.SPADES, 5));
        house.dealForTest(card(Card.Suit.CLUBS, 5));
        house.beginTurn();

        HouseAI.HouseAction melee = house.doNextBeat(board, player);
        assertSame(bouncer, melee.actor);
        assertEquals(Card.Suit.SPADES, melee.card.getSuit());
        assertEquals(15, player.getHealth());
        assertEquals(1, house.getHandCount());

        HouseAI.HouseAction ranged = house.doNextBeat(board, player);
        assertSame(slinger, ranged.actor);
        assertEquals(Card.Suit.CLUBS, ranged.card.getSuit());
        assertEquals(10, player.getHealth());
        assertEquals(0, house.getHandCount());
        assertEquals(2, deck.getDiscardPileCount());
        assertEquals(1, house.getActionPoints());
    }

    @Test
    void cycleIsOncePerHouseTurnNotOncePerBody() {
        Board board = openBoard();
        Player player = new Player(1, 1);
        Enemy first = new Enemy(Enemy.EnemyType.BOUNCER, 0, 1);
        Enemy second = new Enemy(Enemy.EnemyType.BOUNCER, 1, 0);
        Deck deck = new Deck(new Random(6));
        HouseAI house = house(deck, first, second);
        house.dealForTest(card(Card.Suit.CLUBS, 2));
        house.dealForTest(card(Card.Suit.CLUBS, 3));
        house.beginTurn();

        assertEquals(HouseAI.HouseAction.Kind.PUNCH, house.doNextBeat(board, player).kind);
        assertEquals(HouseAI.HouseAction.Kind.PUNCH, house.doNextBeat(board, player).kind);
        assertEquals(HouseAI.HouseAction.Kind.CYCLE, house.doNextBeat(board, player).kind);

        assertEquals(0, house.getActionPoints());
        assertEquals(2, house.getHandCount());
        assertEquals(1, deck.getDiscardPileCount());
        assertNull(house.doNextBeat(board, player));
        assertEquals(8, player.getHealth()); // 5 + 5 + 2: one punch flanks
    }

    @Test
    void sharedHeartHealsItsActingBody() {
        Board board = openBoard();
        Player player = new Player(1, 2);
        Enemy bouncer = new Enemy(Enemy.EnemyType.BOUNCER, 1, 1);
        bouncer.takeDamage(5);
        Deck deck = new Deck(new Random(7));
        HouseAI house = house(deck, bouncer);
        house.dealForTest(card(Card.Suit.HEARTS, 5));
        house.beginTurn();

        assertEquals(HouseAI.HouseAction.Kind.PUNCH, house.doNextBeat(board, player).kind);
        HouseAI.HouseAction heal = house.doNextBeat(board, player);

        assertEquals(HouseAI.HouseAction.Kind.CARD, heal.kind);
        assertEquals(Card.Suit.HEARTS, heal.card.getSuit());
        assertEquals(30, bouncer.getHealth());
        assertEquals(0, house.getHandCount());
        assertSame(heal.card, house.getLastPlayedCard());
    }

    @Test
    void lethalSignatureSkipsTheCorpseAndClearNeedsEveryDeath() {
        Board board = openBoard();
        board.setTile(2, 3, Board.TileType.SPIKE);
        Player player = new Player(5, 5);
        Enemy bouncer = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        bouncer.takeDamage(27); // 3 HP: the first charged spike is lethal
        Enemy slinger = new Enemy(Enemy.EnemyType.SLINGER, 1, 5);
        HouseAI house = house(new Deck(new Random(8)), bouncer, slinger);
        house.beginTurn();

        assertEquals(HouseAI.HouseAction.Kind.CHARGE, house.doNextBeat(board, player).kind);
        assertFalse(bouncer.isAlive());
        assertFalse(house.isCleared());
        HouseAI.HouseAction next = house.doNextBeat(board, player);
        assertSame(slinger, next.actor);
        assertEquals(HouseAI.HouseAction.Kind.SNIPE, next.kind);

        slinger.takeDamage(99);
        assertTrue(house.isCleared());
        assertNull(house.doNextBeat(board, player));
    }

    @Test
    void livingHousematesBlockChargeAndMovementWithoutStacking() {
        Board board = openBoard();
        Player player = new Player(5, 3);
        Enemy charger = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        Enemy blocker = new Enemy(Enemy.EnemyType.BOUNCER, 2, 3);
        HouseAI house = house(new Deck(new Random(9)), charger, blocker);

        assertTrue(charger.chargePath(board, player.getRow(), player.getCol()).isEmpty());
        house.beginTurn();
        HouseAI.HouseAction step = house.doNextBeat(board, player);

        assertEquals(HouseAI.HouseAction.Kind.MOVE, step.kind);
        assertEquals(1, charger.getRow());
        assertEquals(2, charger.getCol());
        assertEquals(2, blocker.getRow());
        assertEquals(3, blocker.getCol());
        assertFalse(charger.getRow() == blocker.getRow() && charger.getCol() == blocker.getCol());
    }

    @Test
    void slingerUsesHousemateForSlamBeforeFleeing() {
        Board board = openBoard(); // open escape routes: synergy must win over fleeing
        Player player = new Player(1, 1);
        Enemy slinger = new Enemy(Enemy.EnemyType.SLINGER, 0, 1);
        Enemy blocker = new Enemy(Enemy.EnemyType.BOUNCER, 2, 1);
        HouseAI house = house(new Deck(new Random(10)), slinger, blocker);
        house.dealForTest(card(Card.Suit.DIAMONDS, 5));
        house.beginTurn();

        HouseAI.HouseAction shove = house.doNextBeat(board, player);

        assertEquals(HouseAI.HouseAction.Kind.CARD, shove.kind);
        assertEquals(Card.Suit.DIAMONDS, shove.card.getSuit());
        assertEquals(1, player.getRow());
        assertEquals(1, player.getCol());
        assertEquals(17, player.getHealth()); // tier 1 + blocked-shove slam 2
        assertEquals(30, blocker.getHealth());
    }

    @Test
    void bouncerUsesHousemateAsAWallForDiamondSlam() {
        Board board = openBoard();
        Player player = new Player(1, 2);
        Enemy bouncer = new Enemy(Enemy.EnemyType.BOUNCER, 1, 1);
        Enemy blocker = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        HouseAI house = house(new Deck(new Random(12)), bouncer, blocker);
        house.dealForTest(card(Card.Suit.DIAMONDS, 5));
        house.beginTurn();

        assertEquals(HouseAI.HouseAction.Kind.PUNCH, house.doNextBeat(board, player).kind);
        assertEquals(HouseAI.HouseAction.Kind.PUNCH, house.doNextBeat(board, player).kind);
        HouseAI.HouseAction shove = house.doNextBeat(board, player);

        assertSame(bouncer, shove.actor);
        assertEquals(HouseAI.HouseAction.Kind.CARD, shove.kind);
        assertEquals(Card.Suit.DIAMONDS, shove.card.getSuit());
        assertEquals(1, player.getRow());
        assertEquals(2, player.getCol());
        assertEquals(7, player.getHealth()); // punches 5 + 5, then tier 1 + slam 2
        assertEquals(30, blocker.getHealth());
    }

    @Test
    void staleRepositionCannotEnterCurrentMeleeRange() {
        Board board = openBoard();
        Player player = new Player(1, 1);
        Enemy slinger = new Enemy(Enemy.EnemyType.SLINGER, 0, 0);
        slinger.setHouseActionPoints(1);

        boolean moved = slinger.doRepositionStep(board, player, new int[] {0, 1});

        assertFalse(moved);
        assertEquals(0, slinger.getRow());
        assertEquals(0, slinger.getCol());
        assertEquals(1, slinger.getActionPoints());
    }

    @Test
    void singleBouncerMatchesLegacySignatureTurn() {
        Board legacyBoard = openBoard();
        Board houseBoard = openBoard();
        Player legacyPlayer = new Player(5, 3);
        Player housePlayer = new Player(5, 3);
        Enemy legacy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        Enemy grouped = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        HouseAI house = house(new Deck(new Random(11)), grouped);

        legacy.takeTurn(legacyBoard, legacyPlayer);
        house.takeTurn(houseBoard, housePlayer);

        assertEquals(legacy.getRow(), grouped.getRow());
        assertEquals(legacy.getCol(), grouped.getCol());
        assertEquals(legacyPlayer.getHealth(), housePlayer.getHealth());
        assertEquals(legacy.getActionPoints(), house.getActionPoints());
    }
}
