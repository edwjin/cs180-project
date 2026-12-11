import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * BouncerAITest class
 * Behavior tests for the Bouncer's takeTurn AI, the single action the enemy
 * performs each time the player ends their turn (GamePanel's Enter path calls
 * enemy.takeTurn between endTurn and startTurn). Covers: far from the player
 * the Bouncer closes Manhattan distance by exactly one; orthogonally adjacent
 * it attacks for its preset damage (5) and does not move; it attacks once per
 * turn (two adjacent turns deal 5 then 5); tables block the reducing move so it
 * takes the other reducing axis or stays; spikes are avoided by the AI (takes
 * the other reducing axis, or stays when only the spiked axis reduces); when
 * both axes reduce it takes the larger-gap axis with the row axis winning ties;
 * and a dead enemy neither moves nor attacks. All tests run window-free: they
 * only use Enemy, Player, and Board, never GamePanel or any Swing component.
 * Extra obstacles are placed with Board.setTile at coordinates that are plain
 * floor in the default layout.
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

    // A Bouncer far from the player closes the Manhattan gap by exactly one.
    @Test
    void farAwayBouncerClosesDistanceByExactlyOne() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        int before = manhattan(enemy.getRow(), enemy.getCol(), player.getRow(), player.getCol());
        enemy.takeTurn(board, player);
        int after = manhattan(enemy.getRow(), enemy.getCol(), player.getRow(), player.getCol());

        assertEquals(before - 1, after);
    }

    // The closing move is single-step toward the player along the larger axis.
    // Player (5,3), enemy (0,0): row gap 5 > col gap 3, so it steps row first.
    @Test
    void farAwayBouncerStepsAlongLargerGapAxis() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeTurn(board, player);

        assertEquals(1, enemy.getRow());
        assertEquals(0, enemy.getCol());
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

    // When the preferred (larger-gap) axis is blocked by a table, the Bouncer
    // takes the other reducing axis instead. Player (5,3), enemy (0,0): row gap
    // 5 > col gap 3, so it prefers row; block row with a table at (1,0) and it
    // should step onto (0,1) along the column axis.
    @Test
    void tableBlockingPreferredAxisFallsBackToOtherReducingAxis() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(1, 0, Board.TileType.TABLE);

        enemy.takeTurn(board, player);

        assertEquals(0, enemy.getRow());
        assertEquals(1, enemy.getCol());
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

    // When the preferred axis is blocked by a spike and the other axis also
    // reduces distance, the Bouncer takes the other axis. Player (5,3), enemy
    // (0,0): row gap 5 preferred; spike at (1,0) forces the column step to (0,1).
    @Test
    void spikeBlockingPreferredAxisFallsBackToOtherReducingAxis() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        board.setTile(1, 0, Board.TileType.SPIKE);

        enemy.takeTurn(board, player);

        assertEquals(0, enemy.getRow());
        assertEquals(1, enemy.getCol());
        // It never entered the spike.
        assertEquals(Board.TileType.FLOOR, board.getTile(enemy.getRow(), enemy.getCol()));
    }

    // When the only reducing move lands on a spike, the Bouncer stays rather
    // than take spike damage. Player (5,3), enemy (0,3): same column, so only
    // the row axis reduces distance; spike that row step at (1,3).
    @Test
    void spikeOnOnlyReducingAxisMeansStay() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 3);

        board.setTile(1, 3, Board.TileType.SPIKE);

        enemy.takeTurn(board, player);

        // The only reducing move was spiked, so the enemy does not move.
        assertEquals(0, enemy.getRow());
        assertEquals(3, enemy.getCol());
        // The spike is still there (the AI avoided it; spike was never entered).
        assertEquals(Board.TileType.SPIKE, board.getTile(1, 3));
    }

    // --- Larger-gap axis and tiebreak ---

    // Both axes reduce distance; the Bouncer takes the axis with the larger gap.
    // Player (4,1), enemy (0,0): row gap 4 > col gap 1, so it steps row to (1,0).
    @Test
    void bothAxesReduceTakesLargerGapAxis() {
        Board board = new Board();
        Player player = new Player(4, 1);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeTurn(board, player);

        assertEquals(1, enemy.getRow());
        assertEquals(0, enemy.getCol());
    }

    // Equal gaps (tie): the Bouncer deterministically prefers the row axis.
    // Player (3,3), enemy (0,0): row gap 3 == col gap 3, tie broken toward row.
    @Test
    void equalGapTiebreakPrefersRowAxis() {
        Board board = new Board();
        Player player = new Player(3, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.BOUNCER, 0, 0);

        enemy.takeTurn(board, player);

        assertEquals(1, enemy.getRow());
        assertEquals(0, enemy.getCol());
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
