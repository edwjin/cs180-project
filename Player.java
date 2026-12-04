import java.awt.*;

/**
 * Player class
 * A simple player that occupies one board cell (row, col) and draws itself
 * as a plain circle fitting inside that square.
 *
 * @author Edward Jin
 * @version December 2026
 */

class Player {

    // Number of action points the player has at the start of each turn
    public static final int MAX_ACTION_POINTS = 3;

    // 0-indexed board position (changes as the player moves)
    private int row;
    private int col;

    // Remaining action points this turn
    private int actionPoints;

    // The player starts on the 4th column and 6th row (1-indexed) -> (row 5, col 3)
    public Player() {
        this.row = 5;
        this.col = 3;
        this.actionPoints = MAX_ACTION_POINTS;
    }

    public int getRow() {
        return row;
    }

    public int getCol() {
        return col;
    }

    public int getActionPoints() {
        return actionPoints;
    }

    // Starts a new turn by refilling the player's action points
    public void endTurn() {
        this.actionPoints = MAX_ACTION_POINTS;
    }

    /*
     * Attempts to move the player by (dRow, dCol). The move succeeds only if the
     * player still has action points and the destination is on the board and not
     * a table (spikes and coins are walkable). A successful move costs one action
     * point. Bounds and walkability checks are delegated to Board.
     */
    public void move(Board board, int dRow, int dCol) {
        if (actionPoints <= 0) {
            return;
        }
        int newRow = row + dRow;
        int newCol = col + dCol;
        if (board.isWalkable(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
            this.actionPoints--;
        }
    }

    // Draws the player as a plain circle centered within the given cell rectangle
    public void draw(Graphics2D g, int cellX, int cellY, int cellW, int cellH) {
        // Inset the circle so it fits comfortably inside the square
        int inset = Math.max(cellW, cellH) / 6;
        int size = Math.min(cellW, cellH) - 2 * inset;
        int cx = cellX + (cellW - size) / 2;
        int cy = cellY + (cellH - size) / 2;

        g.setColor(Color.WHITE);
        g.fillOval(cx, cy, size, size);
        g.setColor(Color.BLACK);
        g.drawOval(cx, cy, size, size);
    }
}
