import java.awt.*;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.List;

/**
 * Enemy class
 * A simple enemy that occupies one board cell (row, col) and draws itself
 * as a red circle fitting inside that square. Has a type (BOUNCER or SLINGER)
 * that determines its HP and attack presets. The enemy hand is data-only:
 * cards are dealt at spawn and drawn up each turn, but contents are not
 * exposed (mirrors the Deck draw pile API which exposes count but not
 * contents). Each enemy type has a signature movement/attack backbone
 * (Bouncer: charge + walk + punch; Slinger: snipe + flee) and, on top of
 * that backbone, plays cards with its leftover action points using a
 * per-type card policy. The hand size is bounded by handLimit (4 by
 * default; a future Dealer row raises it to 6).
 *
 * @author Edward Jin
 * @version December 2026
 */

class Enemy {

    // Number of cards dealt to the enemy hand at spawn (mirrors Player.MAX_HAND_SIZE)
    public static final int MAX_HAND_SIZE = 4;

    // Maximum number of cards this enemy may hold in hand at once. Defaults to
    // MAX_HAND_SIZE; a seam for the future Dealer row, which raises it to 6.
    // dealInitialHand and drawUpTo both respect this cap.
    private int handLimit = MAX_HAND_SIZE;

    // Action points the enemy has at the start of its own turn (mirrors Player.MAX_ACTION_POINTS).
    public static final int MAX_ACTION_POINTS = 3;

    // Damage the Bouncer takes for each spike tile its charge crosses.
    public static final int SPIKE_DAMAGE = 3;

    // Enemy type presets: each carries its own max health and attack value.
    public enum EnemyType {
        BOUNCER(30, 5),
        SLINGER(14, 3),
        // DEALER placeholder presets; the Dealer row replaces this policy.
        DEALER(26, 4);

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

    // Which way the enemy is facing (mirrors Player.Facing). Updated from the
    // direction of each movement so the walk sprite matches the motion.
    public enum Facing { UP, DOWN, LEFT, RIGHT }

    private Facing facing = Facing.DOWN;

    // The three walk sheets (down / up / side), shared with the player's
    // assets and set once by GamePanel. Any may be null; a null sheet for the
    // current facing keeps the old red-circle vector token.
    private SpriteSheet sheetDown;
    private SpriteSheet sheetUp;
    private SpriteSheet sheetSide;

    // Current walk-cycle frame; advances only while the unit is sliding.
    private int walkFrame = 0;

    // Current health, clamped to [0, type max]
    private int health;
    // Type preset max health plus any run-scaling bonus.
    private int maxHealth;

    // Damage dealt when this enemy attacks (from type preset)
    private final int attack;

    // The enemy's hand of cards, never larger than handLimit.
    private final List<Card> hand;

    // Action points remaining this enemy turn; refreshed to MAX_ACTION_POINTS at
    // the start of takeTurn.
    private int actionPoints;

    // The card this enemy most recently played THIS turn, or null. Set by each
    // do-* card-play beat and cleared by each non-card do-* beat, so GamePanel
    // can flash the played card face-up in the enemy strip for that tick.
    // Returns Card (not List), so this is safe for the reflection pin in
    // EnemyTest that forbids any public List-returning method.
    private Card lastPlayedCard;

    // The shared deck this enemy draws from, set by dealInitialHand / drawUpTo
    // so the card-play beats can discard back into it without re-passing it.
    private Deck deck;

    // Non-Dealer group context, installed by HouseAI. Null preserves the
    // original solo behavior. Living housemates block movement and shove
    // landings, and HouseAI mirrors the shared AP into this field only while
    // reusing the existing granular movement/signature methods.
    private List<Enemy> houseEnemies;

    // Per-turn flags for the Dealer card policy; both reset by beginCardTurn.
    private boolean meleeUsed;
    private boolean cycledThisTurn;

    /*
     * Creates an enemy of the given type at the specified board position.
     * The caller is responsible for ensuring (row, col) is a clean floor tile,
     * mirroring the same spawn condition the Player uses.
     */
    public Enemy(EnemyType type, int row, int col) {
        this(type, row, col, 0, 0);
    }

