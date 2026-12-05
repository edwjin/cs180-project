/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * EnemyTest class
 * Behavior tests for the enemy entity: type presets (BOUNCER 30 HP / 5 ATK,
 * SLINGER 14 HP / 3 ATK), takeDamage subtracts correctly, health floors at 0
 * and isAlive() flips false, movement clamps at walls and tables, the enemy
 * hand is 4 at spawn, deck consistency (player hand + enemy hand + draw pile
 * = 52), and the hand exposes only a count with no public accessor for its
 * contents. All tests run window-free: they only use Enemy, Player, Board,
 * and Deck, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class EnemyTest {

    // --- Presets applied correctly per type ---

    // A Bouncer has 30 max health and 5 attack.
    @Test
    void bouncerPresetHas30HpAnd5Attack() {
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        assertEquals(30, enemy.getHealth());
        assertEquals(5, enemy.getAttack());
        assertEquals(Enemy.EnemyType.BOUNCER, enemy.getType());
    }

    // A Slinger has 14 max health and 3 attack.
    @Test
    void slingerPresetHas14HpAnd3Attack() {
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 1, 3);

        assertEquals(14, enemy.getHealth());
        assertEquals(3, enemy.getAttack());
        assertEquals(Enemy.EnemyType.SLINGER, enemy.getType());
    }

    // The enum max-health values match the constructor presets.
    @Test
    void enumMaxHealthValuesMatchPresets() {
        assertEquals(30, Enemy.EnemyType.BOUNCER.getMaxHealth());
        assertEquals(14, Enemy.EnemyType.SLINGER.getMaxHealth());
    }

    // The enum attack values match the constructor presets.
    @Test
    void enumAttackValuesMatchPresets() {
        assertEquals(5, Enemy.EnemyType.BOUNCER.getAttack());
        assertEquals(3, Enemy.EnemyType.SLINGER.getAttack());
    }

    // --- takeDamage subtracts ---

    // takeDamage reduces the enemy's health by the given amount.
    @Test
    void takeDamageReducesHealth() {
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        enemy.takeDamage(10);

        assertEquals(20, enemy.getHealth());
    }

    // takeDamage on a Slinger subtracts correctly.
    @Test
    void takeDamageOnSlingerReducesHealth() {
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 1, 3);

        enemy.takeDamage(7);

        assertEquals(7, enemy.getHealth());
    }

    // --- HP floors at 0 and isAlive() flips false ---

    // Health never goes below 0, no matter how large the damage.
    @Test
    void takeDamageClampsHealthAtZero() {
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        enemy.takeDamage(100);

        assertEquals(0, enemy.getHealth());
    }

    // isAlive() returns true while health is above 0.
    @Test
    void isAliveTrueWhileHealthPositive() {
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        enemy.takeDamage(29);
        assertEquals(1, enemy.getHealth());

        assertTrue(enemy.isAlive());
    }

    // isAlive() returns false once health reaches 0.
    @Test
    void isAliveFalseWhenHealthZero() {
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 1, 3);

        enemy.takeDamage(14);

        assertFalse(enemy.isAlive());
        assertEquals(0, enemy.getHealth());
    }

    // Overkill damage still floors at 0 and isAlive() is false.
    @Test
    void overkillDamageFloorsAtZeroAndIsAliveFalse() {
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        enemy.takeDamage(50);

        assertEquals(0, enemy.getHealth());
        assertFalse(enemy.isAlive());
    }

    // --- Movement clamps at walls and tables ---

    // Enemy starts at the position given to the constructor.
    @Test
    void enemyStartsAtConstructorPosition() {
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        assertEquals(1, enemy.getRow());
        assertEquals(3, enemy.getCol());
    }

    // Moving onto a walkable tile updates position.
    @Test
    void moveOntoFloorUpdatesPosition() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        // (1, 3) is floor, (1, 4) is floor
        enemy.move(board, 0, 1);

        assertEquals(1, enemy.getRow());
        assertEquals(4, enemy.getCol());
    }

    // Moving onto a spike tile is allowed (spikes are walkable).
    @Test
    void moveOntoSpikeIsAllowed() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        // (2, 3) is a spike in the default layout
        assertEquals(Board.TileType.SPIKE, board.getTile(2, 3));

        enemy.move(board, 1, 0);

        assertEquals(2, enemy.getRow());
        assertEquals(3, enemy.getCol());
    }

    // Moving onto a table tile is blocked (position unchanged).
    @Test
    void moveOntoTableIsBlocked() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        // (1, 1) is a table in the default layout
        assertEquals(Board.TileType.TABLE, board.getTile(1, 1));

        // Move left twice to go from col 3 to col 2, then col 1 is table
        enemy.move(board, 0, -1); // (1, 2) floor
        assertEquals(2, enemy.getCol());

        enemy.move(board, 0, -1); // (1, 1) table, blocked
        assertEquals(2, enemy.getCol());
    }

    // Moving off the top wall is blocked.
    @Test
    void moveOffTopWallIsBlocked() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 3);

        // Try to move up from row 0: out of bounds
        enemy.move(board, -1, 0);

        assertEquals(0, enemy.getRow());
        assertEquals(3, enemy.getCol());
    }

    // Moving off the bottom wall is blocked.
    @Test
    void moveOffBottomWallIsBlocked() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 6, 3);

        // Try to move down from row 6: out of bounds
        enemy.move(board, 1, 0);

        assertEquals(6, enemy.getRow());
        assertEquals(3, enemy.getCol());
    }

    // Moving off the left wall is blocked.
    @Test
    void moveOffLeftWallIsBlocked() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 0);

        // Try to move left from col 0: out of bounds
        enemy.move(board, 0, -1);

        assertEquals(3, enemy.getRow());
        assertEquals(0, enemy.getCol());
    }

    // Moving off the right wall is blocked.
    @Test
    void moveOffRightWallIsBlocked() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 3, 6);

        // Try to move right from col 6: out of bounds
        enemy.move(board, 0, 1);

        assertEquals(3, enemy.getRow());
        assertEquals(6, enemy.getCol());
    }

    // --- Enemy hand is 4 at spawn ---

    // After dealing the initial hand, the enemy has 4 cards.
    @Test
    void enemyHandIsFourAtSpawn() {
        Deck deck = new Deck(new Random(42));
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        enemy.dealInitialHand(deck);

        assertEquals(4, enemy.getHandCount());
    }

    // --- Deck consistency: player hand + enemy hand + draw pile = 52 ---

    // After dealing both hands, all 52 cards are accounted for.
    @Test
    void playerHandPlusEnemyHandPlusDrawPileEquals52() {
        Deck deck = new Deck(new Random(42));
        Player player = new Player();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        player.dealInitialHand(deck);
        enemy.dealInitialHand(deck);

        int total = player.getHand().size()
                + enemy.getHandCount()
                + deck.getDrawPileCount()
                + deck.getDiscardPileCount();

        assertEquals(52, total);
    }

    // The draw pile count decreases by exactly 8 after dealing both hands.
    @Test
    void drawPileLosesEightCardsAfterDealingBothHands() {
        Deck deck = new Deck(new Random(99));
        Player player = new Player();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);

        player.dealInitialHand(deck);
        enemy.dealInitialHand(deck);

        assertEquals(52 - 8, deck.getDrawPileCount());
    }

    // --- Hand count readable but contents not exposed ---

    // getHandCount returns the number of cards in the enemy's hand.
    @Test
    void getHandCountReturnsCorrectNumber() {
        Deck deck = new Deck(new Random(5));
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 1, 3);

        assertEquals(0, enemy.getHandCount());

        enemy.dealInitialHand(deck);

        assertEquals(4, enemy.getHandCount());
    }

    // The Enemy class has no public method that returns a List of cards,
    // ensuring hand contents are not exposed (mirrors the Deck draw pile API).
    @Test
    void noPublicMethodExposesEnemyHandContents() {
        boolean hasListReturningMethod = false;
        for (Method m : Enemy.class.getDeclaredMethods()) {
            if (java.lang.reflect.Modifier.isPublic(m.getModifiers())
                    && m.getReturnType().equals(java.util.List.class)) {
                hasListReturningMethod = true;
                break;
            }
        }
        assertFalse(hasListReturningMethod,
                "Enemy should not have a public method that returns a List (hand contents must stay hidden)");
    }
}
