import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Enemy class
 * A simple enemy that occupies one board cell (row, col) and draws itself
 * as a red circle fitting inside that square. Has a type (BOUNCER or SLINGER)
 * that determines its HP and attack presets. The enemy hand is data-only:
 * four cards are dealt at spawn but contents are not exposed (mirrors the
 * Deck draw pile API which exposes count but not contents). No AI, no card
 * play, no movement patterns yet.
 *
 * @author Edward Jin
 * @version December 2026
 */

class Enemy {

    // Number of cards dealt to the enemy hand at spawn (mirrors Player.MAX_HAND_SIZE)
    public static final int MAX_HAND_SIZE = 4;

    // Enemy type presets: each carries its own max health and attack value.
    public enum EnemyType {
        BOUNCER(30, 5),
        SLINGER(14, 3);

        private final int maxHealth;
        private final int attack;

        EnemyType(int maxHealth, int attack) {
            this.maxHealth = maxHealth;
            this.attack = attack;
        }

        public int getMaxHealth() {
            return maxHealth;
        }

        public int getAttack() {
            return attack;
        }
    }

    // The type preset that determines this enemy's stats
    private final EnemyType type;

    // 0-indexed board position (changes as the enemy moves)
    private int row;
    private int col;

    // Current health, clamped to [0, type max]
    private int health;

    // Damage dealt when this enemy attacks (from type preset)
    private final int attack;

    // The enemy's hand of cards, never larger than MAX_HAND_SIZE.
    private final List<Card> hand;

    /*
     * Creates an enemy of the given type at the specified board position.
     * The caller is responsible for ensuring (row, col) is a clean floor tile,
     * mirroring the same spawn condition the Player uses.
     */
    public Enemy(EnemyType type, int row, int col) {
        this.type = type;
        this.row = row;
        this.col = col;
        this.health = type.getMaxHealth();
        this.attack = type.getAttack();
        this.hand = new ArrayList<>();
    }

    public EnemyType getType() {
        return type;
    }

    public int getRow() {
        return row;
    }

    public int getCol() {
        return col;
    }

    public int getHealth() {
        return health;
    }

    public int getAttack() {
        return attack;
    }

    /*
     * Deals the initial hand of MAX_HAND_SIZE cards from the top of the deck.
     * Called once at the start of the game (GamePanel construction). No further
     * drawing occurs for enemies.
     */
    public void dealInitialHand(Deck deck) {
        for (int i = 0; i < MAX_HAND_SIZE; i++) {
            hand.add(deck.draw());
        }
    }

    // Number of cards in the enemy's hand (count only, contents not exposed).
    public int getHandCount() {
        return hand.size();
    }

    /*
     * Reduces the enemy's health by the given amount. Health never drops below
     * 0.
     */
    public void takeDamage(int amount) {
        this.health -= amount;
        if (this.health < 0) {
            this.health = 0;
        }
    }

    // Returns true when the enemy still has health remaining.
    public boolean isAlive() {
        return health > 0;
    }

    /*
     * Attempts to move the enemy by (dRow, dCol). The move succeeds only if the
     * destination is on the board and not a table (spikes and coins are walkable).
     * No action point cost yet. Bounds and walkability checks are delegated to Board.
     */
    public void move(Board board, int dRow, int dCol) {
        int newRow = row + dRow;
        int newCol = col + dCol;
        if (board.isWalkable(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
        }
    }

    // Draws the enemy as a red circle centered within the given cell rectangle
    public void draw(Graphics2D g, int cellX, int cellY, int cellW, int cellH) {
        // Inset the circle so it fits comfortably inside the square
        int inset = Math.max(cellW, cellH) / 6;
        int size = Math.min(cellW, cellH) - 2 * inset;
        int cx = cellX + (cellW - size) / 2;
        int cy = cellY + (cellH - size) / 2;

        g.setColor(Color.RED);
        g.fillOval(cx, cy, size, size);
        g.setColor(Color.BLACK);
        g.drawOval(cx, cy, size, size);
    }
}