    /*
     * Champion constructor with run-scaling bonuses (Dec 13 endless floors):
     * max health and attack are the type presets plus the given bonuses, so
     * deeper floors hit harder and soak more without new enemy types.
     */
    public Enemy(EnemyType type, int row, int col, int hpBonus, int attackBonus) {
        this.type = type;
        this.row = row;
        this.col = col;
        this.maxHealth = type.getMaxHealth() + hpBonus;
        this.health = this.maxHealth;
        this.attack = type.getAttack() + attackBonus;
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

    // The direction the enemy is currently facing.
    public Facing getFacing() {
        return facing;
    }

    /*
     * Sets the three walk sheets once (shared with the player's assets).
     * GamePanel calls this after loading the PNGs. Any argument may be null;
     * a null sheet for the current facing keeps the drawn vector token.
     */
    void setSpriteSheets(SpriteSheet down, SpriteSheet up, SpriteSheet side) {
        this.sheetDown = down;
        this.sheetUp = up;
        this.sheetSide = side;
    }

    // Sets the facing from a movement delta, the way Player.setFacingFromDelta does.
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

    public int getHealth() {
        return health;
    }

    // The run-scaled max health (type preset plus any floor bonus) - the HUD
    // must show this, not the type preset, or a buffed champion reads as
    // overhealed (Dec 14 playtest: the +8 Dealer displayed 16/8).
    public int getMaxHealth() {
        return maxHealth;
    }

    public int getAttack() {
        return attack;
    }

    // Remaining action points for the current enemy turn.
    public int getActionPoints() {
        return actionPoints;
    }

    // Refreshes the enemy's action points to the per-turn maximum. Called by
    // takeTurn at the start of each enemy turn.
    public void refreshActionPoints() {
        this.actionPoints = MAX_ACTION_POINTS;
    }

    // HouseAI resource/occupancy seams. Package-private: solo callers and the
    // Dealer never need them, and no hand contents become publicly visible.
    void setHouseActionPoints(int points) {
        this.actionPoints = points;
    }

    void setHouseEnemies(List<Enemy> enemies) {
        this.houseEnemies = enemies;
    }

    private boolean isHousemateAt(int r, int c) {
        if (houseEnemies == null) {
            return false;
        }
        for (Enemy other : houseEnemies) {
            if (other != this && other.isAlive() && other.row == r && other.col == c) {
                return true;
            }
        }
        return false;
    }

    /*
     * Deals the initial hand of handLimit cards from the top of the deck.
     * Called once at the start of the game (GamePanel construction). Further
     * drawing happens at the start of each enemy turn via drawUpTo.
     */
    public void dealInitialHand(Deck deck) {
        this.deck = deck;
        for (int i = 0; i < handLimit; i++) {
            hand.add(deck.draw());
        }
    }

    // Number of cards in the enemy's hand (count only, contents not exposed).
    public int getHandCount() {
        return hand.size();
    }

    /*
     * Test seam (Dec 13, DealerTest): puts a specific card into the hand and
     * sets the deck the Dealer will cycle/discard into. Window-free tests
     * need to control the hand's contents exactly; production never calls
     * this. Same package-private category as the Player(List<Card>) and
     * Deck.swapFirstMatch seams.
     */
    void dealForTest(Deck deck, Card card) {
        this.deck = deck;
        hand.add(card);
    }

    /*
     * Returns the card at the given index in the hand. Package-private (not
     * public) so it does not trip EnemyTest's check that Enemy exposes no
     * public List-returning method. GamePanel uses this to render the Dealer's
     * hand face-up on the top strip.
     */
    Card getCardAt(int index) {
        return hand.get(index);
    }

    /*
     * Raises the hand cap to the given size (a seam for the Dealer row, which
     * sets it to 6). Only affects future drawing; it never discards held cards.
     */
    void setHandLimit(int limit) {
        this.handLimit = limit;
    }

    /*
     * Draws up to two cards from the deck at the start of the enemy's turn,
     * without ever exceeding handLimit: a full hand draws nothing, a hand one
     * below the cap draws one, and any smaller hand draws two. Mirrors
     * Player.startTurn's draw rule. Called by GamePanel at enemy turn start;
     * it is intentionally NOT called from takeTurn so that takeTurn(Board,
     * Player) keeps its exact signature and behavior for empty hands.
     */
    public void drawUpTo(Deck deck) {
        this.deck = deck;
        int toDraw = handLimit - hand.size();
        if (toDraw > 2) {
            toDraw = 2;
        }
        for (int i = 0; i < toDraw; i++) {
            hand.add(deck.draw());
        }
    }

    /*
     * Increases this enemy's health by the given amount, capped at the type
     * preset's max health. The clamp mirrors Player.heal. Used by the enemy
     * Hearts card effect (which heals the enemy that played it).
     */
    public void heal(int amount) {
        this.health += amount;
        if (this.health > maxHealth) {
            this.health = maxHealth;
        }
    }

    // The card this enemy most recently played this turn, or null.
    public Card getLastPlayedCard() {
        return lastPlayedCard;
    }

    /*
     * Clears lastPlayedCard back to null. GamePanel calls this after it has
     * finished displaying the dealer's played-card beat, so the next beat
     * starts clean.
     */
    public void clearLastPlayedCard() {
        lastPlayedCard = null;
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
        setFacingFromDelta(dRow, dCol);
        int newRow = row + dRow;
        int newCol = col + dCol;
        if (board.isWalkable(newRow, newCol) && !isHousemateAt(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
        }
    }

    /*
     * Pushes the enemy one tile by (dRow, dCol) with NO facing change: a shove
     * is a push, not a spin (Edward's Dec 14 lock). This kills the pinned-trap
     * loop where the shove turned the enemy's back and every follow-up spade
     * flanked it for free; flanking now costs walking around. Symmetric with
     * Player.push, which also never turns. Plain walkability clamp; spike
     * damage on landing is the caller's concern (applyShove adds it).
     * Package-private: only the CardEffects shove path uses it.
     */
    void pushed(Board board, int dRow, int dCol) {
        int newRow = row + dRow;
        int newCol = col + dCol;
        if (board.isWalkable(newRow, newCol) && !isHousemateAt(newRow, newCol)) {
            this.row = newRow;
            this.col = newCol;
        }
    }

    /*
     * Executes the Bouncer's turn: if not alive, does nothing; otherwise
     * refreshes action points and composes the granular steps in order — the
     * charge (doCharge), as many walk steps as fit (doWalkStep), then the
     * attack evaluation (doAttackIfAdjacent). The net behavior is unchanged:
     *
     * Charge: 1 AP, first action of the turn. A straight line of 2 tiles along
     * the farthest axis (larger gap; row wins ties) toward the player, halting
     * before a table, the board edge, or the player's tile (impassable, like a
     * table — no impact damage). Spikes are NOT avoided: each spike tile the
     * charge enters deals SPIKE_DAMAGE to the Bouncer, with no stun and no AP
     * loss. There is no adjacency stop: the charge always attempts both tiles
     * unless halted by a table, the edge, or the player's tile. When already
     * adjacent (or out of AP) the path is naturally empty and the charge
     * skips itself (no AP spent).
     *
     * Walk: 1 AP per tile while AP remains, greedy larger-gap axis policy
     * (row wins ties), avoiding spikes, stopping as soon as the Bouncer is
     * adjacent.
     *
     * Attack: 1 AP, once, when adjacent at the end of the movement phases.
     *
     * GamePanel drives the same granular steps one per animation tick so the
     * enemy's mutations are visible individually instead of landing in a
     * single repaint.
     */
    public void takeTurn(Board board, Player player) {
        if (!isAlive()) {
            return;
        }

        refreshActionPoints();
        if (type == EnemyType.SLINGER) {
            beginCardTurn();
            // Attack beat: aligned = highest club if its falloff beats the
            // Snipe, else the fixed Snipe; not aligned = reposition-to-fire.
            if (!doSlingerAttack(board, player)) {
                List<int[]> plan = repositionPlan(board, player.getRow(), player.getCol());
                for (int[] step : plan) {
                    doRepositionStep(board, player, step);
                }
                if (!plan.isEmpty()) {
                    doSlingerAttack(board, player);
                }
            }
            // Flee with the remaining AP except a reserved last point...
            while (actionPoints > 1 && doFleeStep(board, player)) {
                // one tile per step; the loop re-checks AP each time
            }
            // ...which buys the exit cards: a diamond escape shove when
            // adjacent, a fitting heart when hurt, else muck the worst card.
            while (doSlingerLastBeat(board, player)) {
                // one card beat per call
            }
            while (doFleeStep(board, player)) {
                // anything left over after the card beats still flees
            }
        } else if (type == EnemyType.DEALER) {
            beginCardTurn();
            while (doDealerAction(board, player)) {
                // one first-applicable policy step per call; the loop
                // re-checks until no step applies
            }
        } else {
            beginCardTurn();
            doCharge(board, player);
            while (doWalkStep(board, player)) {
                // one tile per step; the loop re-checks AP and adjacency each time
            }
            // Melee once per turn: the highest spade when held, else the
            // fixed punch - never both.
            doMeleeOnce(board, player);
            // Cards spend the change: a fitting heart, a shove onto its own
            // spikes, then muck the worst card.
            while (doBouncerCardBeat(board, player)) {
                // one card beat per call
            }
        }
    }

    /*
     * Executes the Bouncer's charge: 1 AP, a straight line of 2 tiles along the
     * farthest axis toward the player (the exact path chargePath computes).
     * The charge skips itself (empty list returned, no AP spent) when out of
     * AP or when the path is empty — which is the natural outcome when already
     * adjacent (the farthest axis points through the player's impassable tile,
     * so the first tile is blocked) or when the first tile is a table/edge.
     * There is no special-case adjacency check here; chargePath decides. Each
     * spike tile entered deals SPIKE_DAMAGE (no stun, no AP loss); all path
     * tiles are entered even if the charge kills the Bouncer. Returns the tiles
     * actually entered (empty list when skipped).
     *
     * Package-private (not public) so it does not trip EnemyTest's check that
     * Enemy exposes no public List-returning method (hand contents stay
     * hidden). GamePanel and the tests are in the same package.
     */
    List<int[]> doCharge(Board board, Player player) {
        if (actionPoints < 1) {
            return new ArrayList<>();
        }
        List<int[]> charge = chargePath(board, player.getRow(), player.getCol());
        if (!charge.isEmpty()) {
            actionPoints -= 1;
            for (int[] tile : charge) {
                setFacingFromDelta(tile[0] - this.row, tile[1] - this.col);
                this.row = tile[0];
                this.col = tile[1];
                if (board.getTile(this.row, this.col) == Board.TileType.SPIKE) {
                    takeDamage(SPIKE_DAMAGE); // damage only; no stun, no AP loss
                }
            }
        }
        return charge;
    }

    /*
     * Executes a single walk step: 1 AP, one tile along the greedy larger-gap
     * axis (row wins ties), avoiding spikes, never entering the player's
     * tile. Returns false (no AP spent) when out of AP, already adjacent, or
     * no legal reducing step exists.
     */
    boolean doWalkStep(Board board, Player player) {
        if (actionPoints < 1 || manhattan(player) <= 1) {
            return false;
        }
        int[] step = nextWalkStep(board, player);
        if (step == null) {
            return false;
        }
        setFacingFromDelta(step[0] - this.row, step[1] - this.col);
        this.row = step[0];
        this.col = step[1];
        actionPoints -= 1;
        return true;
    }

    /*
     * Executes the attack: 1 AP, once, only when orthogonally adjacent
     * (Manhattan distance == 1). Returns whether the attack landed.
     */
    boolean doAttackIfAdjacent(Player player) {
        if (manhattan(player) != 1 || actionPoints < 1) {
            return false;
        }
        // Flanking is symmetric (Dec 14): punching from behind the player's
        // facing deals +2, same as the player's spades from behind ours.
        int damage = attack;
        if (CardEffects.isFlanked(player.getRow(), player.getCol(), player.getFacing(),
                this.row, this.col)) {
            damage += CardEffects.FLANK_BONUS;
        }
        player.takeDamage(damage);
        actionPoints -= 1;
        return true;
    }

    /*
     * The Bouncer's melee beat (Dec 13 card play): 1 AP, once per turn,
     * adjacent only. The highest spade in hand is played through the
     * enemy-to-player card path (and latched for the strip); with no spade,
     * the fixed punch fires. A spade REPLACES the punch - never both.
     */
    boolean doMeleeOnce(Board board, Player player) {
        if (meleeUsed || actionPoints < 1 || manhattan(player) != 1) {
            return false;
        }
        Card spade = highestInHand(Card.Suit.SPADES);
        if (spade != null) {
            playCardAgainstPlayer(spade, player, board);
        } else {
            doAttackIfAdjacent(player);
        }
        meleeUsed = true;
        return true;
    }

    /*
     * One Bouncer card-seasoning beat ("cards spend the change"): a fitting
     * heart when hurt, then a diamond shove ONLY when the landing tile is a
     * spike (it throws you onto its traps; never a shove that frees you),
     * then muck the worst card once per turn. Returns whether anything ran.
     */
    boolean doBouncerCardBeat(Board board, Player player) {
        if (doHealBeat(board, player)) {
            return true;
        }
        if (doBouncerShoveBeat(board, player)) {
            return true;
        }
        return doCycleBeat();
    }

    /*
     * One Slinger last-AP beat: the exit cards bought with the reserved
     * point - a diamond escape shove when adjacent (shove = the escape
     * tool), a fitting heart when hurt, then muck the worst card once per
     * turn (spades are cycle food: "weak up close" stays true). Returns
     * whether anything ran.
     */
    boolean doSlingerLastBeat(Board board, Player player) {
        if (doSlingerEscapeBeat(board, player)) {
            return true;
        }
        if (doHealBeat(board, player)) {
            return true;
        }
        return doCycleBeat();
    }

    // The heal beat shared by all three policies: play the highest heart
    // that fits the missing health without overhealing.
    boolean doHealBeat(Board board, Player player) {
        if (actionPoints < 1) {
            return false;
        }
        Card heart = bestFittingHeart();
        if (heart == null) {
            return false;
        }
        playCardAgainstPlayer(heart, player, board);
        return true;
    }

    // Bouncer shove: adjacent, diamond in hand, and the landing tile is a
    // spike - the gate the Dealer never needed (its pick was uniform).
    boolean doBouncerShoveBeat(Board board, Player player) {
        if (actionPoints < 1 || manhattan(player) != 1) {
            return false;
        }
        Card diamond = highestInHand(Card.Suit.DIAMONDS);
        if (diamond == null) {
            return false;
        }
        int[] landing = shoveLandingTile(board, player);
        if (board.getTile(landing[0], landing[1]) != Board.TileType.SPIKE) {
            return false; // never a shove that frees the player
        }
        playCardAgainstPlayer(diamond, player, board);
        return true;
    }

    // Slinger escape shove: adjacent with a diamond in hand.
    boolean doSlingerEscapeBeat(Board board, Player player) {
        if (actionPoints < 1 || manhattan(player) != 1) {
            return false;
        }
        Card diamond = highestInHand(Card.Suit.DIAMONDS);
        if (diamond == null) {
            return false;
        }
        playCardAgainstPlayer(diamond, player, board);
        return true;
    }

    // The cycle beat: muck the lowest card and draw a replacement, once per
    // turn, only when the card beats above it found nothing to do.
    boolean doCycleBeat() {
        if (cycledThisTurn || actionPoints < 1 || hand.isEmpty()) {
            return false;
        }
        cycleLowest();
        return true;
    }

    // The highest-rank heart that fits the missing health without
    // overhealing, or null at full health or when no heart fits.
    private Card bestFittingHeart() {
        int missing = maxHealth - health;
        if (missing <= 0) {
            return null;
        }
        Card best = null;
        for (Card c : hand) {
            if (c.getSuit() == Card.Suit.HEARTS && c.getRank() <= missing
                    && (best == null || c.getRank() > best.getRank())) {
                best = c;
            }
        }
        return best;
    }

    // Mucks the lowest-rank card face-up and draws a replacement into the
    // same slot. Assumes the hand is non-empty; spends 1 AP.
    private void cycleLowest() {
        int idx = indexOfLowestCard();
        Card cycled = hand.remove(idx);
        deck.discard(cycled);
        hand.add(idx, deck.draw());
        cycledThisTurn = true;
        actionPoints -= 1;
    }

    /*
     * Pure: the tile the player would occupy after a shove directly away from
     * this enemy, clamped the way Player.push clamps (off-board or a table
     * blocks the push; the player stays put). Gates the Bouncer's spike-only
     * diamond.
     */
    int[] shoveLandingTile(Board board, Player player) {
        int dr = Integer.signum(player.getRow() - this.row);
        int dc = Integer.signum(player.getCol() - this.col);
        int nr = player.getRow() + dr;
        int nc = player.getCol() + dc;
        if (board.isWalkable(nr, nc) && !isHousemateAt(nr, nc)) {
            return new int[] {nr, nc};
        }
        return new int[] {player.getRow(), player.getCol()};
    }

    /*
     * Slinger turn v2, composed of: refresh, one snipe evaluation
     * (doSnipeIfAligned); when that does not fire, a reposition-to-fire plan
     * (repositionPlan + doRepositionStep per planned step, then the snipe
     * evaluation again); then as many flee steps as fit (doFleeStep). The net
     * Slinger behavior is:
     *
     * Snipe: 1 AP, once per turn. When sharing a row or column with the
     * player with no table between (tables block line of sight; there is no
     * range limit), the Slinger deals its preset attack damage to the player.
     *
     * Reposition (v2): when not aligned, if a 1- or 2-step legal walk ends on
     * a tile with a clear line to the player, the Slinger walks it (1 AP per
     * step) and then fires. A reposition step must be in bounds, not a table,
     * not a spike, never the player's tile, and never end at Manhattan
     * distance 1 (it does not step into melee range to shoot). Candidate
     * order is deterministic: fewest steps first, directions tried
     * up/down/left/right (row axis first). On a 7x7 this fires most turns;
     * counter-play is breaking lines with the tables or approaching
     * diagonally (adjacent = it can only flee).
     *
     * Flee: 1 AP per step while AP remains. Each step moves one tile
     * maximizing the resulting Manhattan distance from the player (in bounds,
     * not a table, never the player's tile; row direction wins ties). Spikes
     * are skipped EXCEPT when every non-spike step ends orthogonally adjacent
     * to the player (then the best spike step is taken, dealing SPIKE_DAMAGE
     * — the same charge spike-damage path). Returns false (no AP spent) when
     * no step strictly increases the distance (cornered = hold).
     *
     * GamePanel drives the same granular steps one per animation tick so the
     * enemy's mutations are visible individually instead of landing in a
     * single repaint.
     */

    /*
     * Pure: computes the tiles of the Slinger's snipe line of sight from its
     * current position toward the player at (playerRow, playerCol). Non-empty
     * only when the Slinger shares the player's row or column AND no table
     * sits between them (tables block line of sight entirely; there is no
     * range limit). The line runs from the tile just past the Slinger to the
     * tile just before the player (exclusive of both endpoints — the Slinger's
     * own tile and the player's tile are not part of the line). Used by
     * doSnipeIfAligned for execution (non-empty means the snipe fires) and by
     * GamePanel for the telegraph. Returns an empty list when not aligned or
     * when a table blocks the line.
     *
     * Package-private (not public) so it does not trip EnemyTest's check that
     * Enemy exposes no public List-returning method. GamePanel and the tests
     * are in the same package.
     */
    List<int[]> snipeLine(Board board, int playerRow, int playerCol) {
        return snipeLineFrom(board, this.row, this.col, playerRow, playerCol);
    }

    /*
     * Pure static core of snipeLine: the line of sight FROM an arbitrary tile
     * (fromRow, fromCol), so repositionPlan can test hypothetical positions
     * without moving the Slinger. Same rules: aligned only, tables block.
     */
    static List<int[]> snipeLineFrom(Board board, int fromRow, int fromCol,
                                     int playerRow, int playerCol) {
        List<int[]> line = new ArrayList<>();
        boolean sameRow = fromRow == playerRow;
        boolean sameCol = fromCol == playerCol;
        if (!sameRow && !sameCol) {
            return line;
        }

        // Walk from just past this tile toward the player. A table anywhere
        // between blocks line of sight: return empty (no snipe, no telegraph).
        int stepR = sameRow ? 0 : ((playerRow > fromRow) ? 1 : -1);
        int stepC = sameRow ? ((playerCol > fromCol) ? 1 : -1) : 0;
        int r = fromRow + stepR;
        int c = fromCol + stepC;

        while (r != playerRow || c != playerCol) {
            if (r < 0 || r >= Board.SIZE || c < 0 || c >= Board.SIZE) {
                return new ArrayList<>();
            }
            if (board.getTile(r, c) == Board.TileType.TABLE) {
                return new ArrayList<>(); // table blocks line of sight
            }
            line.add(new int[] {r, c});
            r += stepR;
            c += stepC;
        }
        // The loop stops before adding the player's tile (exclusive endpoint).
        return line;
    }

    /*
     * The Slinger's attack beat (Dec 13 card play, signature primacy): 1 AP,
     * needs a clear snipe line. When the hand holds a club whose falloff
     * damage at the current distance beats the fixed Snipe, the highest such
     * club is played through the enemy-to-player card path (and latched as
     * lastPlayedCard for the strip); otherwise the fixed-3 Snipe fires.
     * Returns whether anything fired.
     */
    boolean doSlingerAttack(Board board, Player player) {
        if (actionPoints < 1) {
            return false;
        }
        if (snipeLine(board, player.getRow(), player.getCol()).isEmpty()) {
            return false;
        }
        int distance = manhattan(player);
        Card club = highestInHand(Card.Suit.CLUBS);
        if (club != null
                && CardEffects.rangedFalloff(club.getRank(), distance) > attack) {
            playCardAgainstPlayer(club, player, board);
            return true;
        }
        player.takeDamage(attack);
        actionPoints -= 1;
        return true;
    }

    /*
     * Executes the Slinger's snipe: 1 AP, once per turn. Fires only when the
     * snipe line is non-empty (aligned with no table between). Damage equals
     * the Slinger's preset attack. Returns whether the snipe fired.
     */
    boolean doSnipeIfAligned(Board board, Player player) {
        if (actionPoints < 1) {
            return false;
        }
        if (snipeLine(board, player.getRow(), player.getCol()).isEmpty()) {
            return false;
        }
        player.takeDamage(attack);
        actionPoints -= 1;
        return true;
    }

    /*
     * Pure: plans the Slinger's reposition-to-fire walk (v2). Returns 1 or 2
     * steps whose final tile has a clear snipe line to the player (tested
     * with snipeLineFrom without moving), or an empty list when no such walk
     * exists. A step is legal when the tile is in bounds, not a table, not a
     * spike, not the player's tile, and not at Manhattan distance 1 from the
     * player (the Slinger never steps into melee range to shoot). Candidates
     * are tried in a fixed deterministic order: all 1-step plans first
     * (fewest steps wins), directions up/down/left/right (row axis first).
     * Requires enough AP for the steps plus the snipe itself.
     */
    List<int[]> repositionPlan(Board board, int playerRow, int playerCol) {
        List<int[]> plan = new ArrayList<>();
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        if (actionPoints >= 2) { // 1 step + snipe
            for (int[] d : dirs) {
                int r1 = this.row + d[0];
                int c1 = this.col + d[1];
                if (!repositionStepLegal(board, r1, c1, playerRow, playerCol)) {
                    continue;
                }
                if (!snipeLineFrom(board, r1, c1, playerRow, playerCol).isEmpty()) {
                    plan.add(new int[] {r1, c1});
                    return plan;
                }
            }
        }
        if (actionPoints >= 3) { // 2 steps + snipe
            for (int[] d1 : dirs) {
                int r1 = this.row + d1[0];
                int c1 = this.col + d1[1];
                if (!repositionStepLegal(board, r1, c1, playerRow, playerCol)) {
                    continue;
                }
                for (int[] d2 : dirs) {
                    int r2 = r1 + d2[0];
                    int c2 = c1 + d2[1];
                    if (!repositionStepLegal(board, r2, c2, playerRow, playerCol)) {
                        continue;
                    }
                    if (!snipeLineFrom(board, r2, c2, playerRow, playerCol).isEmpty()) {
                        plan.add(new int[] {r1, c1});
                        plan.add(new int[] {r2, c2});
                        return plan;
                    }
                }
            }
        }
        return plan;
    }

    // One reposition step is legal when the tile is in bounds, not a table,
    // not a spike, not the player's tile, and not Manhattan-adjacent to the
    // player (keeps the Slinger out of melee range; distance 0 is impossible
    // because the player's tile is excluded).
    private boolean repositionStepLegal(Board board, int r, int c,
                                        int playerRow, int playerCol) {
        if (r < 0 || r >= Board.SIZE || c < 0 || c >= Board.SIZE) {
            return false;
        }
        Board.TileType tile = board.getTile(r, c);
        if (tile == Board.TileType.TABLE || tile == Board.TileType.SPIKE) {
            return false;
        }
        if ((r == playerRow && c == playerCol) || isHousemateAt(r, c)) {
            return false;
        }
        return Math.abs(playerRow - r) + Math.abs(playerCol - c) != 1;
    }

    /*
     * Executes one step of a repositionPlan: 1 AP, moves onto the planned
     * tile. Trusts the plan (planned steps avoid spikes, so no spike damage
     * path is needed here). Returns false without spending AP when out of AP.
     */
    boolean doRepositionStep(Board board, Player player, int[] step) {
        // Round-robin House actions can shove the player between planning and
        // execution, so revalidate against CURRENT geometry, not just bodies.
        if (actionPoints < 1 || !repositionStepLegal(
                board, step[0], step[1], player.getRow(), player.getCol())) {
            return false;
        }
        setFacingFromDelta(step[0] - this.row, step[1] - this.col);
        this.row = step[0];
        this.col = step[1];
        actionPoints -= 1;
        return true;
    }

    /*
     * Executes a single flee step: 1 AP, one tile maximizing the resulting
     * Manhattan distance from the player (in bounds, not a table, never the
     * player's tile; row direction wins ties). Spikes are skipped EXCEPT when
     * every non-spike increasing step ends orthogonally adjacent to the
     * player (then the best spike step is taken, dealing SPIKE_DAMAGE via the
     * same charge spike-damage path). Returns false (no AP spent) when out of
     * AP or when no step strictly increases the distance (cornered = hold).
     */
    boolean doFleeStep(Board board, Player player) {
        if (!isAlive() || actionPoints < 1) {
            return false;
        }
        int current = manhattan(player);

        int[] bestSafe = null;
        int bestSafeDist = current;
        int[] bestSpike = null;
        int bestSpikeDist = current;
        boolean hasSafeCandidate = false;
        boolean allSafeEndAdjacent = true;

        // Row directions first (up, down), then column (left, right), so that
        // "row wins ties" falls out of the strict-greater comparison.
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] d : dirs) {
            int nr = this.row + d[0];
            int nc = this.col + d[1];
            if (nr < 0 || nr >= Board.SIZE || nc < 0 || nc >= Board.SIZE) {
                continue;
            }
            if (board.getTile(nr, nc) == Board.TileType.TABLE || isHousemateAt(nr, nc)) {
                continue;
            }
            if (nr == player.getRow() && nc == player.getCol()) {
                continue; // never the player's tile
            }
            int newDist = Math.abs(player.getRow() - nr) + Math.abs(player.getCol() - nc);
            boolean isSpike = board.getTile(nr, nc) == Board.TileType.SPIKE;

            if (!isSpike) {
                hasSafeCandidate = true;
                if (newDist != 1) {
                    allSafeEndAdjacent = false;
                }
                if (newDist > bestSafeDist) {
                    bestSafeDist = newDist;
                    bestSafe = new int[] {nr, nc};
                }
            } else {
                if (newDist > bestSpikeDist) {
                    bestSpikeDist = newDist;
                    bestSpike = new int[] {nr, nc};
                }
            }
        }

        // No safe candidates at all: the condition "every non-spike step ends
        // orthogonally adjacent" is vacuously true.
        if (!hasSafeCandidate) {
            allSafeEndAdjacent = true;
        }

        int[] chosen;
        boolean onSpike;
        if (bestSafe != null) {
            // A safe step strictly increases distance: take it.
            chosen = bestSafe;
            onSpike = false;
        } else if (allSafeEndAdjacent && bestSpike != null) {
            // Every non-spike step ends orthogonally adjacent (or there are
            // none): take the best spike step that increases distance,
            // dealing SPIKE_DAMAGE via the same charge spike-damage path.
            chosen = bestSpike;
            onSpike = true;
        } else {
            // No step strictly increases distance (cornered = hold).
            return false;
        }

        setFacingFromDelta(chosen[0] - this.row, chosen[1] - this.col);
        this.row = chosen[0];
        this.col = chosen[1];
        actionPoints -= 1;
        if (onSpike) {
            takeDamage(SPIKE_DAMAGE);
        }
        return true;
    }

