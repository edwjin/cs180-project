/*
 * Formerly frozen. The freeze policy expired with the assignment (Dec 13).
 * Pins amended for the Bundle B lateral fallback are marked "Dec 13 lateral":
 * the Bouncer no longer stays when a reducing step is blocked - it slides
 * laterally (aligned axis, fixed order) or prowls to any walkable neighbor,
 * and stays only when completely boxed in.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * ChargeTest class
 * Behavior tests for the Bouncer's per-turn AP economy (3 AP refreshed at the
 * start of its turn) and its two-phase movement: a 1-AP charge of 2 straight
 * tiles along the farthest axis (larger gap; row wins ties) that halts before
 * tables, the board edge, and the player's tile (impassable, like a table, no
 * impact damage) and crosses spikes for 3 damage each with no stun and no AP
 * loss; there is no adjacency stop, so the charge always attempts both tiles.
 * Followed by 1-AP-per-tile greedy walking that avoids spikes and stops when
 * adjacent; and a 1-AP attack when adjacent at the end of the phases. The
 * charge is computed by the pure Enemy.chargePath method, which is also what
 * GamePanel uses to draw the telegraph during the player's turn. All tests run
 * window-free: they only use Enemy, Player, and Board, never GamePanel or any
 * Swing component. Extra obstacles are placed with Board.setTile at
 * coordinates that are plain floor in the default layout.
 *
 * @author Edward Jin
 * @version December 2026
 */
class ChargeTest {

    // --- Charge: 2 straight tiles on the farthest axis ---

    // Farthest axis is the row (gap 5 > gap 3): the charge path is two tiles
    // straight down the row axis, (1,0) then (2,0).
    @Test
    void chargePathIsTwoTilesStraightOnFarthestAxis() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        List<int[]> path = enemy.chargePath(board, 5, 3);

