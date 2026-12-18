import java.awt.*;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.List;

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

    // Maximum number of cards the player can hold in hand at once
    public static final int MAX_HAND_SIZE = 4;

    // Number of health points the player starts with
    public static final int MAX_HEALTH = 20;

    // Damage dealt when stepping onto a spike tile
    public static final int SPIKE_DAMAGE = 3;

    // 0-indexed board position (changes as the player moves)
    private int row;
    private int col;

    // Which way the player is facing. Set at the TOP of move() from the
    // direction arguments so even a blocked move updates the facing.
    public enum Facing { UP, DOWN, LEFT, RIGHT }

    private Facing facing = Facing.DOWN;

    // The three walk sheets (down / up / side), set once by GamePanel after it
    // loads them. Any may be null (missing PNG); when the sheet for the
    // current facing is null, draw falls back to the old vector token.
    private SpriteSheet sheetDown;
    private SpriteSheet sheetUp;
    private SpriteSheet sheetSide;

    // Current walk-cycle frame; advances only while the unit is sliding,
    // holds 0 at rest.
    private int walkFrame = 0;

    // Remaining action points this turn
    private int actionPoints;

    // Current health, clamped to [0, maxHealth]
    private int health;

    // Number of coins collected so far
    private int coins;

    // Damage dealt when stepping onto a spike tile. Defaults to SPIKE_DAMAGE
    // so current behavior is preserved; SPIKE_BOOTS lowers it to 1.
    private int spikeDamage = SPIKE_DAMAGE;
    // Run-scaling ceilings (Dec 13 perks): IRON_HEART raises maxHealth,
    // SECOND_WIND raises maxActionPoints. Both start at the class constants.
    private int maxHealth = MAX_HEALTH;
    private int maxActionPoints = MAX_ACTION_POINTS;
    // LONG_BARREL: club shots lose 1 less damage to distance.
    private int falloffReduction = 0;
    // HEAVY_SHOVE: diamonds push the enemy one extra tile.
    private int shoveBonus = 0;
    // EXTRA_POCKET ("SPADE UP SLEEVE"): start every floor with a spade.
    private boolean floorBonusDraw = false;
    // LUCKY_CHIPS: coin pickups also heal 1.
    private boolean coinHeal = false;

    // Attack damage reduction applied to every hit the player takes. Defaults
    // to 0 so current behavior is preserved; ARMOR raises it to 1.
    private int damageReduction = 0;

    // Maximum number of cards the hand may hold. Defaults to MAX_HAND_SIZE so
    // current behavior is preserved; BIGGER_HAND raises it to 5.
    private int handLimit = MAX_HAND_SIZE;

    // True when CHEAP_CYCLE is owned: the first card cycle of each turn is
    // free. Defaults to false so current behavior is preserved.
    private boolean cheapCycle = false;

    // Whether the (free) first cycle of the current turn has been used yet.
    // Reset to true at the start of each turn by startTurn.
    private boolean firstCycleFree = true;

    // The player's hand of cards, never larger than MAX_HAND_SIZE.
    private final List<Card> hand;

    // The player starts on the 4th column and 6th row (1-indexed) -> (row 5, col 3)
    public Player() {
        this.row = 5;
        this.col = 3;
        this.actionPoints = maxActionPoints;
        this.health = MAX_HEALTH;
        this.coins = 0;
        this.hand = new ArrayList<>();
    }

    /*
     * Package-private constructor that seeds the hand with a copy of the given
     * cards. The public API only ever produces even-sized or full hands, so this
     * seam lets tests exercise the odd-size draw cap (a hand of 3 draws 1).
     */
    Player(List<Card> startingHand) {
        this();
        this.hand.addAll(startingHand);
    }

    /*
     * Package-private constructor that places an empty-handed player at the given
     * board position with full stats. This is a read-only positioning seam for
     * tests (e.g. CardEffects zone geometry at the board center and corners); it
     * does not move through the board or trigger any tile effects.
     */
    Player(int row, int col) {
        this();
        this.row = row;
        this.col = col;
    }

    public int getRow() {
        return row;
    }

    public int getCol() {
        return col;
    }

    // The direction the player is currently facing (default DOWN).
    public Facing getFacing() {
        return facing;
    }

    /*
     * Sets the three walk sheets once. GamePanel calls this after loading the
     * PNGs (and again on each reset for the fresh player). Any argument may be
     * null; a null sheet for the current facing selects the vector fallback.
     */
    void setSpriteSheets(SpriteSheet down, SpriteSheet up, SpriteSheet side) {
        this.sheetDown = down;
        this.sheetUp = up;
        this.sheetSide = side;
    }

    /*
     * Maps a one-tile move delta to the facing it implies. (0, 0) — never
     * produced by the key handler — leaves the facing unchanged.
     */
    private void setFacingFromDelta(int dRow, int dCol) {
        if (dRow < 0) {
            facing = Facing.UP;
        } else if (dRow > 0) {
            facing = Facing.DOWN;
        } else if (dCol < 0) {
            facing = Facing.LEFT;
        } else if (dCol > 0) {
            facing = Facing.RIGHT;
        }
    }

    public int getActionPoints() {
        return actionPoints;
    }

    public int getHealth() {
        return health;
    }

    public int getCoins() {
        return coins;
    }

    /*
     * Adds the given amount to the player's coin total (used for stage
     * payouts and for carrying a run's coins across stages). Negative amounts
     * are ignored so the balance never decreases or goes below zero.
     */
    public void addCoins(int amount) {
        if (amount > 0) {
            this.coins += amount;
        }
    }

    /*
     * Removes up to the given amount from the player's coin balance, floored at
     * 0. Used by the shop when a perk is bought.
     */
    public void deductCoins(int amount) {
        this.coins -= amount;
        if (this.coins < 0) {
            this.coins = 0;
        }
    }

    /*
     * Applies the given perk's one-time effect to this player. Each perk raises
     * its corresponding field from the default value; calling it twice for the
     * same perk has no further effect (the shop only records each once).
     */
    public void applyPerk(Perk perk) {
        switch (perk) {
            case SPIKE_BOOTS:
                this.spikeDamage = 1;
                break;
            case ARMOR:
                this.damageReduction = 1;
                break;
            case BIGGER_HAND:
                this.handLimit = 5;
                break;
            case CHEAP_CYCLE:
                this.cheapCycle = true;
                this.firstCycleFree = true;
                break;
            case IRON_HEART:
                this.maxHealth += 4;
                heal(4);
                break;
            case SECOND_WIND:
                this.maxActionPoints += 1;
                break;
            case LONG_BARREL:
                this.falloffReduction = 1;
                break;
            case HEAVY_SHOVE:
                this.shoveBonus = 1;
                break;
            case EXTRA_POCKET:
                this.floorBonusDraw = true;
                break;
            case LUCKY_CHIPS:
                this.coinHeal = true;
                break;
            default:
                break;
        }
    }

    public int getMaxHealth() {
        return maxHealth;
    }

    // The perk-scaled max AP (SECOND_WIND) - the HUD must show this, not the
    // MAX_ACTION_POINTS constant, or the bar under-reads a raised cap.
    public int getMaxActionPoints() {
        return maxActionPoints;
    }

    public int getFalloffReduction() {
        return falloffReduction;
    }

    public int getShoveBonus() {
        return shoveBonus;
    }

    public boolean hasFloorBonusDraw() {
        return floorBonusDraw;
    }

    /*
     * EXTRA_POCKET hook ("SPADE UP SLEEVE", Dec 14 rework, Edward): the first
     * spade in the draw pile joins the hand at floor start - the approach
     * turns are always loaded, so arrival at the flank always has its payoff
     * card. Falls back to a plain draw when no spade remains in the pile
     * (every spade is already in the hand). MAY OVERFLOW the hand limit by
     * one (Dec 14 ruling): the floor-start turn-draw already refills to the
     * cap, so a cap-respecting bonus would almost never fire; the overflow is
     * self-correcting (turn draws only refill to the limit), so the hand never
     * exceeds handLimit + 1. This never touches the run-start club guarantee
     * (ensureOpeningClub): the club swap happens once at the initial deal,
     * before any perk can be owned, and the pull here only ADDS a card.
     * Called by GamePanel in startStage.
     */
    void drawFloorBonus(Deck deck) {
        if (!floorBonusDraw) {
            return;
        }
        Card spade = deck.drawFirstMatch(c -> c.getSuit() == Card.Suit.SPADES);
        hand.add(spade != null ? spade : deck.draw());
    }

    // A defensive copy of the player's hand, in hand order (mirrors Deck.getDiscardPile).
    public List<Card> getHand() {
        return new ArrayList<>(hand);
    }

    // Starts a new turn by refilling the player's action points
    public void endTurn() {
        this.actionPoints = maxActionPoints;
    }

    /*
     * Deals the initial hand of MAX_HAND_SIZE cards from the top of the deck,
     * then guarantees the opening hand contains at least one Club. Called once at
     * the start of the game (GamePanel construction). If the dealt hand has no
     * Club, the first Club in the draw pile is swapped into slot 0 and the card
     * that was there goes back into the draw pile in the Club's place. This biases
     * position only: the deck's contents and total count are unchanged.
     */
    public void dealInitialHand(Deck deck) {
        for (int i = 0; i < handLimit; i++) {
            hand.add(deck.draw());
        }
        ensureOpeningClub(deck);
    }

    /*
     * Ensures the just-dealt opening hand holds at least one Club, using the
     * position-biased swap described on dealInitialHand. Does nothing when the
     * hand already has a Club, is empty, or no Club remains in the draw pile.
     */
    private void ensureOpeningClub(Deck deck) {
        for (Card c : hand) {
            if (c.getSuit() == Card.Suit.CLUBS) {
                return;
            }
        }
        if (hand.isEmpty()) {
            return;
        }
        Card displaced = hand.get(0);
        Card club = deck.swapFirstMatch(displaced, c -> c.getSuit() == Card.Suit.CLUBS);
        if (club != null) {
            hand.set(0, club);
        }
    }

    /*
     * Draws up to two cards from the deck at the start of a turn, without ever
     * exceeding MAX_HAND_SIZE: a full hand draws nothing, a hand of one below the
     * max draws one, and any smaller hand draws two.
     */
    public void startTurn(Deck deck) {
        firstCycleFree = true;
        int toDraw = handLimit - hand.size();
        if (toDraw > 2) {
            toDraw = 2;
        }
        for (int i = 0; i < toDraw; i++) {
            hand.add(deck.draw());
        }
    }

    /*
     * Cycles the card at the given hand index: costs one action point, discards
     * that card face-up to the deck, and draws one replacement from the top. The
     * replacement takes the cycled card's index, keeping the hand size stable.
     * Does nothing on an out-of-range index or with zero action points.
     */
    public void cycle(Deck deck, int index) {
        if (index < 0 || index >= hand.size()) {
            return;
        }
        // The first cycle of the turn is free when CHEAP_CYCLE is owned; every
        // other cycle still costs one action point (and needs one available).
        boolean free = cheapCycle && firstCycleFree;
        if (!free && actionPoints <= 0) {
            return;
        }
        Card cycled = hand.remove(index);
        deck.discard(cycled);
        hand.add(index, deck.draw());
        if (free) {
            firstCycleFree = false;
        } else {
            this.actionPoints--;
        }
    }

    /*
     * Reduces the player's health by the given amount. Health never drops below
     * 0. Nothing currently calls this yet (spike damage comes in a later step).
     */
    public void takeDamage(int amount) {
        int reduced = amount - damageReduction;
        if (reduced < 0) {
            reduced = 0;
        }
        this.health -= reduced;
        if (this.health < 0) {
            this.health = 0;
        }
    }

    /*
     * Increases the player's health by the given amount, capped at maxHealth.
     * Used by the Hearts card effect.
     */
    public void heal(int amount) {
        this.health += amount;
        if (this.health > maxHealth) {
            this.health = maxHealth;
        }
    }

    /*
     * Removes exactly one action point. Used by CardEffects when a card is played.
     */
    public void spendActionPoint() {
        if (this.actionPoints > 0) {
            this.actionPoints--;
        }
    }

    /*
     * Removes the first occurrence of the given card from the hand, if present.
     * Used by CardEffects when a card is played.
     */
    public void removeCardFromHand(Card card) {
        this.hand.remove(card);
    }

    /*
     * Attempts to move the player by (dRow, dCol). The move succeeds only if the
     * player still has action points and the destination is on the board and not
     * a table (spikes and coins are walkable). A successful move costs one action
     * point. Bounds and walkability checks are delegated to Board.
     */
    public void move(Board board, int dRow, int dCol) {
        // Set at the TOP from the direction arguments: even a move that is
        // then blocked (no AP, table, or board edge) updates the facing.
        setFacingFromDelta(dRow, dCol);
        if (actionPoints <= 0) {
            return;
        }
        int newRow = row + dRow;
        int newCol = col + dCol;
        if (board.isWalkable(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
            this.actionPoints--;

            applyEnteredTileEffects(board, newRow, newCol);
        }
    }

    /*
     * Attempts to move the player by (dRow, dCol) with an occupied-tile check:
     * the destination may not be the tile the given enemy currently stands on,
     * just as it may not be a table. A move blocked by the enemy does not
     * happen and costs no action points, but the facing still updates (the
     * facing is set at the top, mirroring move(Board, int, int)). A null enemy
     * degrades to plain board-only blocking. Used by the arrow-key handler so
     * the player can never walk onto the enemy's tile.
     */
    public void move(Board board, int dRow, int dCol, Enemy enemy) {
        moveGroup(board, dRow, dCol, enemy == null ? List.of() : List.of(enemy));
    }

    // Group-aware movement: every living body blocks; corpses never do.
    void moveGroup(Board board, int dRow, int dCol, List<Enemy> enemies) {
        setFacingFromDelta(dRow, dCol);
        if (actionPoints <= 0) {
            return;
        }
        int newRow = row + dRow;
        int newCol = col + dCol;
        if (isOccupied(enemies, newRow, newCol)) {
            return;
        }
        if (board.isWalkable(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
            this.actionPoints--;

            applyEnteredTileEffects(board, newRow, newCol);
        }
    }

    /*
     * Post-clear free walk (Dec 14, Edward): once the floor's champion is
     * down, walking costs no AP - there is no fight left to budget for.
     * Identical to move() otherwise: facing, the enemy-tile block, coins,
     * spikes. Package-private: GamePanel calls it when the clear is handled.
     */
    void moveFree(Board board, int dRow, int dCol, Enemy enemy) {
        moveFreeGroup(board, dRow, dCol, enemy == null ? List.of() : List.of(enemy));
    }

    void moveFreeGroup(Board board, int dRow, int dCol, List<Enemy> enemies) {
        setFacingFromDelta(dRow, dCol);
        int newRow = row + dRow;
        int newCol = col + dCol;
        if (isOccupied(enemies, newRow, newCol)) {
            return;
        }
        if (board.isWalkable(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
            applyEnteredTileEffects(board, newRow, newCol);
        }
    }

    // True while the CHEAP_CYCLE free first cycle of the turn is unused.
    public boolean hasFreeCycleLeft() {
        return cheapCycle && firstCycleFree;
    }

    /*
     * One diamond-dash step (Dec 14): like move() but with no AP cost - the
     * dash is paid for by the card's play. Facing updates, the enemy's tile
     * blocks, and coins/spikes apply per tile entered. Package-private: only
     * the CardEffects diamond path uses it.
     */
    void dashStep(Board board, int dRow, int dCol, Enemy enemy) {
        dashStepGroup(board, dRow, dCol, enemy == null ? List.of() : List.of(enemy));
    }

    void dashStepGroup(Board board, int dRow, int dCol, List<Enemy> enemies) {
        setFacingFromDelta(dRow, dCol);
        int newRow = row + dRow;
        int newCol = col + dCol;
        if (isOccupied(enemies, newRow, newCol)) {
            return;
        }
        if (board.isWalkable(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
            applyEnteredTileEffects(board, newRow, newCol);
        }
    }

    private static boolean isOccupied(List<Enemy> enemies, int r, int c) {
        for (Enemy enemy : enemies) {
            if (enemy != null && enemy.isAlive() && enemy.getRow() == r && enemy.getCol() == c) {
                return true;
            }
        }
        return false;
    }

    /*
     * Teleports the player to a tile with no tile effects and no AP cost.
     * Package-private seam: GamePanel uses it to place the persisted player
     * on the spawn cell when a new floor begins (Dec 13 endless run).
     */
    void setPosition(int newRow, int newCol) {
        this.row = newRow;
        this.col = newCol;
    }

    /*
     * Pushes the player one tile by (dRow, dCol) with no action-point cost. This
     * is the enemy Diamond shove seam: it clamps at board edges and tables (the
     * move simply does not happen when the destination is not walkable) and, on a
     * successful push onto a spike, deals SPIKE_DAMAGE. Unlike move(), a pushed
     * player never collects a coin — coin pickup is only for the player's own
     * voluntary steps. Package-private: only the enemy AI's card-play path uses it.
     */
    void push(Board board, int dRow, int dCol) {
        push(board, dRow, dCol, List.of());
    }

    // Group-aware shove path: a living enemy body is as solid as a table.
    // The original overload remains unchanged for solo enemies and the Dealer.
    void push(Board board, int dRow, int dCol, List<Enemy> enemies) {
        int newRow = row + dRow;
        int newCol = col + dCol;
        for (Enemy enemy : enemies) {
            if (enemy != null && enemy.isAlive()
                    && enemy.getRow() == newRow && enemy.getCol() == newCol) {
                return;
            }
        }
        if (board.isWalkable(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
            if (board.getTile(newRow, newCol) == Board.TileType.SPIKE) {
                takeDamage(spikeDamage);
            }
        }
    }

    /*
     * Applies the effects of entering the tile at (row, col). Coin tiles are
     * collected (removed from the board, coin counter incremented). Spike tiles
     * deal SPIKE_DAMAGE to the player but remain spikes.
     */
    private void applyEnteredTileEffects(Board board, int row, int col) {
        Board.TileType tile = board.getTile(row, col);
        if (tile == Board.TileType.COIN) {
            board.setTile(row, col, Board.TileType.FLOOR);
            this.coins++;
            if (coinHeal) {
                heal(1);
            }
        } else if (tile == Board.TileType.SPIKE) {
            takeDamage(spikeDamage);
        }
    }

    /*
     * Draws the player at the given visual pixel position (the top-left corner
     * of the cell, in doubles so the eased slide position can be used) inside
     * a cell x cell square. Picks the sheet by facing — the side sheet is
     * mirrored horizontally when facing LEFT — cycles the 4 frames ONLY while
     * sliding, and holds frame 0 at rest. A nearest-neighbor interpolation
     * hint keeps the scaled sprite crisp. When the sheet for the current
     * facing is null, falls back to the old vector circle token.
     */
    public void draw(Graphics2D g, double x, double y, int cell, boolean sliding) {
        SpriteSheet sheet;
        boolean mirror;
        switch (facing) {
            case UP:
                sheet = sheetUp;
                mirror = false;
                break;
            case LEFT:
                sheet = sheetSide;
                mirror = true;
                break;
            case RIGHT:
                sheet = sheetSide;
                mirror = false;
                break;
            case DOWN:
            default:
                sheet = sheetDown;
                mirror = false;
                break;
        }

        int cellX = (int) Math.round(x);
        int cellY = (int) Math.round(y);
        if (sheet == null) {
            drawToken(g, cellX, cellY, cell);
            return;
        }

        walkFrame = sliding ? (walkFrame + 1) % sheet.frameCount() : 0;

        Object oldHint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        AffineTransform oldTransform = g.getTransform();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (mirror) {
            g.translate(cellX + cell, cellY);
            g.scale(-1, 1);
            g.drawImage(sheet.getFrame(walkFrame), 0, 0, cell, cell, null);
        } else {
            g.drawImage(sheet.getFrame(walkFrame), cellX, cellY, cell, cell, null);
        }
        g.setTransform(oldTransform);
        if (oldHint != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }

    /*
     * The old vector fallback: a plain circle centered within the given cell
     * square, drawn when the sprite sheet for the current facing is null.
     */
    private void drawToken(Graphics2D g, int cellX, int cellY, int cell) {
        // Inset the circle so it fits comfortably inside the square
        int inset = cell / 6;
        int size = cell - 2 * inset;
        int cx = cellX + (cell - size) / 2;
        int cy = cellY + (cell - size) / 2;

        g.setColor(Color.WHITE);
        g.fillOval(cx, cy, size, size);
        g.setColor(Color.BLACK);
        g.drawOval(cx, cy, size, size);
    }
}
