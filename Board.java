/**
 * Board class
 * Holds the 7x7 grid of tiles as an array, where each cell stores its state
 * (FLOOR, TABLE, SPIKE, or COIN). The board only owns state; GamePanel is
 * responsible for reading and drawing it.
 *
 * @author Edward Jin
 * @version December 2026
 */

class Board {

    // Number of rows and columns in the square board
    public static final int SIZE = 7;

    // The six possible states a square can hold. STAIRS is the descent tile
    // spawned when a floor clears (Dec 13 endless run): walkable, and the
    // panel reads it to advance the run. VOID is a carved-out cell (Dec 13
    // irregular layouts): off the table, not walkable, drawn as darkness.
    public enum TileType {
        FLOOR, TABLE, SPIKE, COIN, STAIRS, VOID
    }

    // The 7x7 grid, indexed as grid[row][col]
    private final TileType[][] grid;

    public Board() {
        // Hardcoded default layout: mostly floor with a few other tiles.
        // '.' = floor, 'T' = table, 'S' = spike, 'C' = coin
        this(new char[][] {
                {'.', '.', 'C', '.', '.', 'S', '.'},
                {'.', 'T', '.', '.', '.', '.', '.'},
                {'.', '.', '.', 'S', '.', '.', '.'},
                {'.', '.', '.', '.', '.', 'C', '.'},
                {'.', 'S', '.', 'T', '.', '.', '.'},
                {'.', '.', '.', '.', '.', '.', 'T'},
                {'.', '.', 'C', '.', '.', '.', '.'}
        });
    }

    /*
     * Builds the grid from the given 7x7 char layout, mapping each cell through
     * toTile ('.' = floor, 'T' = table, 'S' = spike, 'C' = coin). Used by the
     * StagePlan-driven stages so the same grid can be built from any layout.
     */
    public Board(char[][] layout) {
        grid = new TileType[SIZE][SIZE];
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                grid[row][col] = toTile(layout[row][col]);
            }
        }
    }

    // Maps a layout character to its TileType
    private TileType toTile(char c) {
        switch (c) {
            case 'T':
                return TileType.TABLE;
            case 'S':
                return TileType.SPIKE;
            case 'C':
                return TileType.COIN;
            case '>':
                return TileType.STAIRS;
            case '#':
                return TileType.VOID;
            default:
                return TileType.FLOOR;
        }
    }

    /*
     * Turns every remaining COIN tile into plain FLOOR. Called the moment a
     * floor clears: chips are a mid-fight risk/reward grab (Edward, Dec 13) -
     * anything left on the felt when the champion falls is swept away, never
     * vacuumed up for free afterwards.
     */
    public void sweepCoins() {
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                if (grid[row][col] == TileType.COIN) {
                    grid[row][col] = TileType.FLOOR;
                }
            }
        }
    }

    // Read-only access used by GamePanel when drawing
    public TileType getTile(int row, int col) {
        return grid[row][col];
    }

    // Allows GamePanel to change the state of a tile (e.g., when the player collects a coin)
    public void setTile(int row, int col, TileType type) {
        grid[row][col] = type;
    }

    /*
     * Bounds/walkability helper: returns true only when (row, col) lies inside
     * the grid and is not a table. Spikes and coins are considered walkable.
     */
    public boolean isWalkable(int row, int col) {
        if (row < 0 || row >= SIZE || col < 0 || col >= SIZE) {
            return false;
        }
        return grid[row][col] != TileType.TABLE && grid[row][col] != TileType.VOID;
    }
}
