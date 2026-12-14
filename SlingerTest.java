import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * SlingerTest class
 * Behavior tests for the Slinger's takeTurn AI (v2, Dec 13): a 1-AP snipe
 * that fires when the Slinger shares the player's row or column with no
 * table between (tables block line of sight entirely; no range limit; damage
 * = preset attack 3); when not aligned, a 1- or 2-step reposition-to-fire
 * walk (legal steps avoid spikes and the player's tile and never end at
 * Manhattan distance 1; fewest steps first, up/down/left/right order), then
 * the snipe fires; then 1-AP-per-step flee movement that maximizes the
 * resulting
 * Manhattan distance (in bounds, not a table, never the player's tile, row
 * wins ties). Spikes are skipped EXCEPT when every non-spike step ends
 * orthogonally adjacent (then the best spike step is taken, dealing 3 damage
 * via the same charge spike-damage path). Cornered (no step strictly increases
 * distance) = hold, no AP spent. All tests run window-free: they only use
 * Enemy, Player, and Board, never GamePanel or any Swing component. Extra
 * obstacles are placed with Board.setTile at coordinates that are plain floor
 * in the default layout.
 *
 * @author Edward Jin
 * @version December 2026
 */
class SlingerTest {

    // Manhattan distance between two board positions.
    private static int manhattan(int r1, int c1, int r2, int c2) {
        return Math.abs(r1 - r2) + Math.abs(c1 - c2);
    }

    // --- Aligned and clear: snipe fires for 3, once per turn ---

    // Slinger (0,0), player (0,3): same row, clear line (0,1),(0,2). Table at
    // (1,0) corners the Slinger so flee is blocked. Two aligned turns each deal
    // exactly 3: 20 -> 17 -> 14.
    @Test
    void alignedClearSnipesForThreeOncePerTurn() {
        Board board = new Board();
        Player player = new Player(0, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 0, 0);

        board.setTile(1, 0, Board.TileType.TABLE); // corner the flee

        enemy.takeTurn(board, player);
        assertEquals(17, player.getHealth());
        assertEquals(2, enemy.getActionPoints()); // 3 - 1 snipe = 2 (flee cornered)

        enemy.takeTurn(board, player);
        assertEquals(14, player.getHealth()); // 17 - 3 = 14
        assertEquals(2, enemy.getActionPoints()); // refresh to 3, snipe 1 = 2

        // Never moved (cornered).
        assertEquals(0, enemy.getRow());
        assertEquals(0, enemy.getCol());
    }

    // --- Not aligned: v2 repositions two steps, then fires ---