    /*
     * Resets the per-turn card-policy flags (melee once-per-turn, cycle
     * once-per-turn). Called at the start of every enemy turn before any card
     * beats run; takeTurn calls it for all types now that the Bouncer and
     * Slinger play cards too (Dec 13, signature primacy). Renamed from
     * beginDealerTurn when card play stopped being Dealer-only.
     */
    public void beginCardTurn() {
        meleeUsed = false;
        cycledThisTurn = false;
    }

    // The highest-rank card of the given suit in hand, or null when absent.
    // Ties keep the first occurrence in hand order.
    private Card highestInHand(Card.Suit suit) {
        Card best = null;
        for (Card c : hand) {
            if (c.getSuit() == suit && (best == null || c.getRank() > best.getRank())) {
                best = c;
            }
        }
        return best;
    }

    // The index of the lowest-rank card in hand (first occurrence on ties).
    private int indexOfLowestCard() {
        int idx = 0;
        for (int i = 1; i < hand.size(); i++) {
            if (hand.get(i).getRank() < hand.get(idx).getRank()) {
                idx = i;
            }
        }
        return idx;
    }

    /*
     * Plays one of the Dealer's hand cards against the player: removes the
     * card from the hand, spends one action point, applies the suit's effect
     * through CardEffects' enemy-to-player path, discards the card face-up to
     * the shared discard pile, and records it in lastPlayedCard so GamePanel
     * can flash it face-up in the enemy strip for that beat.
     */
    private void playCardAgainstPlayer(Card card, Player player, Board board) {
        hand.remove(card);
        actionPoints -= 1;
        CardEffects.playAgainstPlayer(card, this, player, board);
        deck.discard(card);
        lastPlayedCard = card;
    }

