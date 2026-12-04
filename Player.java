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

    // 0-indexed board position
    private final int row;
    private final int col;

    // The player starts on the 4th column and 6th row (1-indexed) -> (row 5, col 3)
    public Player() {
        this.row = 5;
        this.col = 3;
    }

    public int getRow() {
        return row;
    }

    public int getCol() {
        return col;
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
