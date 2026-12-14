/*
 * Formerly frozen. The freeze policy expired with the assignment (Dec 13);
 * pins may now be amended as designs improve. The boxed-corner stay pin
 * (bothAxesBlockedByTablesMeansStay) still holds under the lateral-walk
 * fallback: it fires only when NO neighbor is walkable.
 */
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * BouncerAITest class
 * Behavior tests for the Bouncer's takeTurn AI, run each time the player ends
 * their turn (GamePanel's Enter path calls enemy.takeTurn between endTurn and
 * startTurn). The turn now runs a 3-AP economy: a 1-AP charge of 2 straight
 * tiles along the farthest axis (row wins ties; the player's tile is
 * impassable and halts it, with no adjacency stop), then 1-AP walk steps
 * (larger-gap axis, row wins ties, spikes avoided), then a 1-AP attack when
 * adjacent. Covers: the Bouncer closes Manhattan distance by several tiles in
 * one turn (charge + walk); orthogonally adjacent it attacks for its preset
 * damage (5) and does not move; it attacks once per turn (two adjacent turns
 * deal 5 then 5); tables stop the charge and block the reducing walk move so
 * it takes the other reducing axis or stays; the charge is not steered around
 * spikes (each spike crossed deals 3 to the Bouncer); when both axes reduce it
 * takes the larger-gap axis with the row axis winning ties; and a dead enemy
 * neither moves nor attacks. Pins superseded by the AP economy and the 2-tile
 * charge are updated in place with a comment; pins that still hold are
 * unchanged. All tests run window-free: they only use Enemy, Player, and
 * Board, never GamePanel or any Swing component. Extra obstacles are placed
 * with Board.setTile at coordinates that are plain floor in the default layout.
 *
 * @author Edward Jin
 * @version December 2026
 */
class BouncerAITest {

    // Manhattan distance between two board positions.
    private static int manhattan(int r1, int c1, int r2, int c2) {
        return Math.abs(r1 - r2) + Math.abs(c1 - c2);
    }

    // --- Far away: exactly one Manhattan closer ---

    // PIN SUPERSEDED by the 2-tile charge + 3 AP: far from the player the
    // Bouncer now closes the Manhattan gap by 4 in one turn (2 charge tiles on
    // the row axis, then 2 walk steps), not 1.
    @Test
    void farAwayBouncerClosesDistanceByChargePlusWalk() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        int before = manhattan(enemy.getRow(), enemy.getCol(), player.getRow(), player.getCol());
        enemy.takeTurn(board, player);
        int after = manhattan(enemy.getRow(), enemy.getCol(), player.getRow(), player.getCol());