    /*
     * Executes one beat of the Dealer's turn: performs the FIRST applicable
     * step below, in priority order, and returns true; returns false when no
     * step applies, which ends takeTurn's loop. Every step that returns true
     * spends exactly 1 AP (the turn starts with MAX_ACTION_POINTS), so the
     * loop is guaranteed to terminate.
     *
     * Priority:
     * 1. If hurt and the hand holds a heart whose rank fits the missing
     *    health without overhealing, play the largest such heart.
     * 2. Else if adjacent, meleeUsed is false, and the hand holds a spade,
     *    play the highest spade and set meleeUsed.
     * 3. Else if there is a clear line (same row or column, no table
     *    between) and the hand holds a club, play the highest club.
     * 4. Else if adjacent and the hand holds a diamond, play the highest
     *    diamond whose landing tile (one tile directly away, after walls and
     *    tables clamp it) is a spike; if no diamond lands on a spike, play
     *    the highest diamond anyway.
     * 5. Else if adjacent and meleeUsed is false, punch for the Dealer's
     *    attack value of 4 (takeDamage on the player) and set meleeUsed.
     * 6. Else if cycledThisTurn is false and the hand is not empty, cycle
     *    the lowest card: discard it face-up to the deck, draw one
     *    replacement, spend 1 AP, set cycledThisTurn.
     * 7. Else take one step toward the player with the existing walk helper.
     * 8. Otherwise return false.
     *
     * The frozen AI suites never deal the Dealer a hand, so every step
     * degrades to a no-op (or falls through to steps 7/8) on an empty hand.
     *
     * Package-private (not public), like the other do-* beats: the hand
     * contents stay hidden and EnemyTest's "no public List-returning method"
     * pin is preserved.
     */
    /*
     * Pure decision half of the Dealer's card policy (split out Dec 13 for
     * the pre-play telegraph and the DealerTest pins): returns the card the
     * Dealer would play right now under policy branches 1-4, or null when no
     * card branch applies (punch, cycle, or walk territory). Mutates nothing.
     * doDealerAction plays exactly the card this returns, so the telegraph
     * can never drift from the play.
     *
     * Package-private: GamePanel (telegraph) and the tests are in the same
     * package; the hand contents stay hidden from public API.
     */
    Card chooseDealerCard(Board board, Player player) {
        if (actionPoints < 1) {
            return null;
        }

        // 1. Heal: the largest heart that fits the missing health exactly.
        Card bestHeart = bestFittingHeart();
        if (bestHeart != null) {
            return bestHeart;
        }

        boolean adjacent = manhattan(player) == 1;

        // 2. Melee spade, once per turn.
        if (adjacent && !meleeUsed) {
            Card spade = highestInHand(Card.Suit.SPADES);
            if (spade != null) {
                return spade;
            }
        }

        // 3. Ranged club on a clear line (adjacency counts as a clear line:
        //    same row/column with no tiles between at all).
        if (hasClearLine(board, player)) {
            Card club = highestInHand(Card.Suit.CLUBS);
            if (club != null) {
                return club;
            }
        }

        // 4. Diamond shove (adjacent): the highest diamond. (Dec 13 cleanup:
        //    the original "prefer a spike landing" selection was dead code -
        //    the shove axis is fixed by the relative positions, so every
        //    diamond in hand shares one landing tile and the pick was the
        //    highest diamond either way.)
        if (adjacent) {
            Card diamond = highestInHand(Card.Suit.DIAMONDS);
            if (diamond != null) {
                return diamond;
            }
        }

        return null;
    }

