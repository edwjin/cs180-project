/**
 * CardEffects class
 * Backend logic for playing a card from the player's hand. Each suit maps to
 * one effect: Spades are melee (orthogonally adjacent enemy, full card value in
 * damage), Clubs are ranged (same row/column enemy, distance-falloff damage),
 * Hearts heal the player (below max health, capped at MAX_HEALTH), and Diamonds
 * shove an adjacent enemy one tile away (reusing Enemy.move so walls, tables and
 * edges block the knockback, with tier-based damage and a bonus spike hit).
 * Playing any card costs one action point and sends the card to the face-up
 * discard pile; playing a non-playable card or playing with zero action points
 * throws IllegalStateException. isPlayable reports whether a card's effect can
 * happen right now (suit situation only; it ignores action points so the future
 * enemy AI can query it). Window-free: no UI here.
 *
 * @author Edward Jin
 * @version December 2026
 */

import java.util.ArrayList;
import java.util.List;

class CardEffects {

    // Tile distance is Manhattan distance; ranged uses it directly.
    static int tileDistance(Player player, Enemy enemy) {
        return Math.abs(enemy.getRow() - player.getRow())
                + Math.abs(enemy.getCol() - player.getCol());
    }

    // Orthogonally adjacent means exactly one tile away in a cardinal direction.
    private static boolean isOrthogonallyAdjacent(Player player, Enemy enemy) {
        return tileDistance(player, enemy) == 1;
    }

    // Same row or same column (but not the very same tile, i.e. distance > 0).
    private static boolean sharesRowOrColumn(Player player, Enemy enemy) {
        boolean sameRow = enemy.getRow() == player.getRow();
        boolean sameCol = enemy.getCol() == player.getCol();
        return (sameRow || sameCol) && tileDistance(player, enemy) > 0;
    }

    // Melee (Spades) damage: exactly the card's value.
    static int meleeDamage(Card card) {
        return card.getRank();
    }

    /*
     * Flanking (Dec 14 positioning bundle): a melee attack made from the tile
     * the defender's facing points AWAY from deals +2. Symmetric by design
     * (Edward: rules must not differ between player and enemy) - the player's
     * spades flank the enemy, and enemy punches and spades flank the player.
     */
    public static final int FLANK_BONUS = 2;

    // A shove that cannot move its target (table, edge, or void behind it)
    // slams it into the blocker for +2. Also symmetric.
    public static final int WALL_SLAM_BONUS = 2;

    // Player-facing overload.
    public static boolean isFlanked(int defRow, int defCol, Player.Facing facing,
                                    int attRow, int attCol) {
        int[] v = vectorFor(facing);
        return attRow == defRow - v[0] && attCol == defCol - v[1];
    }

    // Enemy-facing overload.
    public static boolean isFlanked(int defRow, int defCol, Enemy.Facing facing,
                                    int attRow, int attCol) {
        int[] v = vectorFor(facing);
        return attRow == defRow - v[0] && attCol == defCol - v[1];
    }

    private static int[] vectorFor(Player.Facing facing) {
        switch (facing) {
            case UP: return new int[] {-1, 0};
            case DOWN: return new int[] {1, 0};
            case LEFT: return new int[] {0, -1};
            default: return new int[] {0, 1};
        }
    }

    private static int[] vectorFor(Enemy.Facing facing) {
        switch (facing) {
            case UP: return new int[] {-1, 0};
            case DOWN: return new int[] {1, 0};
            case LEFT: return new int[] {0, -1};
            default: return new int[] {0, 1};
        }
    }

    /*
     * Ranged (Clubs) falloff formula: max(1, rank - (4 - min(distance, 4))).
     * Public static helper so the player card path and the enemy AI share the
     * single source of truth for the value (no formula duplication). Pure: takes
     * the raw rank and tile distance, returns the damage.
     */
    public static int rangedFalloff(int rank, int distance) {
        return rangedFalloff(rank, distance, 0);
    }