        assertEquals(2, path.size());
        assertEquals(1, path.get(0)[0]);
        assertEquals(0, path.get(0)[1]);
        assertEquals(2, path.get(1)[0]);
        assertEquals(0, path.get(1)[1]);
    }

    // Taking a turn executes the charge: with the walk blocked by tables at
    // (3,0) and (2,1), the enemy ends exactly on the last telegraph tile.
    @Test
    void chargeExecutesTwoTilesWhenWalkIsBlocked() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(3, 0, Board.TileType.TABLE);
        board.setTile(2, 1, Board.TileType.TABLE);

        enemy.takeTurn(board, player);

        assertEquals(2, enemy.getRow());
        assertEquals(0, enemy.getCol());
        // Dec 13 lateral: the blocked walk no longer stands still - it prowls
        // (2,0) -> (1,0) -> (2,0), spending all 3 AP to end where it stood.
        assertEquals(0, enemy.getActionPoints());
        assertEquals(20, player.getHealth());
    }

    // --- Charge: halts before a table, no table damage ---

    // The charge stops before a table on its second tile: the path holds only
    // the first tile, the table stays intact, and the enemy takes no damage.
    @Test
    void chargeHaltBeforeTableDealsNoDamage() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(2, 0, Board.TileType.TABLE);

        List<int[]> path = enemy.chargePath(board, player.getRow(), player.getCol());
        assertEquals(1, path.size());
        assertEquals(1, path.get(0)[0]);
        assertEquals(0, path.get(0)[1]);

        enemy.takeTurn(board, player);

        // It stopped on (1,0); the walk is blocked by tables at (2,0) and (1,1).
        assertEquals(1, enemy.getRow());
        assertEquals(0, enemy.getCol());
        // The table was never entered or damaged.
        assertEquals(Board.TileType.TABLE, board.getTile(2, 0));
        assertEquals(30, enemy.getHealth());
        // Dec 13 lateral: blocked walk prowls (1,0) -> (0,0) -> (1,0), so all
        // 3 AP are spent instead of 2 remaining.
        assertEquals(0, enemy.getActionPoints());
    }

    // --- Charge: halts at the player's tile, never enters it ---

    // With the player two tiles down the same column, the charge attempts both
    // tiles but the second is the player's tile (impassable, like a table), so
    // it enters only the first (landing adjacent) and never the player's tile.
    @Test
    void chargeHaltsAtPlayerTileWhenItWouldEnterIt() {
        Board board = new Board();
        Player player = new Player(2, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 3);

        List<int[]> path = enemy.chargePath(board, player.getRow(), player.getCol());
        assertEquals(1, path.size());
        assertEquals(1, path.get(0)[0]);
        assertEquals(3, path.get(0)[1]);

        enemy.takeTurn(board, player);

        // Lands adjacent at (1,3), then attacks (1 AP): ends the turn adjacent.
        assertEquals(1, enemy.getRow());
        assertEquals(3, enemy.getCol());
        // Amended Dec 14 (symmetric flanking): the player default-faces DOWN,
        // so the punch from (1,3) - the tile above (2,3) - is a flank: 5+2.
        assertEquals(13, player.getHealth());
        // 3 - 1 charge - 1 attack = 1 AP left.
        assertEquals(1, enemy.getActionPoints());
    }

    // --- Charge: no adjacency stop; a 2-tile lunge can overshoot the player's row ---

    // PIN NEW (no adjacency stop): the charge always attempts both tiles along
    // the farthest axis; there is no "stop when adjacent" condition. From the
    // diagonal start (0,0) toward the player at (1,1), the row axis is chosen
    // (tie: row wins) and the charge enters (1,0) then continues to (2,0) —
    // overshooting the player's row — because nothing stops it at adjacency.
    // (The player's tile (1,1) is off the row-axis line, so it never halts the
    // charge here.) Under the old "stop when adjacent" rule this path would
    // have been just [(1,0)].
    @Test
    void chargeHasNoAdjacencyStopAndOvershootsPlayersRow() {
        Board board = new Board();
        Player player = new Player(1, 1);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        List<int[]> path = enemy.chargePath(board, player.getRow(), player.getCol());
        // Two tiles on the row axis; it does not stop at (1,0) even though that
        // is adjacent to the player at (1,1).
        assertEquals(2, path.size());
        assertEquals(1, path.get(0)[0]);
        assertEquals(0, path.get(0)[1]);
        assertEquals(2, path.get(1)[0]);
        assertEquals(0, path.get(1)[1]);

        enemy.takeTurn(board, player);

        // Charge to (2,0) [1 AP]; walk one step to (1,0) [1 AP] leaving it
        // adjacent, then attack [1 AP]. All 3 AP spent, 5 damage.
        assertEquals(1, enemy.getRow());
        assertEquals(0, enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
        assertEquals(15, player.getHealth());
    }

    // --- Charge: skipped when already adjacent ---

    // Already adjacent at turn start: no charge, no walk, one attack for 5.
    @Test
    void chargeSkippedWhenAdjacent() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        assertTrue(enemy.chargePath(board, player.getRow(), player.getCol()).isEmpty());

        enemy.takeTurn(board, player);

        assertEquals(5, enemy.getRow());
        assertEquals(4, enemy.getCol());
        assertEquals(15, player.getHealth());
        // Only the attack spent AP: 3 - 1 = 2.
        assertEquals(2, enemy.getActionPoints());
    }

    // --- Charge: equal gaps, row wins the tie ---

    // Row gap 3 == col gap 3: the charge takes the row axis.
    @Test
    void chargeTieBreakGoesToRowAxis() {
        Board board = new Board();
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        List<int[]> path = enemy.chargePath(board, 3, 3);

        assertEquals(2, path.size());
        assertEquals(1, path.get(0)[0]);
        assertEquals(0, path.get(0)[1]);
        assertEquals(2, path.get(1)[0]);
        assertEquals(0, path.get(1)[1]);
    }

    // --- Charge crosses spikes: damage only, no stun, no lost AP, turn continues ---

    // The default layout has a spike at (2,3): a row charge from (0,3) toward
    // (5,0) crosses it for 3 damage, then the turn continues with walking.
    @Test
    void oneSpikeCrossedDealsThreeAndTurnContinues() {
        Board board = new Board();
        Player player = new Player(5, 0);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 3);

        assertEquals(Board.TileType.SPIKE, board.getTile(2, 3));

        enemy.takeTurn(board, player);

        // Charge crossed (2,3): 30 - 3 = 27. No stun: the walk continued.
        assertEquals(27, enemy.getHealth());
        // Charge to (2,3); walk (3,3) [row tie, then col], ending at (3,2)
        // with all 3 AP spent (1 charge + 2 walks).
        assertEquals(3, enemy.getRow());
        assertEquals(2, enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
    }

    // Two spikes on the charge line: (1,0) placed, (2,0) also spiked — 6 total.
    @Test
    void twoSpikesCrossedDealsSix() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(1, 0, Board.TileType.SPIKE);
        board.setTile(2, 0, Board.TileType.SPIKE);

        enemy.takeTurn(board, player);

        assertEquals(24, enemy.getHealth());
        // Charge to (2,0); walk (3,0) [row tie] then (3,1) [col larger]: all 3 AP spent.
        assertEquals(3, enemy.getRow());
        assertEquals(1, enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
    }

    // --- Telegraph path equals executed path ---

    // The pure chargePath (what GamePanel draws as the telegraph) matches the
    // tiles the enemy actually enters during takeTurn's charge phase: with the
    // walk blocked by tables, the enemy ends on the last telegraph tile and
    // spends exactly the charge's 1 AP.
    @Test
    void telegraphPathEqualsExecutedPath() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(3, 0, Board.TileType.TABLE);
        board.setTile(2, 1, Board.TileType.TABLE);

        List<int[]> telegraph = enemy.chargePath(board, player.getRow(), player.getCol());
        assertEquals(2, telegraph.size());

        enemy.takeTurn(board, player);

        // Final position is the last tile of the telegraph (charge executed;
        // Dec 13 lateral: the blocked walk prowls away and back, ending on
        // the same tile): the telegraph was exactly the executed path.
        assertEquals(telegraph.get(telegraph.size() - 1)[0], enemy.getRow());
        assertEquals(telegraph.get(telegraph.size() - 1)[1], enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
    }

    // --- Walk after charge avoids spikes ---

    // The charge ends at (0,2) (coin at (0,2) is walkable). The next reducing
    // walk step (0,3) is spiked, and the row axis cannot reduce (same row).
    // Dec 13 lateral: instead of freezing, it slides DOWN off the row
    // (aligned-axis fallback: up is off-board, down is open), then closes via
    // (1,3). The spike is still never entered.
    @Test
    void walkAvoidsSpikes() {
        Board board = new Board();
        Player player = new Player(0, 4);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(0, 3, Board.TileType.SPIKE);

        enemy.takeTurn(board, player);

        // Charge entered (0,1),(0,2); the walk slid (1,2) then (1,3) around
        // the spiked (0,3), which it never entered.
        assertEquals(1, enemy.getRow());
        assertEquals(3, enemy.getCol());
        assertEquals(30, enemy.getHealth());
        assertEquals(20, player.getHealth());
        // 3 - 1 charge - 2 walks = 0 AP.
        assertEquals(0, enemy.getActionPoints());
    }

    // --- AP math is exact ---

    // 3 AP: 1 for the charge (2 tiles), 2 for two walk steps, 0 left, and the
    // enemy is still 2 away so it does not attack.
    @Test
    void apMathChargePlusWalksDeductsExactly() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeTurn(board, player);

        // Charge (1,0),(2,0); walk (3,0) [row tie first], then (3,1) [col larger].
        assertEquals(3, enemy.getRow());
        assertEquals(1, enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
        assertEquals(20, player.getHealth());
    }

    // 3 AP: 1 for the charge (1 tile, stops adjacent), 1 for the attack, 1 left.
    @Test
    void apMathChargePlusAttackDeductsExactly() {
        Board board = new Board();
        Player player = new Player(2, 0);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeTurn(board, player);

        assertEquals(1, enemy.getRow());
        assertEquals(0, enemy.getCol());
        // Amended Dec 14 (symmetric flanking): punch from above a DOWN-facing
        // player is a flank: 5+2 = 7 damage.
        assertEquals(13, player.getHealth());
        // 3 - 1 charge - 1 attack = 1 AP left.
        assertEquals(1, enemy.getActionPoints());
    }

    // --- Attack costs 1 AP and happens once per turn ---

    // Two consecutive adjacent turns: each refreshes to 3 AP, spends exactly 1
    // on the single attack, and leaves 2 — 5 damage each turn, never more.
    @Test
    void attackCostsOneAPAndHappensOncePerTurn() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        enemy.takeTurn(board, player);
        assertEquals(15, player.getHealth());
        assertEquals(2, enemy.getActionPoints());

        enemy.takeTurn(board, player);
        assertEquals(10, player.getHealth());
        assertEquals(2, enemy.getActionPoints());

        // Never moved while adjacent-attacking.
        assertEquals(5, enemy.getRow());
        assertEquals(4, enemy.getCol());
    }

    // --- Dead enemy does nothing ---

    // A dead Bouncer takes no turn: AP is not refreshed (stays 0), it does not
    // move, and it does not attack.
    @Test
    void deadEnemyDoesNothingAndKeepsZeroAP() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeDamage(30); // Bouncer starts at 30 HP; now dead

        enemy.takeTurn(board, player);

        assertEquals(0, enemy.getActionPoints());
        assertEquals(0, enemy.getRow());
        assertEquals(0, enemy.getCol());
        assertEquals(20, player.getHealth());
    }
}
