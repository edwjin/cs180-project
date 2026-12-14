/*
 * FROZEN TEST FILE — do not edit. Locked in by a previous commit.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * EnemyEffectsTest class
 * Behavior tests for the enemy-to-player card path (CardEffects.playAgainstPlayer).
 * Pins: Spades deal the full rank to the player, Clubs deal rangedFalloff at the
 * current tile distance, Hearts heal the enemy clamped at its type max, and
 * Diamonds shove the player one tile directly away from the enemy via the
 * package-private Player.push seam, always dealing the shoveTier damage even when
 * the push is blocked. All tests run window-free.
 *
 * @author Edward Jin
 * @version December 2026
 */
class EnemyEffectsTest {

    // --- Spades: melee ---

    // A king of spades makes the player lose exactly 13 health.
    @Test
    void kingOfSpadesDealsThirteenToPlayer() {
        Board board = new Board();
        Player player = new Player(5, 4);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 3);
        Card card = new Card(Card.Suit.SPADES, 13);

        CardEffects.playAgainstPlayer(card, enemy, player, board);

        assertEquals(Player.MAX_HEALTH - 13, player.getHealth());
    }

    // --- Clubs: ranged falloff ---

    // A 7 of clubs at distance 1 deals max(1, 7 - 3) = 4 to the player.
    @Test
    void clubAtDistanceOneMatchesFalloff() {
        Board board = new Board();
        Player player = new Player(5, 4);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 3); // distance 1
        Card card = new Card(Card.Suit.CLUBS, 7);

        CardEffects.playAgainstPlayer(card, enemy, player, board);

        assertEquals(Player.MAX_HEALTH - CardEffects.rangedFalloff(7, 1), player.getHealth());
    }

    // A 7 of clubs at distance 4 deals max(1, 7 - 0) = 7 to the player.
    @Test
    void clubAtDistanceFourMatchesFalloff() {
        Board board = new Board();
        Player player = new Player(5, 1);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 5); // distance 4
        Card card = new Card(Card.Suit.CLUBS, 7);

        CardEffects.playAgainstPlayer(card, enemy, player, board);

        assertEquals(Player.MAX_HEALTH - CardEffects.rangedFalloff(7, 4), player.getHealth());
    }

    // --- Hearts: heal the enemy, clamped at its max ---

    // A heart heals the enemy but never past its type max health.
    @Test
    void heartHealsEnemyButCapsAtMax() {
        Board board = new Board();
        Player player = new Player(5, 4);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 3);
        // Damage the enemy down to 25 (5 below its max of 30).
        enemy.takeDamage(5);
        assertEquals(25, enemy.getHealth());
        // A 10 of hearts would push it to 35, but it must cap at 30.
        Card card = new Card(Card.Suit.HEARTS, 10);

        CardEffects.playAgainstPlayer(card, enemy, player, board);

        assertEquals(30, enemy.getHealth());
    }

    // --- Diamonds: shove the player ---

    // A diamond pushes the player one tile directly away from the enemy.
    @Test
    void diamondPushesPlayerOneTileAway() {
        Board board = new Board();
        // Player at (5, 4), enemy at (5, 3): push direction is (0, +1) -> (5, 5) is FLOOR.
        Player player = new Player(5, 4);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 3);
        Card card = new Card(Card.Suit.DIAMONDS, 2); // tier 1

        CardEffects.playAgainstPlayer(card, enemy, player, board);

        assertEquals(5, player.getRow());
        assertEquals(5, player.getCol());
        assertEquals(Player.MAX_HEALTH - 1, player.getHealth());
    }

    // A wall-blocked diamond still deals damage without moving the player.
    // Amended Dec 14 (wall slam, symmetric): fully blocked now slams for +2.
    @Test
    void blockedDiamondStillDealsTierDamage() {
        Board board = new Board();
        // Player at (5, 5), enemy at (5, 4): push direction is (0, +1) -> (5, 6) is TABLE.
        Player player = new Player(5, 5);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);
        Card card = new Card(Card.Suit.DIAMONDS, 7); // tier 2

        CardEffects.playAgainstPlayer(card, enemy, player, board);

        // Player did not move (push blocked by table).
        assertEquals(5, player.getRow());
        assertEquals(5, player.getCol());
        // Tier 2 + wall slam 2.
        assertEquals(Player.MAX_HEALTH - 2 - CardEffects.WALL_SLAM_BONUS, player.getHealth());
    }
}