    /*
     * Falloff with a perk reduction (LONG_BARREL): the distance penalty is
     * reduced by the given amount, floored at 0; damage still floors at 1.
     */
    public static int rangedFalloff(int rank, int distance, int reduction) {
        int penalty = Math.max(0, 4 - Math.min(distance, 4));
        penalty = Math.max(0, penalty - reduction);
        return Math.max(1, rank - penalty);
    }

    /*
     * Shove (Diamonds) damage tier: 2-6 -> 1, 7-10 -> 2, J/Q/K -> 3, Ace -> 1.
     * Public static helper shared by the player card path and the enemy AI.
     * Pure: takes the raw rank, returns the tier damage.
     */
    public static int shoveTier(int rank) {
        if (rank == 1) {
            return 1;
        } else if (rank >= 2 && rank <= 6) {
            return 1;
        } else if (rank >= 7 && rank <= 10) {
            return 2;
        } else { // 11, 12, 13
            return 3;
        }
    }

    /*
     * Returns true when the card's effect can happen right now, given the
     * player, the target enemy, and the board. This checks only the suit's
     * positional/health situation, not action points or hand membership.
     */
    public static boolean isPlayable(Card card, Player player, Enemy enemy, Board board) {
        switch (card.getSuit()) {
            case SPADES:
                return isOrthogonallyAdjacent(player, enemy);
            case CLUBS:
                return sharesRowOrColumn(player, enemy);
            case HEARTS:
                return player.getHealth() < player.getMaxHealth();
            case DIAMONDS:
                // Adjacent = shove; distant = dash, playable when at least
                // one legal landing exists (Dec 14 v2: chosen tile).
                return isOrthogonallyAdjacent(player, enemy)
                        || !dashLandings(player, enemy, board).isEmpty();
            default:
                return false;
        }
    }

    /*
     * Returns the tiles a selected card's effect can affect, as {row, col} pairs,
     * for the highlight overlay. This is pure zone geometry: it ignores enemies,
     * action points, and health, so the renderer can show a card's reach regardless
     * of whether it is currently playable. Per suit: Spades and Diamonds cover the
     * four orthogonally adjacent tiles around the player (the Diamonds target tiles,
     * not its landing tile), Clubs cover the player's entire row and column out to
     * the board edges excluding the player's own tile, and Hearts cover only the
     * player's own tile. Adjacency and lane tiles are clipped at the board edges.
     * Window-free: no UI here.
     */
    public static List<int[]> affectedTiles(Card card, Player player, Board board) {
        List<int[]> tiles = new ArrayList<>();
        int row = player.getRow();
        int col = player.getCol();
        switch (card.getSuit()) {
            case SPADES:
            case DIAMONDS:
                // The four orthogonally adjacent tiles, clipped at the board edges.
                int[][] deltas = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
                for (int[] d : deltas) {
                    int r = row + d[0];
                    int c = col + d[1];
                    if (inBounds(r, c)) {
                        tiles.add(new int[] {r, c});
                    }
                }
                break;
            case CLUBS:
                // The full row and column to the edges, skipping the player's own tile.
                for (int r = 0; r < Board.SIZE; r++) {
                    if (r != row) {
                        tiles.add(new int[] {r, col});
                    }
                }
                for (int c = 0; c < Board.SIZE; c++) {
                    if (c != col) {
                        tiles.add(new int[] {row, c});
                    }
                }
                break;
            case HEARTS:
                // Only the player's own tile.
                tiles.add(new int[] {row, col});
                break;
            default:
                break;
        }
        return tiles;
    }

    // True when (row, col) lies inside the square grid.
    private static boolean inBounds(int row, int col) {
        return row >= 0 && row < Board.SIZE && col >= 0 && col < Board.SIZE;
    }

