import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * StagePlan class
 * The floor catalog for the endless run (Dec 13 roguelite shape). Floors are
 * 1-based everywhere in this API. Floors 1-6 are hand-scripted layouts with
 * fixed champions (Bouncer, Slinger, Dealer boss, then a buffed second lap);
 * floor 6 is the run-complete banner floor. Floors 7+ are generated
 * deterministically from the floor number (same floor, same table, every run
 * until seeded runs arrive) with champions cycling Bouncer -> Slinger ->
 * Dealer and stat bonuses scaling by lap. Also owns the shared spawn cells,
 * the per-floor stairs tile, and the clear payout. All methods are pure
 * lookups with no game state, so they can be exercised window-free.
 *
 * @author Edward Jin
 * @version December 2026
 */

class StagePlan {

    // Number of hand-scripted floors; floors beyond this are generated.
    public static final int SCRIPTED_COUNT = 6;

    // Clearing this floor shows the run-complete banner (the run then
    // continues endless past it).
    public static final int RUN_COMPLETE_FLOOR = 6;

    // Coins awarded to the player for clearing a floor.
    public static final int PAYOUT = 5;

    // Shared spawn positions for every floor (0-indexed board cells).
    public static final int PLAYER_SPAWN_ROW = 5;
    public static final int PLAYER_SPAWN_COL = 3;
    public static final int ENEMY_SPAWN_ROW = 1;
    public static final int ENEMY_SPAWN_COL = 3;

    /*
     * One body in a floor encounter. The catalog still returns one body per
     * floor until the group-balance pass is approved; this additive shape lets
     * GamePanel support a House without rewriting stage construction again.
     */
    static final class EnemySpec {
        final Enemy.EnemyType type;
        final int row;
        final int col;
        final int hpBonus;
        final int attackBonus;

        EnemySpec(Enemy.EnemyType type, int row, int col, int hpBonus, int attackBonus) {
            this.type = type;
            this.row = row;
            this.col = col;
            this.hpBonus = hpBonus;
            this.attackBonus = attackBonus;
        }
    }

    // The stairs always open on the top row when the layout allows it.
    private static final int STAIRS_ROW = 0;
    private static final int STAIRS_COL = 3;

