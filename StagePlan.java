/**
 * StagePlan class
 * A small static registry that drives the game's three-stage structure: how
 * many stages there are, the coin payout for clearing one, the shared unit
 * spawn positions, and the per-stage board layout and enemy type. Stages are
 * 1-based everywhere in this API (stage 1 is the first). All methods are pure
 * lookups with no game state, so they can be exercised window-free from tests.
 *
 * @author Edward Jin
 * @version December 2026
 */

class StagePlan {

    // Total number of stages in a run.
    public static final int STAGE_COUNT = 3;

    // Coins awarded to the player for clearing a stage.
    public static final int PAYOUT = 5;

    // Shared spawn positions for every stage (0-indexed board cells).
    public static final int PLAYER_SPAWN_ROW = 5;
    public static final int PLAYER_SPAWN_COL = 3;
    public static final int ENEMY_SPAWN_ROW = 1;
    public static final int ENEMY_SPAWN_COL = 3;

    // The three stage layouts, indexed by (stage - 1). Each is 7 rows of 7
    // chars: '.' floor, 'T' table, 'S' spike, 'C' coin.
    private static final char[][][] LAYOUTS = {
            {
                    "..C....".toCharArray(),
                    ".......".toCharArray(),
                    ".T.S.T.".toCharArray(),
                    ".......".toCharArray(),
                    ".T.S.T.".toCharArray(),
                    ".......".toCharArray(),
                    "..C.C..".toCharArray()
            },
            {
                    "..C....".toCharArray(),
                    ".......".toCharArray(),
                    ".......".toCharArray(),
                    ".T...T.".toCharArray(),
                    ".......".toCharArray(),
                    ".......".toCharArray(),
                    "S.C...S".toCharArray()
            },
            {
                    ".......".toCharArray(),
                    ".T...T.".toCharArray(),
                    ".......".toCharArray(),
                    ".......".toCharArray(),
                    "..S....".toCharArray(),
                    ".......".toCharArray(),
                    ".C...C.".toCharArray()
            }
    };

    /*
     * Returns the layout for the given 1-based stage as a fresh 7x7 char grid
     * (rows of 7 chars). Throws IllegalArgumentException when the stage is
     * outside the range [1, STAGE_COUNT].
     */
    public static char[][] layoutFor(int stage) {
        if (stage < 1 || stage > STAGE_COUNT) {
            throw new IllegalArgumentException("No layout for stage " + stage);
        }
        char[][] source = LAYOUTS[stage - 1];
        char[][] copy = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            copy[row] = source[row].clone();
        }
        return copy;
    }

    /*
     * Returns the enemy type that guards the given 1-based stage: 1 -> BOUNCER,
     * 2 -> SLINGER, 3 -> DEALER. Throws IllegalArgumentException when the stage
     * is outside the range [1, STAGE_COUNT].
     */
    public static Enemy.EnemyType enemyTypeFor(int stage) {
        if (stage < 1 || stage > STAGE_COUNT) {
            throw new IllegalArgumentException("No enemy for stage " + stage);
        }
        switch (stage) {
            case 1:
                return Enemy.EnemyType.BOUNCER;
            case 2:
                return Enemy.EnemyType.SLINGER;
            default:
                return Enemy.EnemyType.DEALER;
        }
    }

    /*
     * Returns true when the given 1-based stage is the last one in the run.
     * Throws IllegalArgumentException when the stage is outside the range
     * [1, STAGE_COUNT].
     */
    public static boolean isFinalStage(int stage) {
        if (stage < 1 || stage > STAGE_COUNT) {
            throw new IllegalArgumentException("No stage " + stage);
        }
        return stage == STAGE_COUNT;
    }
}
