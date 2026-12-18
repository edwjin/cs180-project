import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * MultiEnemyTest class
 * Cross-class pins for group outcomes, occupancy, targeting, pathfinding, and
 * the encounter catalog. No Swing or window is created.
 *
 * @author Edward Jin
 * @version December 2026
 */
class MultiEnemyTest {

    private static Board openBoard() {
        char[][] grid = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                grid[row][col] = '.';
            }
        }
        return new Board(grid);
    }

    @Test
    void phaseNeedsEveryEnemyDead() {
        Player player = new Player(5, 3);
        Enemy bouncer = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        Enemy slinger = new Enemy(Enemy.EnemyType.SLINGER, 1, 5);
        List<Enemy> enemies = List.of(bouncer, slinger);

        bouncer.takeDamage(99);
        assertEquals(GamePhase.Phase.PLAYING, GamePhase.evaluate(player, enemies));
        slinger.takeDamage(99);
        assertEquals(GamePhase.Phase.WON, GamePhase.evaluate(player, enemies));
    }

    @Test
    void playerMovementAndPathsUseEveryLivingBody() {
        Board board = openBoard();
        Player player = new Player(5, 3);
        Enemy right = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);
        Enemy above = new Enemy(Enemy.EnemyType.SLINGER, 4, 3);
        List<Enemy> enemies = List.of(right, above);

        player.moveGroup(board, 0, 1, enemies);
        assertEquals(5, player.getRow());
        assertEquals(3, player.getCol());
        assertEquals(3, player.getActionPoints());
        player.moveGroup(board, -1, 0, enemies);
        assertEquals(5, player.getRow());
        assertEquals(3, player.getActionPoints());

        List<int[]> path = Pathfind.shortestPath(board, 5, 3, 3, 3, enemies);
        assertFalse(path.isEmpty());
        for (int[] step : path) {
            assertFalse(step[0] == 4 && step[1] == 3);
            assertFalse(step[0] == 5 && step[1] == 4);
        }

        right.takeDamage(99);
        player.moveGroup(board, 0, 1, enemies);
        assertEquals(4, player.getCol());
        assertEquals(2, player.getActionPoints());
    }

    @Test
    void distantDashCannotCrossAnyEnemyBody() {
        Board board = openBoard();
        Player player = new Player(List.of(new Card(Card.Suit.DIAMONDS, 5)));
        Enemy target = new Enemy(Enemy.EnemyType.BOUNCER, 1, 3);
        Enemy blocker = new Enemy(Enemy.EnemyType.SLINGER, 4, 3);
        List<Enemy> enemies = List.of(target, blocker);
        Deck deck = new Deck(new Random(1));

        boolean offered = false;
        for (int[] landing : CardEffects.dashLandings(player, target, board, enemies)) {
            if (landing[0] == 3 && landing[1] == 3) {
                offered = true;
            }
        }
        assertFalse(offered);
        assertThrows(IllegalStateException.class,
                () -> CardEffects.playDash(player.getHand().get(0), player, target,
                        board, deck, 3, 3, enemies));
        assertEquals(3, player.getActionPoints());
        assertEquals(1, player.getHand().size());
    }

    @Test
    void shovePreviewAndExecutionAgreeOnHousemateSlam() {
        Board board = openBoard();
        Player player = new Player(List.of(new Card(Card.Suit.DIAMONDS, 5)));
        Enemy target = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);
        Enemy blocker = new Enemy(Enemy.EnemyType.SLINGER, 5, 5);
        List<Enemy> enemies = List.of(target, blocker);
        Deck deck = new Deck(new Random(2));

        int[] preview = CardEffects.shoveLanding(player, target, board, enemies);
        assertEquals(5, preview[0]);
        assertEquals(4, preview[1]);
        CardEffects.playFromHand(player, target, board, deck, 0, enemies);

        assertEquals(5, target.getRow());
        assertEquals(4, target.getCol());
        assertEquals(27, target.getHealth()); // tier 1 + body-blocked slam 2
        assertEquals(14, blocker.getHealth());
        assertEquals(2, player.getActionPoints());
    }

    @Test
    void playerCardsDamageOnlyTheirExplicitTarget() {
        Board board = openBoard();
        Player player = new Player(List.of(new Card(Card.Suit.SPADES, 5)));
        Enemy target = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);
        Enemy other = new Enemy(Enemy.EnemyType.SLINGER, 1, 5);
        Deck deck = new Deck(new Random(3));

        CardEffects.playFromHand(player, target, board, deck, 0, List.of(target, other));

        assertEquals(25, target.getHealth());
        assertEquals(14, other.getHealth());
    }

    @Test
    void encounterSpecsMatchLegacyPrimariesAndKeepDealerSolo() {
        for (int floor = 1; floor <= 40; floor++) {
            List<StagePlan.EnemySpec> specs = StagePlan.enemiesFor(floor);
            StagePlan.EnemySpec primary = specs.get(0);
            int[] bonus = StagePlan.statBonusFor(floor);
            assertEquals(StagePlan.enemyTypeFor(floor), primary.type);
            assertEquals(StagePlan.ENEMY_SPAWN_ROW, primary.row);
            assertEquals(StagePlan.ENEMY_SPAWN_COL, primary.col);
            assertEquals(bonus[0], primary.hpBonus);
            assertEquals(bonus[1], primary.attackBonus);
            if (primary.type == Enemy.EnemyType.DEALER) {
                assertEquals(1, specs.size());
            }
        }
    }
}