    // The six scripted layouts, indexed by (floor - 1). Each is 7 rows of 7
    // chars: '.' floor, 'T' table, 'S' spike, 'C' coin. Floors 1-3 are the
    // original assignment stages, unchanged. Floor 4 is a brawl pit with
    // spike lanes for the buffed Bouncer's shove, floor 5 a corridor with
    // long sightlines for the buffed Slinger, floor 6 an open spike-cross
    // arena for the boss Dealer. Spawn cells and (0,3) stay plain floor.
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
            },
            {
                    "..C.C..".toCharArray(),
                    ".......".toCharArray(),
                    ".T.S.T.".toCharArray(),
                    "..S.S..".toCharArray(),
                    ".T...T.".toCharArray(),
                    ".......".toCharArray(),
                    "..C.C..".toCharArray()
            },
            {
                    ".C...C.".toCharArray(),
                    ".......".toCharArray(),
                    "..T.T..".toCharArray(),
                    ".......".toCharArray(),
                    "..T.T..".toCharArray(),
                    ".......".toCharArray(),
                    ".C...C.".toCharArray()
            },
            {
                    "..C.C..".toCharArray(),
                    ".......".toCharArray(),
                    "...S...".toCharArray(),
                    "..S.S..".toCharArray(),
                    "...S...".toCharArray(),
                    ".......".toCharArray(),
                    "..C.C..".toCharArray()
            }
    };

    /*
     * Returns the layout for the given 1-based floor as a fresh 7x7 char grid
     * ('.' floor, 'T' table, 'S' spike, 'C' coin). Floors 1-6 are the scripted
     * grids; floors 7+ are generated deterministically from the floor number.
     * Throws IllegalArgumentException when the floor is below 1.
     */
    public static char[][] layoutFor(int floor) {
        if (floor < 1) {
            throw new IllegalArgumentException("No layout for floor " + floor);
        }
        char[][] source = (floor <= SCRIPTED_COUNT) ? LAYOUTS[floor - 1] : generate(floor);
        char[][] copy = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            copy[row] = source[row].clone();
        }
        return copy;
    }

    /*
     * Returns the champion type guarding the given 1-based floor: the scripted
     * lap is Bouncer, Slinger, Dealer, then the same three again; generated
     * floors cycle the same trio (every third floor is the Dealer boss).
     * Throws IllegalArgumentException when the floor is below 1.
     */
    public static Enemy.EnemyType enemyTypeFor(int floor) {
        if (floor < 1) {
            throw new IllegalArgumentException("No enemy for floor " + floor);
        }
        switch (floor % 3) {
            case 1:
                return Enemy.EnemyType.BOUNCER;
            case 2:
                return Enemy.EnemyType.SLINGER;
            default:
                return Enemy.EnemyType.DEALER;
        }
    }

    /*
     * Bodies guarding a floor. Currently a compatibility catalog of the same
     * singleton champions as enemyTypeFor/statBonusFor; Dealer floors always
     * stay solo. Multi-enemy compositions are a separate balance decision.
     */
    static List<EnemySpec> enemiesFor(int floor) {
        int[] bonus = statBonusFor(floor);
        return List.of(new EnemySpec(enemyTypeFor(floor),
                ENEMY_SPAWN_ROW, ENEMY_SPAWN_COL, bonus[0], bonus[1]));
    }

    /*
     * Returns {hpBonus, attackBonus} stacked on the champion's type presets.
     * Floors 1-3 are unbuffed (the assignment baseline); the scripted second
     * lap runs 4: +4/+1, 5: +2/+1 (the Slinger's 3 HP stays fragile), 6:
     * +8/+1 boss. Generated floors scale by lap (7-9: +4/+1, 10-12: +8/+2,
     * ...) with an extra +4 HP on Dealer boss floors. Throws
     * IllegalArgumentException when the floor is below 1.
     */
    public static int[] statBonusFor(int floor) {
        if (floor < 1) {
            throw new IllegalArgumentException("No bonus for floor " + floor);
        }
        switch (floor) {
            case 1:
            case 2:
            case 3:
                return new int[] {0, 0};
            case 4:
                return new int[] {4, 1};
            case 5:
                return new int[] {2, 1};
            case 6:
                return new int[] {8, 1};
            default:
                int lap = (floor - 4) / 3;
                int hp = 4 * lap + (enemyTypeFor(floor) == Enemy.EnemyType.DEALER ? 4 : 0);
                return new int[] {hp, lap};
        }
    }

    /*
     * Returns the tile where the descent stairs spawn once the floor clears:
     * (0, 3) whenever that cell is plain floor in the floor's layout,
     * otherwise the first floor cell on row 0, otherwise the floor cell
     * farthest from the player spawn. Stairs never open on a spawn cell.
     */
    public static int[] stairsFor(int floor) {
        char[][] layout = layoutFor(floor);
        if (layout[STAIRS_ROW][STAIRS_COL] == '.') {
            return new int[] {STAIRS_ROW, STAIRS_COL};
        }
        for (int col = 0; col < Board.SIZE; col++) {
            if (layout[STAIRS_ROW][col] == '.') {
                return new int[] {STAIRS_ROW, col};
            }
        }
        int bestRow = -1;
        int bestCol = -1;
        int bestDist = -1;
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                if (layout[row][col] == '.'
                        && !(row == PLAYER_SPAWN_ROW && col == PLAYER_SPAWN_COL)
                        && !(row == ENEMY_SPAWN_ROW && col == ENEMY_SPAWN_COL)) {
                    int dist = Math.abs(row - PLAYER_SPAWN_ROW) + Math.abs(col - PLAYER_SPAWN_COL);
                    if (dist > bestDist) {
                        bestDist = dist;
                        bestRow = row;
                        bestCol = col;
                    }
                }
            }
        }
        return new int[] {bestRow, bestCol};
    }

    /*
     * Returns true when the given 1-based floor is the run-complete banner
     * floor (floor 6). The run continues past it; this only gates the banner.
     * Throws IllegalArgumentException when the floor is below 1.
     */
    public static boolean isFinalStage(int floor) {
        if (floor < 1) {
            throw new IllegalArgumentException("No floor " + floor);
        }
        return floor == RUN_COMPLETE_FLOOR;
    }

    /*
     * Generates the layout for a floor beyond the scripted set. Deterministic
     * per floor number (a run seed arrives with A3): carve one or two small
     * bites out of the rectangle ('#' void cells - the irregular silhouettes
     * of Dec 13), then scatter a scaling count of tables, spikes, and coins
     * on random cells. The two spawn cells and the preferred stairs cell stay
     * plain floor, features never stack, and every bite must preserve
     * connectivity: player spawn, enemy spawn, and the stairs cell must all
     * remain mutually reachable, with at least 28 walkable cells left.
     */
    private static char[][] generate(int floor) {
        char[][] grid = new char[Board.SIZE][Board.SIZE];
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                grid[row][col] = '.';
            }
        }
        // Whole-layout attempts: carve then scatter, and keep the result only
        // when the FINAL grid stays connected (tables scatter after carving,
        // so the carve-time check alone is not enough). The rng stream keeps
        // advancing, so each attempt rolls differently while staying
        // deterministic per floor. Falls back to the last attempt if every
        // try fails (effectively unreachable on a 7x7 with these counts).
        Random rng = new Random(floor * 0x9E3779B97F4A7C15L);
        for (int attempt = 0; attempt < 20; attempt++) {
            for (int row = 0; row < Board.SIZE; row++) {
                for (int col = 0; col < Board.SIZE; col++) {
                    grid[row][col] = '.';
                }
            }
            int bites = 0;
            for (int tries = 0; tries < 12 && bites < 2; tries++) {
                if (tryCarveBite(rng, grid)) {
                    bites++;
                }
            }
            scatter(rng, grid, 'T', 2 + Math.min(3, floor / 4));
            scatter(rng, grid, 'S', 2 + Math.min(3, floor / 5));
            scatter(rng, grid, 'C', 2 + rng.nextInt(2));
            if (staysConnected(grid)) {
                return grid;
            }
        }
        return grid;
    }

    /*
     * Attempts to carve one bite (a 1x1, 1x2, 2x1, or rarely 2x2 block) of
     * void cells somewhere off the reserved cells. The carve is kept only
     * when the floor stays connected (spawn <-> spawn <-> stairs reachable,
     * at least 28 walkable cells). Returns whether the bite stuck.
     */
    private static boolean tryCarveBite(Random rng, char[][] grid) {
        int h = (rng.nextInt(4) == 0) ? 2 : 1;
        int w = (h == 2) ? 1 + rng.nextInt(2) : 1 + rng.nextInt(2);
        int r0 = rng.nextInt(Board.SIZE - h + 1);
        int c0 = rng.nextInt(Board.SIZE - w + 1);
        List<int[]> cells = new ArrayList<>();
        for (int r = r0; r < r0 + h; r++) {
            for (int c = c0; c < c0 + w; c++) {
                if ((r == PLAYER_SPAWN_ROW && c == PLAYER_SPAWN_COL)
                        || (r == ENEMY_SPAWN_ROW && c == ENEMY_SPAWN_COL)
                        || (r == STAIRS_ROW && c == STAIRS_COL)
                        || grid[r][c] != '.') {
                    return false; // bites never touch reserved or carved cells
                }
                cells.add(new int[] {r, c});
            }
        }
        for (int[] cell : cells) {
            grid[cell[0]][cell[1]] = '#';
        }
        if (!staysConnected(grid)) {
            for (int[] cell : cells) {
                grid[cell[0]][cell[1]] = '.';
            }
            return false;
        }
        return true;
    }

    /*
     * Connectivity gate for a carved layout: flood fill from the player spawn
     * over non-'#' cells (tables block movement too) must reach the enemy
     * spawn and the stairs cell, and leave at least 28 reachable cells.
     */
    private static boolean staysConnected(char[][] grid) {
        boolean[][] seen = new boolean[Board.SIZE][Board.SIZE];
        ArrayDeque<int[]> frontier = new ArrayDeque<>();
        frontier.add(new int[] {PLAYER_SPAWN_ROW, PLAYER_SPAWN_COL});
        seen[PLAYER_SPAWN_ROW][PLAYER_SPAWN_COL] = true;
        int reachable = 0;
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        while (!frontier.isEmpty()) {
            int[] cur = frontier.poll();
            reachable++;
            for (int[] d : dirs) {
                int nr = cur[0] + d[0];
                int nc = cur[1] + d[1];
                if (nr < 0 || nr >= Board.SIZE || nc < 0 || nc >= Board.SIZE
                        || seen[nr][nc] || grid[nr][nc] == '#' || grid[nr][nc] == 'T') {
                    continue;
                }
                seen[nr][nc] = true;
                frontier.add(new int[] {nr, nc});
            }
        }
        return reachable >= 28
                && seen[ENEMY_SPAWN_ROW][ENEMY_SPAWN_COL]
                && seen[STAIRS_ROW][STAIRS_COL];
    }

    // Places count copies of feature on distinct non-reserved floor cells.
    private static void scatter(Random rng, char[][] grid, char feature, int count) {
        int placed = 0;
        while (placed < count) {
            int row = rng.nextInt(Board.SIZE);
            int col = rng.nextInt(Board.SIZE);
            if (grid[row][col] != '.') {
                continue;
            }
            if ((row == PLAYER_SPAWN_ROW && col == PLAYER_SPAWN_COL)
                    || (row == ENEMY_SPAWN_ROW && col == ENEMY_SPAWN_COL)
                    || (row == STAIRS_ROW && col == STAIRS_COL)) {
                continue;
            }
            grid[row][col] = feature;
            placed++;
        }
    }
}
