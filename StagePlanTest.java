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
    void scriptedCountAndPayout() {
        assertEquals(6, StagePlan.SCRIPTED_COUNT);
        assertEquals(6, StagePlan.RUN_COMPLETE_FLOOR);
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
        for (int stage = 1; stage <= StagePlan.SCRIPTED_COUNT; stage++) {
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

    // --- enemyTypeFor: the trio cycles, every third floor is the Dealer ---

    @Test
    void enemyTypeForStages() {
        assertEquals(Enemy.EnemyType.BOUNCER, StagePlan.enemyTypeFor(1));
        assertEquals(Enemy.EnemyType.SLINGER, StagePlan.enemyTypeFor(2));
        assertEquals(Enemy.EnemyType.DEALER, StagePlan.enemyTypeFor(3));
        assertEquals(Enemy.EnemyType.BOUNCER, StagePlan.enemyTypeFor(4));
        assertEquals(Enemy.EnemyType.SLINGER, StagePlan.enemyTypeFor(5));
        assertEquals(Enemy.EnemyType.DEALER, StagePlan.enemyTypeFor(6));
        assertEquals(Enemy.EnemyType.BOUNCER, StagePlan.enemyTypeFor(7));
        assertEquals(Enemy.EnemyType.SLINGER, StagePlan.enemyTypeFor(8));
        assertEquals(Enemy.EnemyType.DEALER, StagePlan.enemyTypeFor(9));
    }

    // --- statBonusFor ---

    @Test
    void statBonusesFollowTheLockedCurve() {
        assertArrayEquals(new int[] {0, 0}, StagePlan.statBonusFor(1));
        assertArrayEquals(new int[] {0, 0}, StagePlan.statBonusFor(3));
        assertArrayEquals(new int[] {4, 1}, StagePlan.statBonusFor(4));
        assertArrayEquals(new int[] {2, 1}, StagePlan.statBonusFor(5));
        assertArrayEquals(new int[] {8, 1}, StagePlan.statBonusFor(6));
        // Generated laps: 7-9 -> +4/+1 (Dealer floor 9 gets the +4 boss bump),
        // 10-12 -> +8/+2.
        assertArrayEquals(new int[] {4, 1}, StagePlan.statBonusFor(7));
        assertArrayEquals(new int[] {8, 1}, StagePlan.statBonusFor(9));
        assertArrayEquals(new int[] {8, 2}, StagePlan.statBonusFor(10));
        assertArrayEquals(new int[] {12, 2}, StagePlan.statBonusFor(12));
    }

    // --- isFinalStage: only floor 6 carries the run-complete banner ---

    @Test
    void onlyFloorSixIsFinal() {
        assertFalse(StagePlan.isFinalStage(1));
        assertFalse(StagePlan.isFinalStage(3));
        assertTrue(StagePlan.isFinalStage(6));
        assertFalse(StagePlan.isFinalStage(7));
    }

    // --- Generated floors (7+): deterministic and always playable ---

    @Test
    void generatedLayoutIsDeterministicPerFloor() {
        assertArrayEquals(StagePlan.layoutFor(7), StagePlan.layoutFor(7));
        assertArrayEquals(StagePlan.layoutFor(12), StagePlan.layoutFor(12));
    }

    // Spawns and the preferred stairs cell stay plain floor on every floor.
    @Test
    void generatedFloorsKeepReservedCellsClear() {
        for (int floor = 7; floor <= 40; floor++) {
            char[][] layout = StagePlan.layoutFor(floor);
            assertEquals('.', layout[StagePlan.PLAYER_SPAWN_ROW][StagePlan.PLAYER_SPAWN_COL]);
            assertEquals('.', layout[StagePlan.ENEMY_SPAWN_ROW][StagePlan.ENEMY_SPAWN_COL]);
            assertEquals('.', layout[0][3]);
        }
    }

    // --- Irregular silhouettes (Dec 13): every generated floor carves ---

    @Test
    void generatedFloorsCarveVoidSilhouettes() {
        for (int floor = 7; floor <= 40; floor++) {
            int voids = 0;
            for (char[] row : StagePlan.layoutFor(floor)) {
                for (char c : row) {
                    if (c == '#') {
                        voids++;
                    }
                }
            }
            assertTrue(voids >= 2, "floor " + floor + " carved only " + voids);
        }
    }

    // Spawn, enemy spawn, and stairs stay mutually reachable on every
    // generated floor (the generator's connectivity gate).
    @Test
    void generatedFloorsStayConnected() {
        for (int floor = 7; floor <= 40; floor++) {
            Board board = new Board(StagePlan.layoutFor(floor));
            assertTrue(Pathfind.shortestPath(board,
                    StagePlan.PLAYER_SPAWN_ROW, StagePlan.PLAYER_SPAWN_COL,
                    StagePlan.ENEMY_SPAWN_ROW, StagePlan.ENEMY_SPAWN_COL,
                    -1, -1).size() > 0, "floor " + floor + " spawn unreachable");
            assertTrue(Pathfind.shortestPath(board,
                    StagePlan.PLAYER_SPAWN_ROW, StagePlan.PLAYER_SPAWN_COL,
                    0, 3, -1, -1).size() > 0, "floor " + floor + " stairs unreachable");
        }
    }

    // --- stairsFor: the scripted floors all open at (0, 3) ---

    @Test
    void stairsOpenAtTopMiddleOnScriptedFloors() {
        for (int floor = 1; floor <= StagePlan.SCRIPTED_COUNT; floor++) {
            assertArrayEquals(new int[] {0, 3}, StagePlan.stairsFor(floor));
        }
    }

    // Generated floors keep (0,3) clear, so stairs always open there too.
    @Test
    void stairsOpenAtTopMiddleOnGeneratedFloors() {
        for (int floor = 7; floor <= 40; floor++) {
            assertArrayEquals(new int[] {0, 3}, StagePlan.stairsFor(floor));
        }
    }

    // --- Floor numbers below 1 throw ---

    @Test
    void layoutForRejectsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> StagePlan.layoutFor(0));
    }

    @Test
    void enemyTypeForRejectsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> StagePlan.enemyTypeFor(0));
    }

    @Test
    void statBonusForRejectsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> StagePlan.statBonusFor(0));
    }

    @Test
    void isFinalStageRejectsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> StagePlan.isFinalStage(0));
    }
}
