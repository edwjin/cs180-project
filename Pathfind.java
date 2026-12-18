import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pathfind class
 * A tiny breadth-first search over the board's walkable tiles, used by the
 * click-to-move path preview (Dec 13). Pure and window-free: it reads the
 * Board and returns step lists, so tests exercise it without Swing.
 *
 * @author Edward Jin
 * @version December 2026
 */

class Pathfind {

    /*
     * Returns the shortest 4-neighbor path from (fromR, fromC) to
     * (toR, toC) over walkable tiles as a list of {row, col} steps EXCLUDING
     * the start and INCLUDING the goal. (blockR, blockC) is an extra
     * unwalkable cell (the enemy's tile); pass (-1, -1) for none. Returns an
     * empty list when the goal is unreachable, unwalkable, blocked, or the
     * start already is the goal. Neighbor scan order is up, down, left,
     * right, so ties resolve deterministically.
     */
    static List<int[]> shortestPath(Board board, int fromR, int fromC,
                                    int toR, int toC, int blockR, int blockC) {
        boolean[][] blocked = new boolean[Board.SIZE][Board.SIZE];
        if (blockR >= 0 && blockR < Board.SIZE && blockC >= 0 && blockC < Board.SIZE) {
            blocked[blockR][blockC] = true;
        }
        return shortestPath(board, fromR, fromC, toR, toC, blocked);
    }

    // Group overload: every living enemy is an extra blocked cell.
    static List<int[]> shortestPath(Board board, int fromR, int fromC,
                                    int toR, int toC, List<Enemy> enemies) {
        boolean[][] blocked = new boolean[Board.SIZE][Board.SIZE];
        for (Enemy enemy : enemies) {
            if (enemy != null && enemy.isAlive()) {
                blocked[enemy.getRow()][enemy.getCol()] = true;
            }
        }
        return shortestPath(board, fromR, fromC, toR, toC, blocked);
    }

    private static List<int[]> shortestPath(Board board, int fromR, int fromC,
                                            int toR, int toC, boolean[][] blocked) {
        List<int[]> empty = new ArrayList<>();
        if (fromR == toR && fromC == toC) {
            return empty;
        }
        if (!board.isWalkable(toR, toC) || blocked[toR][toC]) {
            return empty;
        }
        boolean[][] visited = new boolean[Board.SIZE][Board.SIZE];
        int[][] parent = new int[Board.SIZE][Board.SIZE]; // encodes the step taken to arrive
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                parent[row][col] = -1;
            }
        }
        ArrayDeque<int[]> frontier = new ArrayDeque<>();
        frontier.add(new int[] {fromR, fromC});
        visited[fromR][fromC] = true;
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        while (!frontier.isEmpty()) {
            int[] cur = frontier.poll();
            for (int d = 0; d < dirs.length; d++) {
                int nr = cur[0] + dirs[d][0];
                int nc = cur[1] + dirs[d][1];
                if (nr < 0 || nr >= Board.SIZE || nc < 0 || nc >= Board.SIZE
                        || visited[nr][nc] || !board.isWalkable(nr, nc) || blocked[nr][nc]) {
                    continue;
                }
                visited[nr][nc] = true;
                parent[nr][nc] = d; // we arrived by moving dirs[d] from the parent
                if (nr == toR && nc == toC) {
                    // Walk parents back to the start, then reverse.
                    List<int[]> path = new ArrayList<>();
                    int r = nr;
                    int c = nc;
                    while (!(r == fromR && c == fromC)) {
                        path.add(new int[] {r, c});
                        int pd = parent[r][c];
                        r -= dirs[pd][0];
                        c -= dirs[pd][1];
                    }
                    Collections.reverse(path);
                    return path;
                }
                frontier.add(new int[] {nr, nc});
            }
        }
        return empty;
    }
}