    // Slinger (3,0), player (5,3): not aligned. v2 (Dec 13 - this pin amended
    // from the v1 "no snipe, pure flee" behavior it was frozen on): the plan
    // is (4,0),(5,0) - the only 2-step walk ending on a clear line (row 5,
    // tiles (5,1),(5,2) are floor). The snipe fires for 3; no AP left to flee.
    @Test
    void notAlignedRepositionsTwoStepsThenFires() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 3, 0);

        enemy.takeTurn(board, player);

        // Reposition + snipe: player took 3.
        assertEquals(17, player.getHealth());
        // Walked the plan to (5,0).
        assertEquals(5, enemy.getRow());
        assertEquals(0, enemy.getCol());
        // 3 - 2 steps - 1 snipe = 0 AP (no flee possible).
        assertEquals(0, enemy.getActionPoints());
        // Never touched a spike.
        assertEquals(14, enemy.getHealth());
    }

    // --- Flee avoids spikes when safe steps exist ---

    // Slinger (3,0), player (5,0): same column, snipe fires (line [(4,0)]).
    // Spike at (2,0) would be the "up" flee direction, but (3,1) is a safe step
    // that also increases distance, so the Slinger takes the safe step and
    // never enters the spike. Slinger HP stays 14.
    @Test
    void fleeAvoidsSpikesWhenSafeStepsExist() {
        Board board = new Board();
        Player player = new Player(5, 0);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 3, 0);

        board.setTile(2, 0, Board.TileType.SPIKE);

        enemy.takeTurn(board, player);

        // Snipe fired (same column, clear line): player took 3.
        assertEquals(17, player.getHealth());
        // Slinger avoided the spike: HP unchanged.
        assertEquals(14, enemy.getHealth());
        // Flee 1: (3,1) [safe, dist 3] not (2,0) [spike, dist 3].
        // Flee 2: (2,1) [safe, dist 4].
        assertEquals(2, enemy.getRow());
        assertEquals(1, enemy.getCol());
        // 3 - 1 snipe - 2 flee = 0 AP.
        assertEquals(0, enemy.getActionPoints());
    }

    // --- Spike-over-adjacency exception ---

    // Slinger (3,3), player (5,3): same column but table at (4,3) blocks the
    // snipe line (empty). Tables at (3,2) and (3,4) block all safe flee steps.
    // The only increasing step is the spike at (2,3) [default layout], so the
    // spike exception fires: Slinger takes the spike, HP 14 -> 11.
    @Test
    void spikeOverAdjacencyExceptionTakesSpike() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 3, 3);

        // (4,3) is already a table in the default layout; block the columns.
        board.setTile(3, 2, Board.TileType.TABLE);
        board.setTile(3, 4, Board.TileType.TABLE);

        enemy.takeTurn(board, player);

        // No snipe (table at (4,3) blocks the line).
        assertEquals(20, player.getHealth());
        // Spike exception: Slinger entered (2,3) spike, took 3 damage.
        assertEquals(11, enemy.getHealth());
        // 3 - 3 flee = 0 AP (first flee was the spike step, then 2 more).
        assertEquals(0, enemy.getActionPoints());
        // First flee step was the spike at (2,3); subsequent safe steps to (1,3),(0,3).
        assertEquals(0, enemy.getRow());
        assertEquals(3, enemy.getCol());
    }

    // --- Spike exception can kill the Slinger: a corpse must not keep fleeing ---

    // Same layout as the spike-over-adjacency exception, but the Slinger is
    // pre-damaged to 3 HP. Its only increasing flee step is the spike at (2,3);
    // the spike exception applies and the Slinger takes 3 damage on it, dying
    // (HP 0). The flee loop must stop on the dead Slinger (isAlive guard in
    // doFleeStep) rather than continuing to move as a corpse. It stays exactly
    // where it died on the spike and spends only that one lethal flee step.
    @Test
    void spikeFleeThatKillsTheSlingerStopsCorpsesDoNotFlee() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 3, 3);

        board.setTile(3, 2, Board.TileType.TABLE);
        board.setTile(3, 4, Board.TileType.TABLE);

        enemy.takeDamage(11); // 14 - 11 = 3 HP
        assertEquals(3, enemy.getHealth());

        enemy.takeTurn(board, player);

        // No snipe (table at (4,3) blocks the line).
        assertEquals(20, player.getHealth());
        // The lethal spike step dropped it to 0: it died on the spike.
        assertEquals(0, enemy.getHealth());
        assertFalse(enemy.isAlive());
        // It is exactly where it died — the corpse did not keep fleeing.
        assertEquals(2, enemy.getRow());
        assertEquals(3, enemy.getCol());
        // Only the one lethal flee step spent AP: 3 - 1 = 2 remain.
        assertEquals(2, enemy.getActionPoints());
    }

    // --- Table between: no snipe, empty line ---

    // Slinger (0,3), player (5,3): same column, but table at (4,3) in the
    // default layout blocks line of sight. snipeLine is empty, no snipe fires.
    @Test
    void tableBetweenMeansNoSnipeAndEmptyLine() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 0, 3);

        // Verify the line is empty (table blocks).
        List<int[]> line = enemy.snipeLine(board, player.getRow(), player.getCol());
        assertTrue(line.isEmpty());

        enemy.takeTurn(board, player);

        // No snipe: player HP unchanged.
        assertEquals(20, player.getHealth());
        // Slinger HP unchanged (no spike entered).
        assertEquals(14, enemy.getHealth());
        // All 3 AP on flee (no snipe cost).
        assertEquals(0, enemy.getActionPoints());
    }

    // --- Cornered: holds, no AP spent on flee ---

    // Slinger (0,0), player (0,3): same row, clear line. Table at (1,0) blocks
    // the only increasing flee direction. After the snipe (1 AP), the flee is
    // cornered: no AP spent, Slinger stays at (0,0). End AP = 2.
    @Test
    void corneredHoldsNoAPSpentOnFlee() {
        Board board = new Board();
        Player player = new Player(0, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 0, 0);

        board.setTile(1, 0, Board.TileType.TABLE);

        enemy.takeTurn(board, player);

        // Snipe fired: player took 3.
        assertEquals(17, player.getHealth());
        // Cornered: Slinger did not move.
        assertEquals(0, enemy.getRow());
        assertEquals(0, enemy.getCol());
        // 3 - 1 snipe = 2 AP remain (flee spent nothing).
        assertEquals(2, enemy.getActionPoints());
    }

    // --- AP math: 2-step reposition + snipe spends exactly 3 AP ---

    // Slinger (3,0), player (5,3): v2 (Dec 13 - amended from the v1
    // "no snipe, three flee steps" pin). Plan (4,0),(5,0) then snipe:
    // 3 - 1 - 1 - 1 = 0 AP, player takes 3.
    @Test
    void apMathTwoRepositionStepsPlusSnipe() {
        Board board = new Board();
        Player player = new Player(5, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 3, 0);

        enemy.takeTurn(board, player);

        assertEquals(0, enemy.getActionPoints());
        assertEquals(17, player.getHealth());
        assertEquals(5, enemy.getRow());
        assertEquals(0, enemy.getCol());
    }

    // --- v2: one-step reposition, fires, then flees with the leftover AP ---

    // Slinger (3,3), player (1,4): not aligned. Up is a spike, down is a
    // table, left aligns nowhere; one step right to (3,4) shares the player's
    // column with a clear line through (2,4). Snipe fires for 3 (1 step + 1
    // snipe = 2 AP), then the leftover 1 AP flees: from (3,4) the only
    // distance-increasing step is down to (4,4).
    @Test
    void oneStepRepositionThenFireThenFleeLeftover() {
        Board board = new Board();
        Player player = new Player(1, 4);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 3, 3);

        enemy.takeTurn(board, player);

        assertEquals(17, player.getHealth());
        assertEquals(4, enemy.getRow());
        assertEquals(4, enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
        assertEquals(14, enemy.getHealth());
    }

    // --- v2: never steps into melee range to shoot ---

    // Slinger (3,3), player (4,4): the only aligned 1-step tile is (3,4)
    // (the player's column), but it sits at Manhattan distance 1 - doubly
    // excluded, since reposition steps never end adjacent AND a snipe line
    // excludes both endpoints so an adjacent "line" is empty anyway. Every
    // other step is blocked (spike up, table down) or aligns nowhere, and
    // the only 2-step line (row 4 from (4,2)) is blocked by the table at
    // (4,3). No plan: pure flee, no snipe.
    @Test
    void noRepositionIntoMeleeRange() {
        Board board = new Board();
        Player player = new Player(4, 4);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 3, 3);

        enemy.takeTurn(board, player);

        // No snipe ever fired.
        assertEquals(20, player.getHealth());
        // Pure flee ran instead: three distance-increasing steps up/left.
        assertEquals(1, enemy.getRow());
        assertEquals(2, enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
        assertEquals(14, enemy.getHealth());
    }

    // --- AP math: snipe + two flee steps ---

    // Slinger (3,0), player (5,0): same column, snipe fires (1 AP). Two flee
    // steps (2 AP). End AP = 0.
    @Test
    void apMathSnipePlusTwoFleeSteps() {
        Board board = new Board();
        Player player = new Player(5, 0);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 3, 0);

        enemy.takeTurn(board, player);

        assertEquals(0, enemy.getActionPoints());
        assertEquals(17, player.getHealth());
        assertEquals(14, enemy.getHealth());
    }

    // --- Telegraph equals execution: snipeLine matches, flee blocked ---

    // Slinger (0,3), player (3,3): same column, snipeLine = [(1,3),(2,3)].
    // Tables at (0,2) and (0,4) block all increasing flee steps, so the Slinger
    // snipes and then holds. The telegraph line is non-empty and the snipe
    // fires: player takes exactly 3.
    @Test
    void telegraphEqualsExecutionFleeBlocked() {
        Board board = new Board();
        Player player = new Player(3, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 0, 3);

        // Capture the telegraph (what GamePanel would draw).
        List<int[]> line = enemy.snipeLine(board, player.getRow(), player.getCol());
        assertEquals(2, line.size());
        assertEquals(1, line.get(0)[0]);
        assertEquals(3, line.get(0)[1]);
        assertEquals(2, line.get(1)[0]);
        assertEquals(3, line.get(1)[1]);

        // Block flee: tables at (0,2) and (0,4).
        board.setTile(0, 2, Board.TileType.TABLE);
        board.setTile(0, 4, Board.TileType.TABLE);

        enemy.takeTurn(board, player);

        // Snipe fired (line was non-empty): player took 3.
        assertEquals(17, player.getHealth());
        // Flee cornered: Slinger did not move.
        assertEquals(0, enemy.getRow());
        assertEquals(3, enemy.getCol());
        // 3 - 1 snipe = 2 AP remain.
        assertEquals(2, enemy.getActionPoints());
    }

    // --- Dead Slinger does nothing ---

    // A dead Slinger takes no turn: no snipe, no flee, AP not refreshed.
    @Test
    void deadSlingerDoesNothing() {
        Board board = new Board();
        Player player = new Player(3, 3);
        Enemy enemy = new Enemy(Enemy.EnemyType.SLINGER, 0, 3);

        enemy.takeDamage(14); // Slinger starts at 14 HP; now dead
        int rowBefore = enemy.getRow();
        int colBefore = enemy.getCol();

        enemy.takeTurn(board, player);

        assertEquals(20, player.getHealth());
        assertEquals(rowBefore, enemy.getRow());
        assertEquals(colBefore, enemy.getCol());
        assertEquals(0, enemy.getActionPoints());
    }
}