    /*
     * Plays the given card: validates it is currently playable and that the
     * player has action points (throwing IllegalStateException otherwise), spends
     * one action point, moves the card from hand to the face-up discard pile, and
     * applies the suit's effect. Returns nothing; the effect mutates the player,
     * enemy, board, and deck.
     */
    public static void play(Card card, Player player, Enemy enemy, Board board, Deck deck) {
        if (player.getActionPoints() <= 0) {
            throw new IllegalStateException("Cannot play a card with 0 action points");
        }
        if (!isPlayable(card, player, enemy, board)) {
            throw new IllegalStateException(
                    "Card is not playable in the current situation: " + card);
        }

        // Spend the cost and relocate the card from hand to discard.
        player.spendActionPoint();
        player.removeCardFromHand(card);
        deck.discard(card);

        switch (card.getSuit()) {
            case SPADES:
                int spadeDamage = meleeDamage(card);
                if (isFlanked(enemy.getRow(), enemy.getCol(), enemy.getFacing(),
                        player.getRow(), player.getCol())) {
                    spadeDamage += FLANK_BONUS;
                }
                enemy.takeDamage(spadeDamage);
                break;
            case CLUBS:
                enemy.takeDamage(rangedFalloff(card.getRank(), tileDistance(player, enemy),
                        player.getFalloffReduction()));
                break;
            case HEARTS:
                player.heal(card.getRank());
                break;
            case DIAMONDS:
                if (isOrthogonallyAdjacent(player, enemy)) {
                    applyShove(card, player, enemy, board);
                } else {
                    applyDash(player, enemy, board);
                }
                break;
            default:
                break;
        }
    }

    /*
     * Plays the hand card at the given index: validates the index first (throwing
     * IllegalStateException when out of range), then plays that card via play().
     * Because the index is checked before any state is touched, and play() is
     * itself transactional, a failed play (bad index, zero action points, or an
     * unplayable card) spends no AP and discards nothing.
     */
    public static void playFromHand(Player player, Enemy enemy, Board board, Deck deck, int index) {
        List<Card> hand = player.getHand();
        if (index < 0 || index >= hand.size()) {
            throw new IllegalStateException("Hand index out of range: " + index);
        }
        play(hand.get(index), player, enemy, board, deck);
    }

    /*
     * Pushes the enemy one tile directly away from the player, reusing Enemy.move
     * so walls, tables and board edges block the knockback. The enemy always takes
     * the tier damage; if it actually moved onto a spike tile it also takes the
     * spike damage.
     */
    private static void applyShove(Card card, Player player, Enemy enemy, Board board) {
        int dRow = Integer.signum(enemy.getRow() - player.getRow());
        int dCol = Integer.signum(enemy.getCol() - player.getCol());

        // Base shove is one tile; HEAVY_SHOVE adds one more. Each step reuses
        // Enemy.pushed (walls, tables and edges block it; facing NEVER
        // changes - Dec 14) and the push stops as soon as a step fails.
        int steps = 1 + player.getShoveBonus();
        boolean moved = false;
        for (int i = 0; i < steps; i++) {
            int oldRow = enemy.getRow();
            int oldCol = enemy.getCol();
            enemy.pushed(board, dRow, dCol);
            if (enemy.getRow() == oldRow && enemy.getCol() == oldCol) {
                break;
            }
            moved = true;
        }

        // Wall slam: a shove that cannot move the target at all (table, edge,
        // or void behind it) slams it into the blocker for +2.
        int damage = shoveTier(card.getRank());
        if (!moved) {
            damage += WALL_SLAM_BONUS;
        } else if (board.getTile(enemy.getRow(), enemy.getCol()) == Board.TileType.SPIKE) {
            damage += Player.SPIKE_DAMAGE;
        }
        enemy.takeDamage(damage);
    }

