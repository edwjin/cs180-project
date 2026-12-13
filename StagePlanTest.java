import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * StagePlanTest class
 * Behavior tests for the StagePlan static registry that drives the three-stage
 * structure: the stage count and payout constants, the shared spawn constants,
 * and the per-stage lookups layoutFor, enemyTypeFor, and isFinalStage. Stages
 * are 1-based, so the lookups must reject anything outside [1, STAGE_COUNT]
 * with IllegalArgumentException. All tests run window-free: they only touch
 * StagePlan, Board, and Enemy, never GamePanel or any Swing component.
 *
 * @author Edward Jin
 * @version December 2026
 */
class StagePlanTest {

    // The exact three layouts the plan must return, restated here so the test
    // pins the data rather than reading it back from the same field.
    private static final char[][] STAGE_1 = {
            "..C....".toCharArray(),
            ".......".toCharArray(),
            ".T.S.T.".toCharArray(),
            ".......".toCharArray(),
            ".T.S.T.".toCharArray(),
            ".......".toCharArray(),
            "..C.C..".toCharArray()
    };
    private static final char[][] STAGE_2 = {
            "..C....".toCharArray(),
            ".......".toCharArray(),
            ".......".toCharArray(),
            ".T...T.".toCharArray(),
            ".......".toCharArray(),
            ".......".toCharArray(),
            "S.C...S".toCharArray()
    };
    private static final char[][] STAGE_3 = {
            ".......".toCharArray(),
            ".T...T.".toCharArray(),
            ".......".toCharArray(),
            ".......".toCharArray(),
            "..S....".toCharArray(),
            ".......".toCharArray(),
            ".C...C.".toCharArray()
    };

    // --- Constants ---

    @Test
    void stageCountAndPayout() {
        assertEquals(3, StagePlan.STAGE_COUNT);
        assertEquals(5, StagePlan.PAYOUT);
    }

    @Test
    void spawnConstants() {
        assertEquals(5, StagePlan.PLAYER_SPAWN_ROW);
        assertEquals(3, StagePlan.PLAYER_SPAWN_COL);
        assertEquals(1, StagePlan.ENEMY_SPAWN_ROW);
        assertEquals(3, StagePlan.ENEMY_SPAWN_COL);
    }

    // --- layoutFor: the exact per-stage grids ---

    @Test
    void layoutForStageOne() {
        assertArrayEquals(STAGE_1, StagePlan.layoutFor(1));
    }

    @Test
    void layoutForStageTwo() {
        assertArrayEquals(STAGE_2, StagePlan.layoutFor(2));
    }

    @Test
    void layoutForStageThree() {
        assertArrayEquals(STAGE_3, StagePlan.layoutFor(3));
    }

    // Each layout is 7 rows of 7 chars, matching Board.SIZE.
    @Test
    void everyLayoutIsSevenBySeven() {
        for (int stage = 1; stage <= StagePlan.STAGE_COUNT; stage++) {
            char[][] layout = StagePlan.layoutFor(stage);
            assertEquals(Board.SIZE, layout.length);
            for (char[] row : layout) {
                assertEquals(Board.SIZE, row.length);
            }
        }
    }

    // layoutFor returns a copy: mutating it must not affect a later call.
    @Test
    void layoutForReturnsDefensiveCopy() {
        char[][] first = StagePlan.layoutFor(1);
        first[0][0] = 'Z';
        char[][] second = StagePlan.layoutFor(1);
        assertEquals('.', second[0][0]);
    }

    // A layout feeds straight into the Board(char[][]) constructor.
    @Test
    void layoutBuildsBoardWithMappedTiles() {
        Board board = new Board(StagePlan.layoutFor(3));
        // Stage 3 spike at row 4 col 2; tables at (1,1) and (1,5); coins at (6,1) and (6,5).
        assertEquals(Board.TileType.SPIKE, board.getTile(4, 2));
        assertEquals(Board.TileType.TABLE, board.getTile(1, 1));
        assertEquals(Board.TileType.TABLE, board.getTile(1, 5));
        assertEquals(Board.TileType.COIN, board.getTile(6, 1));
        assertEquals(Board.TileType.COIN, board.getTile(6, 5));
        assertEquals(Board.TileType.FLOOR, board.getTile(0, 0));
    }

    // --- enemyTypeFor ---

    @Test
    void enemyTypeForStages() {
        assertEquals(Enemy.EnemyType.BOUNCER, StagePlan.enemyTypeFor(1));
        assertEquals(Enemy.EnemyType.SLINGER, StagePlan.enemyTypeFor(2));
        assertEquals(Enemy.EnemyType.DEALER, StagePlan.enemyTypeFor(3));
    }

    // --- isFinalStage ---

    @Test
    void onlyStageThreeIsFinal() {
        assertFalse(StagePlan.isFinalStage(1));
        assertFalse(StagePlan.isFinalStage(2));
        assertTrue(StagePlan.isFinalStage(3));
    }

    // --- Out-of-range stage numbers throw ---

    @Test
    void layoutForRejectsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> StagePlan.layoutFor(0));
        assertThrows(IllegalArgumentException.class, () -> StagePlan.layoutFor(4));
    }

    @Test
    void enemyTypeForRejectsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> StagePlan.enemyTypeFor(0));
        assertThrows(IllegalArgumentException.class, () -> StagePlan.enemyTypeFor(4));
    }

    @Test
    void isFinalStageRejectsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> StagePlan.isFinalStage(0));
        assertThrows(IllegalArgumentException.class, () -> StagePlan.isFinalStage(4));
    }
}