        assertEquals(before - 4, after);
    }

    // PIN SUPERSEDED by the 2-tile charge + walk: the closing move is no longer
    // a single step. Player (5,3), enemy (0,0): row gap 5 > col gap 3, so the
    // charge takes two row tiles (1,0),(2,0) and the walk takes (3,0) [row tie]
    // then (3,1) [col gap larger], ending at (3,1).
    @Test
    void farAwayBouncerStepsAlongLargerGapAxis() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeTurn(board, player);

        assertEquals(3, enemy.getRow());
        assertEquals(1, enemy.getCol());
    }

    // --- Adjacent: attack, no move ---

    // Orthogonally adjacent: the Bouncer attacks for 5 and leaves its square.
    @Test
    void adjacentBouncerAttacksForFiveAndDoesNotMove() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        int rowBefore = enemy.getRow();
        int colBefore = enemy.getCol();

        enemy.takeTurn(board, player);

        assertEquals(15, player.getHealth());
        assertEquals(rowBefore, enemy.getRow());
        assertEquals(colBefore, enemy.getCol());
    }

    // Two adjacent turns each deal one attack: 20 -> 15 -> 10 (once per turn).
    @Test
    void twoAdjacentTurnsDealOneAttackEach() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 2);

        enemy.takeTurn(board, player);
        assertEquals(15, player.getHealth());
        int rowAfterFirst = enemy.getRow();
        int colAfterFirst = enemy.getCol();

        enemy.takeTurn(board, player);
        assertEquals(10, player.getHealth());

        // Never moves while adjacent-attacking.
        assertEquals(rowAfterFirst, enemy.getRow());
        assertEquals(colAfterFirst, enemy.getCol());
    }

    // --- Table in the way: other axis or stay, never enters the table ---

    // PIN SUPERSEDED by the AP economy: the table still blocks the preferred
    // (row) axis, and the Bouncer still falls back to the other reducing axis,
    // but now it spends its remaining AP on further reducing walks. Player
    // (5,3), enemy (0,0): the table at (1,0) kills the 2-tile charge (first
    // tile illegal, so it is skipped); the walk falls back to the column axis
    // (0,1), then (0,2), then back to the row axis (1,2), spending all 3 AP.
    @Test
    void tableBlockingPreferredAxisFallsBackToOtherReducingAxis() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(1, 0, Board.TileType.TABLE);

        enemy.takeTurn(board, player);

        assertEquals(1, enemy.getRow());
        assertEquals(2, enemy.getCol());
        // It never entered the table.
        assertEquals(Board.TileType.FLOOR, board.getTile(enemy.getRow(), enemy.getCol()));
    }

    // When both reducing axes are blocked by tables, the Bouncer stays put.
    // Player (5,3), enemy (0,0): block the row step (1,0) and the column step
    // (0,1). Neither reducing move is legal, so it does not move.
    @Test
    void bothAxesBlockedByTablesMeansStay() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(1, 0, Board.TileType.TABLE);
        board.setTile(0, 1, Board.TileType.TABLE);

        enemy.takeTurn(board, player);

        assertEquals(0, enemy.getRow());
        assertEquals(0, enemy.getCol());
    }

    // --- Spike on the reducing path: other axis or stay, never enters spike ---

    // PIN SUPERSEDED by the charge: the Bouncer's charge is NOT steered around
    // spikes. The spike at (1,0) is crossed for 3 damage (HP 30 -> 27), the
    // charge continues to (2,0), and the walk continues on (3,0),(3,1), using
    // all 3 AP. Spike avoidance applies to the walk phase only.
    @Test
    void spikeBlockingPreferredAxisFallsBackToOtherReducingAxis() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(1, 0, Board.TileType.SPIKE);

        enemy.takeTurn(board, player);

        assertEquals(3, enemy.getRow());
        assertEquals(1, enemy.getCol());
        // The charge crossed the spiked (1,0): 30 - 3 = 27.
        assertEquals(27, enemy.getHealth());
    }

    // PIN SUPERSEDED by the charge: when the only reducing axis is spiked, the
    // Bouncer no longer stays. Its charge crosses the spiked (1,3) and the
    // default-layout spike at (2,3) for 6 total damage (HP 30 -> 24), then its
    // walk continues to (3,3) before the table at (4,3) stops it.
    @Test
    void spikeOnOnlyReducingAxisMeansStay() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 3);

        board.setTile(1, 3, Board.TileType.SPIKE);

        enemy.takeTurn(board, player);

        // Dec 13 lateral: after walking to (3,3), the default spike at (4,3)
        // blocks the only reducing step, so it slides LEFT (aligned-column
        // fallback) to (3,2) instead of freezing.
        assertEquals(3, enemy.getRow());
        assertEquals(2, enemy.getCol());
        // The charge crossed two spikes: 30 - 3 - 3 = 24.
        assertEquals(24, enemy.getHealth());
        // The spiked tile was entered and is still a spike.
        assertEquals(Board.TileType.SPIKE, board.getTile(1, 3));
    }

    // --- Larger-gap axis and tiebreak ---

    // PIN SUPERSEDED by the AP economy: both axes still reduce and the Bouncer
    // still takes the larger-gap axis first — now as its 2-tile charge. Player
    // (4,1), enemy (0,0): row gap 4 > col gap 1, so the charge takes (1,0),
    // (2,0) on the row axis, and the walk continues (3,0),(4,0) on it too,
    // spending all 3 AP and ending at (4,0).
    @Test
    void bothAxesReduceTakesLargerGapAxis() {
        Board board = new Board();
        Player player = new Player(4, 1);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeTurn(board, player);

        assertEquals(4, enemy.getRow());
        assertEquals(0, enemy.getCol());
    }

    // PIN SUPERSEDED by the AP economy: equal gaps (tie) still deterministically
    // prefer the row axis for the charge. Player (3,3), enemy (0,0): row gap 3
    // == col gap 3, so the charge takes (1,0),(2,0) on the row axis and the
    // walk takes (2,1),(2,2) on the column axis, spending all 3 AP and ending
    // at (2,2).
    @Test
    void equalGapTiebreakPrefersRowAxis() {
        Board board = new Board();
        Player player = new Player(3, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeTurn(board, player);

        assertEquals(2, enemy.getRow());
        assertEquals(2, enemy.getCol());
    }

    // --- Lateral fallback (Bundle B, Dec 13): slides around blockers ---

    // Player (5,3), enemy (0,3): same column, but the table at (1,3) blocks
    // the approach and the whole charge. The Bouncer no longer freezes: it
    // slides LEFT (lateral on the aligned column, fixed order left then
    // right; Manhattan 5 -> 6 is intended), then the walk resumes reducing
    // via (1,2),(2,2). Ends at (2,2) with all 3 AP spent, HP untouched.
    @Test
    void alignedWithBlockedApproachSlidesSideways() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 3);

        board.setTile(1, 3, Board.TileType.TABLE);

        enemy.takeTurn(board, player);

        assertEquals(2, enemy.getRow());
        assertEquals(2, enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
        assertEquals(30, enemy.getHealth());
        // It never entered the table.
        assertEquals(Board.TileType.TABLE, board.getTile(1, 3));
    }

    // A dead Bouncer does nothing: no movement and no attack.
    @Test
    void deadEnemyDoesNotMoveOrAttack() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeDamage(30); // Bouncer starts at 30 HP; now dead
        int rowBefore = enemy.getRow();
        int colBefore = enemy.getCol();

        enemy.takeTurn(board, player);

        assertEquals(20, player.getHealth());
        assertEquals(rowBefore, enemy.getRow());
        assertEquals(colBefore, enemy.getCol());
    }

    // A dead Bouncer adjacent to the player also does nothing: no attack.
    @Test
    void deadAdjacentEnemyDoesNotAttack() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 5, 4);

        enemy.takeDamage(30);

        enemy.takeTurn(board, player);

        assertEquals(20, player.getHealth());
        assertEquals(5, enemy.getRow());
        assertEquals(4, enemy.getCol());
    }
}