    boolean doDealerAction(Board board, Player player) {
        if (actionPoints < 1) {
            return false;
        }

        // Card branches 1-4, chosen by the pure decide half.
        Card pick = chooseDealerCard(board, player);
        if (pick != null) {
            playCardAgainstPlayer(pick, player, board);
            if (pick.getSuit() == Card.Suit.SPADES) {
                meleeUsed = true; // branch 2: melee spade, once per turn
            }
            return true;
        }

        boolean adjacent = manhattan(player) == 1;

        // 5. Fallback melee punch (no card) for the Dealer's attack value
        //    (4), once per turn.
        if (adjacent && !meleeUsed) {
            doAttackIfAdjacent(player);
            meleeUsed = true;
            return true;
        }

        // 6. Cycle: discard the lowest card face-up, draw one replacement
        //    into the same slot (mirrors Player.cycle's hand shape).
        if (!cycledThisTurn && !hand.isEmpty()) {
            cycleLowest();
            return true;
        }

        // 7. Walk one step toward the player (existing walk helper).
        if (doWalkStep(board, player)) {
            return true;
        }

        // 8. No step applies.
        return false;
    }

    /*
     * Pure: true when this enemy shares the player's row or column with no
     * table on any tile strictly between them. Adjacency counts (zero tiles
     * between). This is the Dealer's "clear line" test for the club beat.
     */
    private boolean hasClearLine(Board board, Player player) {
        boolean sameRow = this.row == player.getRow();
        boolean sameCol = this.col == player.getCol();
        if (!sameRow && !sameCol) {
            return false;
        }
        int stepR = sameRow ? 0 : ((player.getRow() > this.row) ? 1 : -1);
        int stepC = sameRow ? ((player.getCol() > this.col) ? 1 : -1) : 0;
        int r = this.row + stepR;
        int c = this.col + stepC;
        while (r != player.getRow() || c != player.getCol()) {
            if (board.getTile(r, c) == Board.TileType.TABLE) {
                return false;
            }
            r += stepR;
            c += stepC;
        }
        return true;
    }