    /*
     * Diamond dash: up to 2 tiles toward the enemy (larger-gap axis first,
     * row wins ties, the enemy's tile is never entered), collecting coins and
     * taking spike damage per step. Movement only - no damage.
     */
    private static void applyDash(Player player, Enemy enemy, Board board) {
        for (int i = 0; i < 2; i++) {
            int[] step = dashStepToward(player, enemy, board);
            if (step == null) {
                return;
            }
            int beforeRow = player.getRow();
            int beforeCol = player.getCol();
            player.dashStep(board, step[0], step[1], enemy);
            if (player.getRow() == beforeRow && player.getCol() == beforeCol) {
                return; // the step was blocked after all; stop
            }
        }
    }

    /*
     * Dash v2 (Dec 14, Edward's lock): a distant diamond dashes to a CHOSEN
     * landing - up to 2 tiles in a straight cardinal line, path and landing
     * walkable, never onto or through the enemy's tile. This lists every
     * legal landing for the zone highlight and click validation.
     */
    public static List<int[]> dashLandings(Player player, Enemy enemy, Board board) {
        List<int[]> landings = new ArrayList<>();
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] d : dirs) {
            for (int dist = 1; dist <= 2; dist++) {
                int r = player.getRow() + d[0] * dist;
                int c = player.getCol() + d[1] * dist;
                if (r == enemy.getRow() && c == enemy.getCol()) {
                    break; // the enemy's tile ends the line
                }
                if (!board.isWalkable(r, c)) {
                    break; // a blocker ends the line (no jumping it)
                }
                landings.add(new int[] {r, c});
            }
        }
        return landings;
    }

    /*
     * Plays a distant diamond as a dash to a chosen landing (mouse path).
     * Validates the suit, the AP, and that (targetRow, targetCol) is a legal
     * dash landing, throwing IllegalStateException otherwise; then spends 1
     * AP, moves the card to the face-up discard, and steps the player along
     * the straight line to the target (coins and spikes apply per tile).
     */
    public static void playDash(Card card, Player player, Enemy enemy, Board board,
                                Deck deck, int targetRow, int targetCol) {
        if (card.getSuit() != Card.Suit.DIAMONDS) {
            throw new IllegalStateException("Not a diamond: " + card);
        }
        if (player.getActionPoints() <= 0) {
            throw new IllegalStateException("No action points left");
        }
        boolean legal = false;
        for (int[] landing : dashLandings(player, enemy, board)) {
            if (landing[0] == targetRow && landing[1] == targetCol) {
                legal = true;
                break;
            }
        }
        if (!legal) {
            throw new IllegalStateException("Not a legal dash landing: "
                    + targetRow + "," + targetCol);
        }
        player.spendActionPoint();
        player.removeCardFromHand(card);
        deck.discard(card);
        while (player.getRow() != targetRow || player.getCol() != targetCol) {
            int dRow = Integer.signum(targetRow - player.getRow());
            int dCol = Integer.signum(targetCol - player.getCol());
            int beforeRow = player.getRow();
            int beforeCol = player.getCol();
            player.dashStep(board, dRow, dCol, enemy);
            if (player.getRow() == beforeRow && player.getCol() == beforeCol) {
                return; // should not happen on a validated line; stop safely
            }
        }
    }

    /*
     * Pure: the tile a diamond dash from the current position would end on
     * (up to maxSteps greedy steps toward the enemy). Preview-only: no
     * mutation, so the hover can show the landing before the card is played.
     */
    static int[] dashLanding(Player player, Enemy enemy, Board board, int maxSteps) {
        int r = player.getRow();
        int c = player.getCol();
        for (int i = 0; i < maxSteps; i++) {
            if (Math.abs(enemy.getRow() - r) + Math.abs(enemy.getCol() - c) <= 1) {
                break;
            }
            int dRow = Integer.signum(enemy.getRow() - r);
            int dCol = Integer.signum(enemy.getCol() - c);
            int rowGap = Math.abs(enemy.getRow() - r);
            int colGap = Math.abs(enemy.getCol() - c);
            int[][] order = (rowGap >= colGap)
                    ? new int[][] {{dRow, 0}, {0, dCol}}
                    : new int[][] {{0, dCol}, {dRow, 0}};
            boolean stepped = false;
            for (int[] d : order) {
                if (d[0] == 0 && d[1] == 0) {
                    continue;
                }
                int nr = r + d[0];
                int nc = c + d[1];
                if (nr == enemy.getRow() && nc == enemy.getCol()) {
                    continue;
                }
                if (board.isWalkable(nr, nc)) {
                    r = nr;
                    c = nc;
                    stepped = true;
                    break;
                }
            }
            if (!stepped) {
                break;
            }
        }
        return new int[] {r, c};
    }

    /*
     * The first dash step toward the enemy, or null when none exists
     * (adjacent, aligned-gap fully blocked, or already on top of the enemy).
     * Shared by isPlayable (a distant diamond is playable exactly when a dash
     * step exists) and applyDash.
     */
    private static int[] dashStepToward(Player player, Enemy enemy, Board board) {
        if (tileDistance(player, enemy) <= 1) {
            return null;
        }
        int dRow = Integer.signum(enemy.getRow() - player.getRow());
        int dCol = Integer.signum(enemy.getCol() - player.getCol());
        int rowGap = Math.abs(enemy.getRow() - player.getRow());
        int colGap = Math.abs(enemy.getCol() - player.getCol());
        int[][] order = (rowGap >= colGap)
                ? new int[][] {{dRow, 0}, {0, dCol}}
                : new int[][] {{0, dCol}, {dRow, 0}};
        for (int[] d : order) {
            if (d[0] == 0 && d[1] == 0) {
                continue;
            }
            int nr = player.getRow() + d[0];
            int nc = player.getCol() + d[1];
            if (nr == enemy.getRow() && nc == enemy.getCol()) {
                continue; // never dash onto the enemy's tile
            }
            if (board.isWalkable(nr, nc)) {
                return d;
            }
        }
        return null;
    }

    /*
     * Plays the given card from the enemy's perspective against the player.
     * Mirrors the suit mapping of play() but with roles reversed: Spades deal
     * the full rank to the player (melee), Clubs deal rangedFalloff at the
     * current tile distance, Hearts heal the enemy (clamped at its type max),
     * and Diamonds shove the player one tile directly away from the enemy via
     * the package-private Player.push seam, dealing the shoveTier damage - plus
     * the wall-slam bonus when the push cannot move the player at all (Dec 14).
     * Spike damage on landing is handled inside push itself; this method does
     * not reimplement it.
     */
    public static void playAgainstPlayer(Card card, Enemy enemy, Player player, Board board) {
        switch (card.getSuit()) {
            case SPADES:
                int spadeDamage = meleeDamage(card);
                if (isFlanked(player.getRow(), player.getCol(), player.getFacing(),
                        enemy.getRow(), enemy.getCol())) {
                    spadeDamage += FLANK_BONUS;
                }
                player.takeDamage(spadeDamage);
                break;
            case CLUBS:
                player.takeDamage(rangedFalloff(card.getRank(), tileDistance(player, enemy)));
                break;
            case HEARTS:
                enemy.heal(card.getRank());
                break;
            case DIAMONDS:
                int dRowP = Integer.signum(player.getRow() - enemy.getRow());
                int dColP = Integer.signum(player.getCol() - enemy.getCol());
                int pbr = player.getRow();
                int pbc = player.getCol();
                player.push(board, dRowP, dColP);
                boolean playerMoved = player.getRow() != pbr || player.getCol() != pbc;
                int shoveDamage = shoveTier(card.getRank());
                if (!playerMoved) {
                    shoveDamage += WALL_SLAM_BONUS; // slammed into the blocker
                }
                player.takeDamage(shoveDamage);
                break;
            default:
                break;
        }
    }
}