   // Manhattan distance between this enemy and the player.
   private int manhattan(Player player) {
       return Math.abs(player.getRow() - this.row) + Math.abs(player.getCol() - this.col);
   }

    /*
     * Computes the single-tile walk step the Bouncer would take right now, or
     * null when nothing is walkable. Order (lateral fallback added Dec 13,
     * Bundle B - the "stands still when its charge is blocked" fix): reducing
     * step on the larger-gap axis (row wins ties); reducing step on the other
     * axis; a LATERAL step on the aligned axis (same column: left then right;
     * same row: up then down - opening the Manhattan gap by 1 is intended, it
     * slides around the blocker); any other walkable neighbor in
     * up/down/left/right order; only then stay (boxed in completely). Each
     * candidate tile must be inside the board, not a table, not a spike, and
     * not the player's own tile.
     */
    private int[] nextWalkStep(Board board, Player player) {
        int dRow = player.getRow() - this.row;
        int dCol = player.getCol() - this.col;
        int absDRow = Math.abs(dRow);
        int absDCol = Math.abs(dCol);
        boolean rowFirst = absDRow >= absDCol;

        int[] reducing;
        if (rowFirst) {
            reducing = reducingStep(board, dRow, dCol, true, player);
            if (reducing == null) {
                reducing = reducingStep(board, dRow, dCol, false, player);
            }
        } else {
            reducing = reducingStep(board, dRow, dCol, false, player);
            if (reducing == null) {
                reducing = reducingStep(board, dRow, dCol, true, player);
            }
        }
        if (reducing != null) {
            return reducing;
        }
        return lateralStep(board, player);
    }

    /*
     * Fallback step when no reducing step exists (Bundle B): first the two
     * directions of the ALIGNED axis, fixed order (aligned on the column:
     * left then right; aligned on the row: up then down) - sliding sideways
     * around the blocker even though it opens the gap by 1; then, when not
     * aligned at all, any walkable neighbor in up/down/left/right order so
     * the Bouncer keeps prowling instead of freezing. Returns null only when
     * no neighbor tile is walkable at all (boxed in = stay).
     */
    private int[] lateralStep(Board board, Player player) {
        int dRow = player.getRow() - this.row;
        int dCol = player.getCol() - this.col;

        int[][] lateralDirs;
        if (dCol == 0) {
            lateralDirs = new int[][] {{0, -1}, {0, 1}}; // left, then right
        } else if (dRow == 0) {
            lateralDirs = new int[][] {{-1, 0}, {1, 0}}; // up, then down
        } else {
            lateralDirs = new int[0][];
        }
        for (int[] d : lateralDirs) {
            int nr = this.row + d[0];
            int nc = this.col + d[1];
            if (isSafeForAI(board, nr, nc)
                    && !(nr == player.getRow() && nc == player.getCol())) {
                return new int[] {nr, nc};
            }
        }

        int[][] anyDir = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] d : anyDir) {
            int nr = this.row + d[0];
            int nc = this.col + d[1];
            if (isSafeForAI(board, nr, nc)
                    && !(nr == player.getRow() && nc == player.getCol())) {
                return new int[] {nr, nc};
            }
        }
        return null;
    }

   // The reducing step along the given axis, or null when it is not legal.
   private int[] reducingStep(Board board, int dRow, int dCol, boolean useRow, Player player) {
       if (useRow) {
           if (dRow == 0) {
               return null;
           }
           int nr = this.row + ((dRow > 0) ? 1 : -1);
           if (isSafeForAI(board, nr, this.col) && !(nr == player.getRow() && this.col == player.getCol())) {
               return new int[] {nr, this.col};
           }
           return null;
       } else {
           if (dCol == 0) {
               return null;
           }
           int nc = this.col + ((dCol > 0) ? 1 : -1);
           if (isSafeForAI(board, this.row, nc) && !(this.row == player.getRow() && nc == player.getCol())) {
               return new int[] {this.row, nc};
           }
           return null;
       }
   }

   /*
    * Pure: computes the tiles (always attempting 2) the Bouncer's charge would
    * enter, starting from its current position, toward the player at
    * (playerRow, playerCol). The charge is a straight line along the farthest
    * axis (larger gap; row wins ties). It halts before a table, the board
    * edge, or the player's tile (the player's tile is impassable, like a table,
    * and deals no impact damage). Spikes are NOT a stop: a spike tile is
    * entered and reported (execution then deals SPIKE_DAMAGE). There is no
    * adjacency stop and no special-case adjacency check — when already adjacent
    * the farthest axis points through the player's tile, so the first tile is
    * blocked and the path is naturally empty (the charge skips itself). Used
    * by takeTurn for execution and by GamePanel for the telegraph.
    */
   // Package-private (not public) so it does not trip EnemyTest's check that
   // Enemy exposes no public List-returning method (hand contents stay hidden).
   // GamePanel and the tests are in the same package and can still call it.
   List<int[]> chargePath(Board board, int playerRow, int playerCol) {
       List<int[]> path = new ArrayList<>();
       int dRow = playerRow - this.row;
       int dCol = playerCol - this.col;
       int absDRow = Math.abs(dRow);
       int absDCol = Math.abs(dCol);

       boolean useRow = absDRow >= absDCol; // larger gap; row wins ties
       int stepR = (dRow > 0) ? 1 : ((dRow < 0) ? -1 : 0);
       int stepC = (dCol > 0) ? 1 : ((dCol < 0) ? -1 : 0);
       int r = this.row;
       int c = this.col;

       for (int i = 0; i < 2; i++) {
           if (useRow) {
               r += stepR;
           } else {
               c += stepC;
           }
           // Halt before a table or the board edge (no table damage).
           if (r < 0 || r >= Board.SIZE || c < 0 || c >= Board.SIZE
                   || board.getTile(r, c) == Board.TileType.TABLE) {
               break;
           }
            // The player's tile and living housemates are impassable: never
            // entered, no impact damage. Solo enemies have no house context.
            if ((r == playerRow && c == playerCol) || isHousemateAt(r, c)) {
                break;
            }
           path.add(new int[] {r, c});
           // No adjacency stop: the charge always attempts both tiles unless
           // halted by a table, the board edge, or the player's tile.
       }
       return path;
   }

    /*
     * AI-movement safety check: returns true only when (r, c) is inside the board
     * bounds, is not a table, and is not a spike. This is separate from
     * Board.isWalkable (which considers spikes walkable); spike avoidance is an
     * AI policy decision, not a board property.
     */
    private boolean isSafeForAI(Board board, int r, int c) {
        if (r < 0 || r >= Board.SIZE || c < 0 || c >= Board.SIZE) {
            return false;
        }
        Board.TileType tile = board.getTile(r, c);
        return tile != Board.TileType.TABLE && tile != Board.TileType.SPIKE
                && !isHousemateAt(r, c);
    }

    /*
     * Draws the enemy at the given visual pixel position (the top-left corner
     * of the cell, in doubles so the eased slide position can be used) inside a
     * cell x cell square. The sheet is picked by facing, with the side sheet
     * mirrored horizontally when facing LEFT, drawn with a nearest-neighbor
     * hint. Frame selection depends on the enemy type:
     *
     *   - Bouncer (two-state 32x64 sheet): frame 1 (dash) while sliding,
     *     frame 0 (stand) at rest. No cycling — the frame is a pure function
     *     of the sliding flag.
     *   - Slinger (player's 4-frame 64x64 sheets): cycles the frames ONLY
     *     while sliding, holding frame 0 at rest.
     *
     * When the sheet for the current facing is null, the enemy keeps its old
     * red-circle vector token.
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

        int frame;
        if (type == EnemyType.BOUNCER) {
            // Two-state bouncer sprite: dash while sliding, stand at rest.
            frame = sliding ? 1 : 0;
        } else {
            // Slinger: 4-frame walk cycle, advancing only while sliding.
            walkFrame = sliding ? (walkFrame + 1) % sheet.frameCount() : 0;
            frame = walkFrame;
        }

        Object oldHint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        AffineTransform oldTransform = g.getTransform();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (mirror) {
            g.translate(cellX + cell, cellY);
            g.scale(-1, 1);
            g.drawImage(sheet.getFrame(frame), 0, 0, cell, cell, null);
        } else {
            g.drawImage(sheet.getFrame(frame), cellX, cellY, cell, cell, null);
        }
        g.setTransform(oldTransform);
        if (oldHint != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }

    /*
     * The old vector fallback: a red circle centered within the given cell
     * square, kept until the enemy's sheets exist.
     */
    private void drawToken(Graphics2D g, int cellX, int cellY, int cell) {
        // Inset the circle so it fits comfortably inside the square
        int inset = cell / 6;
        int size = cell - 2 * inset;
        int cx = cellX + (cell - size) / 2;
        int cy = cellY + (cell - size) / 2;

        g.setColor(Color.RED);
        g.fillOval(cx, cy, size, size);
        g.setColor(Color.BLACK);
        g.drawOval(cx, cy, size, size);
    }
}
