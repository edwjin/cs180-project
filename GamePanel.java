import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * GamePanel class
 * A class that extends JPanel
 * Constructor sets background color, creates the board and player, and starts an animation timer
 *
 * @author Purdue CS, Edward Jin
 * @version December 2026
 */

class GamePanel extends JPanel {
    // The board grid, the player, and the stage-one enemy; GamePanel only reads and draws them
    private Board board;
    private Player player;
    // The selected player target plus every body at the table. Singleton floors
    // (including every Dealer floor) keep the legacy turn path; a multi-body
    // non-Dealer floor gets one HouseAI with shared AP and cards.
    private Enemy enemy;
    private final List<Enemy> enemies = new ArrayList<>();
    private HouseAI houseAI;
    private Enemy hoverEnemy;

    // The shared card deck; the key handler needs access to it.
    private Deck deck;

    // Current game phase; the first terminal state (WON or LOST) sticks.
    private GamePhase.Phase phase = GamePhase.Phase.PLAYING;

    // The 1-based stage currently in play (1..StagePlan.STAGE_COUNT).
    private int currentStage = 1;

    // Set once when the floor's champion falls: coins swept, payout paid,
    // stairs spawned. Guarded so the clear handling runs exactly once.
    private boolean clearHandled = false;
    // Top-strip banner text shown after a clear ("take the stairs"); null in
    // normal play. Reset by startStage.
    private String stageMessage = null;

    // The run-scoped shop: it accumulates the perks the player has purchased
    // across the whole run, so owned perks keep applying on every new stage.
    // A fresh run (final-stage win or loss) resets it.
    private Shop shop = new Shop();

    // True while the between-stage shop screen is showing; in that state only
    // the 1-4 (buy) and ENTER (take the next table) keys are live.
    private boolean inShop = false;
    // The H-key rules overlay (Dec 14): drawn over the game, all other input
    // suspended while it is up.
    private boolean inHelp = false;

    // True while the boot title screen is showing; in that state only ENTER is
    // live (it dismisses the title). The title appears once at boot; nothing
    // returns to it.
    private boolean inTitle = true;

    // Index of the currently selected hand card, or -1 when nothing is selected.
    private int selectedIndex = -1;

    // Enemy-turn animation: the turn runs one granular step per tick (charge,
    // then one walk step, then attack) so each mutation is visible on its own
    // repaint instead of all landing in a single frame.
    private static final int ENEMY_TURN_TICK_MS = 600;
    private static final int ENEMY_TURN_STAGE_CHARGE = 0;
    private static final int ENEMY_TURN_STAGE_WALK = 1;
    private static final int ENEMY_TURN_STAGE_ATTACK = 2;
    private static final int ENEMY_TURN_STAGE_SNIPE = 3;
    private static final int ENEMY_TURN_STAGE_FLEE = 4;
    private static final int ENEMY_TURN_STAGE_DEALER = 5;
    private static final int ENEMY_TURN_STAGE_REPOSITION = 6;
    // Bouncer card-seasoning beats (heart / spike-shove / cycle), one per tick.
    private static final int ENEMY_TURN_STAGE_CARDS = 7;
    // Slinger last-AP beat (escape shove / heal / cycle), then a final flee.
    private static final int ENEMY_TURN_STAGE_LAST = 8;
    private Timer enemyTurnTimer;
    private int enemyTurnStage = ENEMY_TURN_STAGE_CHARGE;
    // The dealer's most recently played card, latched so it stays face-up in
    // the enemy strip until the next card play (the one-beat flash was too
    // brief to read). Cleared when the next enemy turn starts; null when no
    // card has been played yet this fight.
    private Card enemyPlayedCard = null;
    // The card the Dealer is ABOUT to play (peeked via chooseDealerCard):
    // rendered raised with the selection border for one tick before the play
    // resolves, so the telegraph reads exactly like the player's own
    // selection. Null except during that telegraph tick.
    private Card dealerTelegraphCard = null;
    // Slinger v2 tick state: the reposition plan computed when the first
    // snipe attempt fails (null = not computed yet this turn), the index of
    // the next step to execute, and whether the pending SNIPE stage is the
    // post-reposition shot (which never re-plans, so it cannot loop).
    private java.util.List<int[]> slingerRepositionPlan = null;
    private int slingerRepositionIndex = 0;
    private boolean slingerSecondSnipe = false;
    // True while the enemy-turn timer is running; all player key input is
    // ignored (including Enter) for the duration.
    private boolean enemyTurnActive = false;

    // The player's and Bouncer's walk sheets (three each), loaded once in the
    // constructor. Any may be null (missing PNG); the unit then falls back to
    // its vector token.
    private SpriteSheet playerSheetDown;
    private SpriteSheet playerSheetUp;
    private SpriteSheet playerSheetSide;
    private SpriteSheet bouncerSheetDown;
    private SpriteSheet bouncerSheetUp;
    private SpriteSheet bouncerSheetSide;

    // The Slinger's three walk sheets (own 4-frame walk cycle, side faces
    // RIGHT like the player's) and the Dealer's single 2x2 sheet (one static
    // image per facing: cell 0 down, cell 1 up, cell 2 side, cell 3 empty and
    // never used). Any may be null (missing PNG); the unit then falls back to
    // its vector token.
    private SpriteSheet slingerSheetDown;
    private SpriteSheet slingerSheetUp;
    private SpriteSheet slingerSheetSide;
    private SpriteSheet dealerSheet;

    // The board pieces sheet (table / spikes / coin tile art), loaded once.
    // May be null (missing PNG); tile art then falls back to the placeholder
    // fills and marks.
    private SpriteSheet boardPieces;
    private SpriteSheet stairsSprite;
    private SpriteSheet coinSpin;
    private SpriteSheet coinStack;

    // Per-unit visual pixel positions (doubles) that ease toward each unit's
    // logical tile pixel, so movement slides instead of teleporting.
    private double playerVisualX, playerVisualY;
    private final Map<Enemy, double[]> enemyVisuals = new IdentityHashMap<>();
    // True right after a reset() until the next paint snaps the visuals to spawn.
    private boolean visualsNeedSnap = true;
    // Last computed board layout, cached so the 64ms tick can ease the visual
    // positions toward logical tile pixels between paints.
    private int lastGx, lastGy, lastCell;
    // Last painted window size, cached for the hover hit-test.
    private int lastW, lastH;
    // Hand index under the mouse, -1 when none. The hover acts like the
    // selection for the zone highlight and shows the preview numbers.
    private int hoverCardIndex = -1;
    // Board tile under the mouse (-1 when off-board), and the BFS preview
    // path to it (null when none). Click-to-move turns the preview into
    // walkQueue, executed one step per two ticks.
    private int hoverTileR = -1;
    private int hoverTileC = -1;
    private java.util.List<int[]> previewPath = null;
    private java.util.List<int[]> walkQueue = null;
    private int walkTick = 0;
    // Ease-out: the fraction of the remaining gap closed per 64ms tick. 0.6
    // settles a one-tile move in ~7 ticks (~450ms) so the walk cycle reads.
    private static final double VISUAL_EASE = 0.6;
    private static final double VISUAL_SNAP_EPS = 0.5;

    // --- Floating combat numbers (rendering only) ---
    // Each number lives ~1 second, drifts upward, and fades out. Aged on the
    // existing 64ms repaint timer; no damage logic is touched.
    private static final int FLOAT_LIFE_MS = 1000;  // on-screen lifetime
    private static final int FLOAT_TICK_MS = 64;    // matches the repaint timer
    private static final double FLOAT_RISE = 2.5;   // px upward per tick at scale 1
    private static final double FLOAT_OFFSET = 8;   // px above the tile top at spawn
    private static final Color FLOAT_DAMAGE = Color.decode("#ff4d4d");
    private static final Color FLOAT_HEAL = Color.decode("#4dff88");
    // The HP of each fighter at the last repaint tick; a change since then
    // spawns a floating number above that fighter's tile. Armed in startStage.
    private int lastPlayerHp;
    private final Map<Enemy, Integer> lastEnemyHps = new IdentityHashMap<>();
    // The active floating numbers, aged and pruned on the 64ms tick.
    private final ArrayList<FloatingNumber> floatingNumbers = new ArrayList<>();

    // One floating combat number: its text and base color, a pixel position,
    // and its remaining lifetime in ms (alpha fades with it).
    private static final class FloatingNumber {
        double x;      // center x in pixels
        double y;      // text baseline in pixels
        final String text;
        final Color color;
        int lifeMs;
        FloatingNumber(double x, double y, String text, Color color) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.color = color;
            this.lifeMs = FLOAT_LIFE_MS;
        }
    }

    // --- Attack effects (rendering only; Dec 13) ---
    // Suit-shaped combat FX. The suit glyph itself is the actor (Edward's
    // design): a club flies to the target for ranged, a diamond travels onto
    // and through the target along the push for shove, a spade slash sweeps
    // the target tile for melee, and a heart rises off the healed unit.
    // Signature abilities keep their own visuals: the Slinger's Snipe throws
    // a spinning poker chip (it is the Chip Slinger), and enemy punches are a
    // red slash. Endpoints are LOGICAL TILE positions captured BEFORE the
    // effect runs (a shove moves the target); positions convert to pixels at
    // draw time from the current grid geometry, so nothing couples to the
    // eased visual positions. Aged on the 64ms repaint tick, alpha = the
    // remaining-life fraction, all drawing clipped to the board rectangle.
    private static final int FX_TICK_MS = 64;      // matches the repaint timer
    // Edward playtest note (Dec 14): attack FX were too fast to read. These
    // ran 260-350ms; now roughly double, so the suit glyph actually travels.
    private static final int FX_SLASH_MS = 520;
    private static final int FX_CLUB_MS = 620;
    private static final int FX_SHOVE_MS = 560;
    private static final int FX_HEAL_MS = 700;
    private static final int FX_CHIP_MS = 620;
    private static final int FX_DASH_MS = 450;
    // Coin-spin animation cadence: ~1.3s per full six-frame loop (halved
    // from 110ms/frame on Dec 14 playtest - the fast spin read as flicker).
    private static final int COIN_FRAME_MS = 220;
    private static final Color FX_CREAM = Color.decode("#ffe9b3");
    private static final Color FX_RED = Color.decode("#ff4d4d");
    private static final Color FX_HEAL_GREEN = Color.decode("#4dff88");
    private static final Color FX_DIAMOND = Color.decode("#d32f2f");
    private static final Color FX_CHIP_RED = Color.decode("#c62828");
    // The active effects, aged and pruned on the 64ms tick.
    private final ArrayList<AttackFx> attackFx = new ArrayList<>();
    // Dealer telegraph-tick capture: both units' logical tiles at the moment
    // the about-to-be-played card is raised, so the FX after the play (which
    // may shove the player) still starts from the pre-play geometry.
    private int fxCapFromR;
    private int fxCapFromC;
    private int fxCapToR;
    private int fxCapToC;

    // One attack effect: a kind, the logical tile endpoints, the shove
    // direction (SHOVE only), and its age in ms.
    private static final class AttackFx {
        enum Kind { SLASH, PUNCH, CLUB_SHOT, SNIPE_CHIP, SHOVE, HEAL, DASH }
        final Kind kind;
        final int fromR, fromC, toR, toC;
        final int pushDr, pushDc;
        final int lifeMs;
        int ageMs;
        AttackFx(Kind kind, int fromR, int fromC, int toR, int toC,
                 int pushDr, int pushDc, int lifeMs) {
            this.kind = kind;
            this.fromR = fromR;
            this.fromC = fromC;
            this.toR = toR;
            this.toC = toC;
            this.pushDr = pushDr;
            this.pushDc = pushDc;
            this.lifeMs = lifeMs;
        }
    }

    // Layout constants for the surrounding table furniture. The strip height and
    // card dimensions are derived from the panel size in paintComponent (stored in
    // the instance fields below) so the layout scales linearly with the window.
    // Everything multiplies the ORIGINAL 1000px-tall design constants by
    // scale = height / 1000, so at height 1000 the layout reproduces the original
    // design exactly and at any other height it is a uniform multiple of it.
    private static final int SIDEBAR_W = 170;   // width of the discard sidebar

    // Original 1000px-tall design constants (multiplied by `scale` each paint).
    private static final int BASE_STRIP_H = 200;     // strip height at scale 1.0
    private static final int BASE_CARD_W = 108;      // card width at scale 1.0
    private static final int BASE_CARD_H = 156;      // card height at scale 1.0
    private static final int BASE_GAP = 16;          // card gap at scale 1.0

    // Derived layout dimensions, recomputed at the start of every paint.
    private double scale;      // uniform scaling factor = panel height / 1000
    private int stripH;        // scaled strip height
    private int cardW;         // scaled card width
    private int cardH;         // scaled card height
    private int cardGap;       // scaled gap between cards
    private static final float MIN_FONT = 9f; // floor so scaled text stays legible

    // Wood palette
    private static final Color WOOD_BASE = Color.decode("#8b5a2b");
    private static final Color WOOD_LIGHT = Color.decode("#a4713d");
    private static final Color WOOD_DARK = Color.decode("#6b3f1f");
    private static final Color WOOD_SEAM = Color.decode("#6f4a28");

    // Felt + border palette
    private static final Color FELT_BORDER = Color.decode("#1c4f1d"); // darker green than the felt

    // Card colors
    private static final Color CARD_WHITE = Color.WHITE;
    private static final Color CARD_RED = Color.decode("#c8102e");
    private static final Color CARD_BLACK = Color.BLACK;
    private static final Color CARD_BACK = Color.decode("#8b1a1a");
    private static final Color CARD_BACK_ACCENT = Color.decode("#d9b44a");

    // Selection + dimming palette for hand cards
    private static final Color CARD_SELECT_BORDER = Color.decode("#7ec8ff"); // light blue
    private static final int SELECT_RAISE = 12; // pixels a selected card is lifted by
    private static final Color CARD_DIM = Color.decode("#888888"); // gray for unplayable cards

    // Tile-highlight palette for the selected card's zone (translucent fills)
    private static final Color ZONE_PLAYABLE = new Color(60, 130, 246, 90); // blue
    private static final Color ZONE_UNPLAYABLE = new Color(220, 60, 60, 90); // red
    private static final Color CHARGE_TELEGRAPH = new Color(255, 170, 40, 95); // amber

    public GamePanel(Color color) {
        setFocusable(true);
        setBackground(color);

        // Hovering a hand card shows its zone and preview numbers (C1), and
        // hovering the board shows the walk path; clicking walks it.
        addMouseMotionListener(new MouseMotionAdapter() {
            public void mouseMoved(MouseEvent e) {
                updateHover(e.getX(), e.getY());
            }
        });
        addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent e) {
                handleMousePress(e.getX(), e.getY(), e.getButton());
            }
        });

        // Arrow keys move the player (only changes state; the timer repaint covers visuals)
        addKeyListener(new KeyAdapter() {
            public void keyPressed(KeyEvent e) {
                // Title screen: only ENTER is live, and it clears inTitle and
                // starts the run at stage 1. Everything else — including R
                // and the grader skip — is ignored while the title is showing.
                if (inTitle) {
                    if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                        inTitle = false;
                        // Nulling the player makes startStage(1) deal a fresh
                        // run (new player, deck, hand) no matter what the
                        // constructor pre-started behind the title.
                        player = null;
                        shop = new Shop();
                        startStage(1);
                    }
                    return;
                }
                // Rules overlay: H, Esc, or Enter closes it; everything else is
                // suspended while it is up.
                if (inHelp) {
                    int code = e.getKeyCode();
                    if (code == KeyEvent.VK_H || code == KeyEvent.VK_ESCAPE
                            || code == KeyEvent.VK_ENTER) {
                        inHelp = false;
                        repaint();
                    }
                    return;
                }
                // Shop screen: only 1-4 (buy the perk at that index) and ENTER
                // (take the next table) are live; everything else — including R
                // and the grader skip — is ignored while the shop is showing.
                if (inShop) {
                    int code = e.getKeyCode();
                    if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_9) {
                        handleShopBuy(code - KeyEvent.VK_1);
                    } else if (code == KeyEvent.VK_0) {
                        handleShopBuy(9); // the tenth perk sits on the 0 key
                    }
                    switch (e.getKeyCode()) {
                        case KeyEvent.VK_1:
                        case KeyEvent.VK_2:
                        case KeyEvent.VK_3:
                        case KeyEvent.VK_4:
                        case KeyEvent.VK_5:
                        case KeyEvent.VK_6:
                        case KeyEvent.VK_7:
                        case KeyEvent.VK_8:
                        case KeyEvent.VK_9:
                        case KeyEvent.VK_0:
                            break;
                        case KeyEvent.VK_ENTER:
                            inShop = false;
                            startStage(currentStage);
                            break;
                        default:
                            break;
                    }
                    return;
                }
                // R forfeits/continues/resets the run, regardless of phase or lockout.
                if (e.getKeyCode() == KeyEvent.VK_R) {
                    handleResetKey();
                    return;
                }
                // Terminal phase: all other keys ignored.
                if (phase != GamePhase.Phase.PLAYING) {
                    return;
                }
                // Grader skip: instantly defeat the current enemy. Handled
                // before the enemy-turn lockout so it works even while the
                // enemy's turn is animating.
                if (e.getKeyCode() == KeyEvent.VK_0) {
                    for (Enemy body : enemies) {
                        body.takeDamage(body.getHealth());
                    }
                    checkOutcome();
                    return;
                }
                // Player input (all keys, including Enter) is locked out while
                // the enemy's turn is animating.
                if (enemyTurnActive) {
                    return;
                }
                walkQueue = null; // any manual input cancels a queued walk
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_UP:
                    case KeyEvent.VK_W:
                        if (!tryDashTo(player.getRow() - 2, player.getCol())) {
                            stepPlayer(-1, 0);
                        }
                        checkOutcome();
                        checkStairs();
                        break;
                    case KeyEvent.VK_DOWN:
                    case KeyEvent.VK_S:
                        if (!tryDashTo(player.getRow() + 2, player.getCol())) {
                            stepPlayer(1, 0);
                        }
                        checkOutcome();
                        checkStairs();
                        break;
                    case KeyEvent.VK_LEFT:
                    case KeyEvent.VK_A:
                        if (!tryDashTo(player.getRow(), player.getCol() - 2)) {
                            stepPlayer(0, -1);
                        }
                        checkOutcome();
                        checkStairs();
                        break;
                    case KeyEvent.VK_RIGHT:
                    case KeyEvent.VK_D:
                        if (!tryDashTo(player.getRow(), player.getCol() + 2)) {
                            stepPlayer(0, 1);
                        }
                        checkOutcome();
                        checkStairs();
                        break;
                    case KeyEvent.VK_ENTER:
                        player.endTurn();
                        startEnemyTurn();
                        break;
                    case KeyEvent.VK_1:
                        handleSelect(0);
                        break;
                    case KeyEvent.VK_2:
                        handleSelect(1);
                        break;
                    case KeyEvent.VK_3:
                        handleSelect(2);
                        break;
                    case KeyEvent.VK_4:
                        handleSelect(3);
                        break;
                    case KeyEvent.VK_5:
                        handleSelect(4);
                        break;
                    case KeyEvent.VK_TAB:
                        cycleTarget();
                        break;
                    case KeyEvent.VK_SPACE:
                        handlePlay();
                        break;
                    case KeyEvent.VK_X:
                        handleCycle();
                        break;
                    case KeyEvent.VK_ESCAPE:
                        selectedIndex = -1;
                        break;
                    case KeyEvent.VK_H:
                        inHelp = true;
                        repaint();
                        break;
                    default:
                        break;
                }
            }
        });

        // Load the walk sheets once; a missing PNG yields null and the unit
        // falls back to its vector token.
        playerSheetDown = SpriteSheet.load("walk_forward.png");
        playerSheetUp = SpriteSheet.load("walk_backwards.png");
        playerSheetSide = SpriteSheet.load("walk_side.png");
        bouncerSheetDown = SpriteSheet.load("bouncer_walk_forward.png");
        bouncerSheetUp = SpriteSheet.load("bouncer_walk_back.png");
        bouncerSheetSide = SpriteSheet.load("bouncer_walk_side.png");
        slingerSheetDown = SpriteSheet.load("slinger_walk_forward.png");
        slingerSheetUp = SpriteSheet.load("slinger_walk_backwards.png");
        slingerSheetSide = SpriteSheet.load("slinger_walk_side.png");
        dealerSheet = SpriteSheet.load("dealer_sprites.png");
        boardPieces = SpriteSheet.load("board_pieces.png");
        stairsSprite = SpriteSheet.load("stairs.png");
        coinSpin = SpriteSheet.load("coin spin.png");
        coinStack = SpriteSheet.load("chip_stack.png");

        // 64ms tick: ease the per-unit visual positions toward their logical
        // tile pixels, then repaint so the slide is visible.
        new Timer(64, e -> {
            stepWalkQueue();
            autoEndTurnIfSpent();
            easeVisuals();
            updateFloatingNumbers();
            updateAttackFx();
            repaint();
        }).start();

        startStage(1);
    }

    /*
     * Starts the enemy's turn as a timed sequence of granular steps. For the
     * Bouncer: tick 1 is the whole charge (the 2-tile lunge reads as one dash),
     * then one tick per walk step, and the final tick is the attack — mirroring
     * takeTurn's composition of doCharge/doWalkStep/doAttackIfAdjacent. For the
     * Slinger (v2): tick 1 is the snipe evaluation; when it fails and a
     * reposition plan exists, one tick per reposition step, then a second
     * snipe tick that fires; then one tick per flee step — mirroring
     * takeTurn's composition of doSnipeIfAligned/repositionPlan+
     * doRepositionStep/doFleeStep (the charge stage is skipped). For the
     * Dealer: each tick runs exactly one beat
     * of its card policy (doDealerAction); when a beat returns false the turn
     * ends. beginCardTurn and drawUpTo are called once here, not again in the
     * tick path (takeTurn stays headless-only for the tests). Same tick delay,
     * same lockout, same finish path.
     * A dead enemy skips the timer entirely and hands the turn back at once.
     */
    private boolean anyLivingEnemies() {
        for (Enemy body : enemies) {
            if (body.isAlive()) {
                return true;
            }
        }
        return false;
    }

    // Explicit target for keyboard play and the HUD. A dead target falls back
    // to the first living body in spawn order; post-clear it may stay dead so
    // Hearts and targetless Diamond dashes retain their old behavior.
    private Enemy currentTarget() {
        if (enemy != null && enemy.isAlive()) {
            return enemy;
        }
        for (Enemy body : enemies) {
            if (body.isAlive()) {
                enemy = body;
                return enemy;
            }
        }
        return enemy;
    }

    private Enemy previewTarget() {
        // A committed selection and SPACE always use the same explicit target.
        // Hover inspection is only for an unselected card preview.
        if (selectedIndex >= 0) {
            return currentTarget();
        }
        return (hoverEnemy != null && hoverEnemy.isAlive()) ? hoverEnemy : currentTarget();
    }

    private Enemy enemyAt(int row, int col) {
        for (Enemy body : enemies) {
            if (body.isAlive() && body.getRow() == row && body.getCol() == col) {
                return body;
            }
        }
        return null;
    }

    private void cycleTarget() {
        if (enemies.isEmpty()) {
            return;
        }
        int start = enemies.indexOf(enemy);
        for (int i = 1; i <= enemies.size(); i++) {
            Enemy candidate = enemies.get((start + i + enemies.size()) % enemies.size());
            if (candidate.isAlive()) {
                enemy = candidate;
                return;
            }
        }
    }

    private boolean playableOnAny(Card card) {
        if (selectedIndex >= 0) {
            return CardEffects.isPlayable(card, player, currentTarget(), board, enemies);
        }
        for (Enemy body : enemies) {
            if (body.isAlive() && CardEffects.isPlayable(card, player, body, board, enemies)) {
                return true;
            }
        }
        return !anyLivingEnemies()
                && CardEffects.isPlayable(card, player, currentTarget(), board, enemies);
    }

    private double[] visualFor(Enemy body) {
        return enemyVisuals.computeIfAbsent(body,
                b -> new double[] {lastGx + b.getCol() * lastCell,
                        lastGy + b.getRow() * lastCell});
    }

    private void startEnemyTurn() {
        if (!anyLivingEnemies()) {
            player.startTurn(deck);
            return;
        }
        enemyPlayedCard = null;
        slingerRepositionPlan = null;
        slingerRepositionIndex = 0;
        slingerSecondSnipe = false;
        hoverCardIndex = -1; // input locks during the enemy turn
        hoverTileR = -1;
        hoverTileC = -1;
        hoverEnemy = null;
        previewPath = null;
        if (houseAI != null) {
            // One refresh and one draw for the whole House, never per body.
            houseAI.beginTurn();
            houseAI.drawUpTo();
        } else {
            // Singleton legacy path, including the unchanged Dealer.
            enemy.refreshActionPoints();
            enemy.beginCardTurn();
            enemy.drawUpTo(deck);
            if (enemy.getType() == Enemy.EnemyType.SLINGER) {
                enemyTurnStage = ENEMY_TURN_STAGE_SNIPE;
            } else if (enemy.getType() == Enemy.EnemyType.DEALER) {
                enemyTurnStage = ENEMY_TURN_STAGE_DEALER;
            } else {
                enemyTurnStage = ENEMY_TURN_STAGE_CHARGE;
            }
        }
        enemyTurnActive = true;
        enemyTurnTimer = new Timer(ENEMY_TURN_TICK_MS, e -> enemyTurnTick());
        enemyTurnTimer.start();
    }

    // Runs the next granular step of the enemy's turn, then advances the stage.
    private void enemyTurnTick() {
        if (houseAI != null) {
            houseTurnTick();
            return;
        }
        // The enemy can die mid-animation (e.g. the grader skip key fires while
        // its turn is playing out). Stop the turn cleanly in that case so the
        // dead enemy takes no further steps.
        if (!enemy.isAlive()) {
            checkOutcome();
            finishEnemyTurn();
            return;
        }
        switch (enemyTurnStage) {
            case ENEMY_TURN_STAGE_CHARGE:
                enemy.doCharge(board, player);
                checkOutcome();
                if (phase != GamePhase.Phase.PLAYING) {
                    finishEnemyTurn();
                    return;
                }
                enemyTurnStage = ENEMY_TURN_STAGE_WALK;
                break;
            case ENEMY_TURN_STAGE_WALK:
                if (!enemy.doWalkStep(board, player)) {
                    enemyTurnStage = ENEMY_TURN_STAGE_ATTACK;
                }
                break;
            case ENEMY_TURN_STAGE_ATTACK:
                // Melee once per turn: the highest spade when held (latched
                // for the strip, slash FX), else the fixed punch (red slash).
                if (enemy.doMeleeOnce(board, player)) {
                    Card meleeCard = enemy.getLastPlayedCard();
                    if (meleeCard != null) {
                        enemyPlayedCard = meleeCard;
                        enemy.clearLastPlayedCard();
                        spawnAttackFx(AttackFx.Kind.SLASH, enemy.getRow(), enemy.getCol(),
                                player.getRow(), player.getCol(), 0, 0);
                    } else {
                        spawnAttackFx(AttackFx.Kind.PUNCH, enemy.getRow(), enemy.getCol(),
                                player.getRow(), player.getCol(), 0, 0);
                    }
                }
                checkOutcome();
                if (phase != GamePhase.Phase.PLAYING) {
                    finishEnemyTurn();
                    return;
                }
                enemyTurnStage = ENEMY_TURN_STAGE_CARDS;
                break;
            case ENEMY_TURN_STAGE_CARDS:
                // Capture positions before the beat: the spike shove moves
                // the player, and the FX must start from pre-shove geometry.
                int cardsFromR = enemy.getRow();
                int cardsFromC = enemy.getCol();
                int cardsToR = player.getRow();
                int cardsToC = player.getCol();
                if (!enemy.doBouncerCardBeat(board, player)) {
                    finishEnemyTurn();
                    return;
                }
                Card cardsPlayed = enemy.getLastPlayedCard();
                if (cardsPlayed != null) {
                    enemyPlayedCard = cardsPlayed;
                    enemy.clearLastPlayedCard();
                    spawnEnemyCardFx(cardsPlayed, cardsFromR, cardsFromC, cardsToR, cardsToC);
                }
                checkOutcome();
                if (phase != GamePhase.Phase.PLAYING) {
                    finishEnemyTurn();
                }
                break;
            case ENEMY_TURN_STAGE_SNIPE:
                // Attack beat: a strong club flies (latched for the strip,
                // club FX); the fixed Snipe keeps its spinning chip.
                boolean sniped = enemy.doSlingerAttack(board, player);
                Card snipeCard = enemy.getLastPlayedCard();
                if (snipeCard != null) {
                    enemyPlayedCard = snipeCard;
                    enemy.clearLastPlayedCard();
                    spawnEnemyCardFx(snipeCard, enemy.getRow(), enemy.getCol(),
                            player.getRow(), player.getCol());
                } else if (sniped) {
                    spawnAttackFx(AttackFx.Kind.SNIPE_CHIP, enemy.getRow(), enemy.getCol(),
                            player.getRow(), player.getCol(), 0, 0);
                }
                if (!sniped && !slingerSecondSnipe) {
                    // v2: not aligned - plan a reposition-to-fire walk once;
                    // the steps tick out, then this stage runs again to fire.
                    if (slingerRepositionPlan == null) {
                        slingerRepositionPlan = enemy.repositionPlan(
                                board, player.getRow(), player.getCol());
                        slingerRepositionIndex = 0;
                    }
                    if (slingerRepositionIndex < slingerRepositionPlan.size()) {
                        enemyTurnStage = ENEMY_TURN_STAGE_REPOSITION;
                        break;
                    }
                }
                checkOutcome();
                if (phase != GamePhase.Phase.PLAYING) {
                    finishEnemyTurn();
                    return;
                }
                enemyTurnStage = ENEMY_TURN_STAGE_FLEE;
                break;
            case ENEMY_TURN_STAGE_REPOSITION:
                // One planned step per tick. Movement only (no damage), so no
                // outcome check is needed; the dead-enemy guard above still
                // covers the skip key. When the plan is exhausted, the next
                // SNIPE beat fires the shot (it never re-plans).
                enemy.doRepositionStep(board, player,
                        slingerRepositionPlan.get(slingerRepositionIndex));
                slingerRepositionIndex++;
                if (slingerRepositionIndex >= slingerRepositionPlan.size()) {
                    slingerSecondSnipe = true;
                    enemyTurnStage = ENEMY_TURN_STAGE_SNIPE;
                }
                break;
            case ENEMY_TURN_STAGE_FLEE:
                // Flee while more than 1 AP remains; the last point is
                // reserved for the LAST beat (exit cards / cycle), then any
                // leftover still flees there.
                if (enemy.getActionPoints() <= 1) {
                    enemyTurnStage = ENEMY_TURN_STAGE_LAST;
                    break;
                }
                boolean moreFleeing = enemy.doFleeStep(board, player);
                checkOutcome();
                if (phase != GamePhase.Phase.PLAYING) {
                    finishEnemyTurn();
                    return;
                }
                if (!moreFleeing) {
                    enemyTurnStage = ENEMY_TURN_STAGE_LAST;
                }
                break;
            case ENEMY_TURN_STAGE_LAST:
                // Capture positions before the beat: the escape shove moves
                // the player, and the FX must start from pre-shove geometry.
                int lastFromR = enemy.getRow();
                int lastFromC = enemy.getCol();
                int lastToR = player.getRow();
                int lastToC = player.getCol();
                if (enemy.doSlingerLastBeat(board, player)) {
                    Card lastCard = enemy.getLastPlayedCard();
                    if (lastCard != null) {
                        enemyPlayedCard = lastCard;
                        enemy.clearLastPlayedCard();
                        spawnEnemyCardFx(lastCard, lastFromR, lastFromC, lastToR, lastToC);
                    }
                    checkOutcome();
                    if (phase != GamePhase.Phase.PLAYING) {
                        finishEnemyTurn();
                    }
                    break;
                }
                // Nothing applied: the reserved point flees if it can.
                if (enemy.doFleeStep(board, player)) {
                    checkOutcome();
                    if (phase != GamePhase.Phase.PLAYING) {
                        finishEnemyTurn();
                        return;
                    }
                }
                finishEnemyTurn();
                break;
            case ENEMY_TURN_STAGE_DEALER:
                // Telegraph tick: when the next beat would play a card, raise
                // it in the strip for one tick first (no mutation). The play
                // itself lands on the following tick. chooseDealerCard is
                // pure and doDealerAction plays exactly what it returns, and
                // nothing mutates between ticks (the skip key kills the
                // Dealer, which the dead-enemy guard catches), so the raised
                // card is always the card that gets played.
                if (dealerTelegraphCard == null) {
                    Card peek = enemy.chooseDealerCard(board, player);
                    if (peek != null && enemy.getActionPoints() > 0) {
                        dealerTelegraphCard = peek;
                        // Capture both units' tiles now: a diamond play next
                        // tick shoves the player, and the FX must start from
                        // the pre-play geometry.
                        fxCapFromR = enemy.getRow();
                        fxCapFromC = enemy.getCol();
                        fxCapToR = player.getRow();
                        fxCapToC = player.getCol();
                        break;
                    }
                }
                dealerTelegraphCard = null;
                int hpBeforePunch = player.getHealth();
                if (!enemy.doDealerAction(board, player)) {
                    finishEnemyTurn();
                    return;
                }
                // Latch the played card so it stays visible in the strip
                // until the next play replaces it (linger); non-card beats
                // (walk, punch, cycle) leave the previous card showing.
                Card justPlayed = enemy.getLastPlayedCard();
                if (justPlayed != null) {
                    enemyPlayedCard = justPlayed;
                    enemy.clearLastPlayedCard();
                    spawnEnemyCardFx(justPlayed, fxCapFromR, fxCapFromC, fxCapToR, fxCapToC);
                } else if (player.getHealth() < hpBeforePunch) {
                    // Cardless punch beat: red slash, enemy tile to player.
                    spawnAttackFx(AttackFx.Kind.PUNCH, enemy.getRow(), enemy.getCol(),
                            player.getRow(), player.getCol(), 0, 0);
                }
                checkOutcome();
                if (phase != GamePhase.Phase.PLAYING) {
                    finishEnemyTurn();
                }
                break;
            default:
                break;
        }
    }

    // One shared-House action per timer tick. HouseAction carries the acting
    // body and pre-effect geometry, so multi-enemy FX need no singleton guess.
    private void houseTurnTick() {
        if (player.getHealth() <= 0 || houseAI.isCleared()) {
            checkOutcome();
            finishEnemyTurn();
            return;
        }
        HouseAI.HouseAction action = houseAI.doNextBeat(board, player);
        if (action == null) {
            checkOutcome();
            finishEnemyTurn();
            return;
        }
        if (action.kind == HouseAI.HouseAction.Kind.CARD) {
            enemyPlayedCard = action.card;
            spawnEnemyCardFx(action.card, action.fromRow, action.fromCol,
                    action.toRow, action.toCol);
        } else if (action.kind == HouseAI.HouseAction.Kind.PUNCH) {
            spawnAttackFx(AttackFx.Kind.PUNCH, action.fromRow, action.fromCol,
                    action.toRow, action.toCol, 0, 0);
        } else if (action.kind == HouseAI.HouseAction.Kind.SNIPE) {
            spawnAttackFx(AttackFx.Kind.SNIPE_CHIP, action.fromRow, action.fromCol,
                    action.toRow, action.toCol, 0, 0);
        }
        checkOutcome();
        currentTarget();
        if (phase != GamePhase.Phase.PLAYING || clearHandled || houseAI.isCleared()) {
            finishEnemyTurn();
        }
    }

    // Stops the enemy-turn timer, unlocks player input, and runs the existing
    // startTurn path only when the phase is still PLAYING (a terminal phase
    // means the game is over and no new turn begins).
    private void finishEnemyTurn() {
        enemyTurnTimer.stop();
        enemyTurnActive = false;
        if (phase == GamePhase.Phase.PLAYING) {
            player.startTurn(deck);
        }
    }

    /*
     * Selects the hand card at the given index. Pressing the number of the
     * already-selected card deselects it; pressing a different (in-range) number
     * switches the selection. Numbers beyond the current hand size do nothing.
     */
    private void handleSelect(int index) {
        if (index < 0 || index >= player.getHand().size()) {
            return;
        }
        selectedIndex = (selectedIndex == index) ? -1 : index;
    }

    /*
     * Plays the currently selected card from the hand. This is a no-op when
     * nothing is selected, when the selection is out of range, when the player
     * has zero action points, or when the card is not currently playable. On a
     * successful play the selection clears; no exception can reach the player
     * because every failure case is screened before the call.
     */
    private void handlePlay() {
        List<Card> hand = player.getHand();
        if (selectedIndex < 0 || selectedIndex >= hand.size()) {
            return;
        }
        if (player.getActionPoints() <= 0) {
            return;
        }
        Card selected = hand.get(selectedIndex);
        Enemy target = currentTarget();
        if (!CardEffects.isPlayable(selected, player, target, board, enemies)) {
            return;
        }
        // Capture both units' tiles BEFORE the effect runs: a diamond shove
        // moves the enemy, and the FX must still fly to the pre-shove tile.
        int pr = player.getRow();
        int pc = player.getCol();
        int er = target.getRow();
        int ec = target.getCol();
        // A distant diamond is a DASH: its effect is the player's own move,
        // so the FX runs from the old player tile to the landing - never
        // anything at the enemy's tile (that read as a push on the enemy).
        boolean dashed = selected.getSuit() == Card.Suit.DIAMONDS
                && Math.abs(er - pr) + Math.abs(ec - pc) > 1;
        CardEffects.playFromHand(player, target, board, deck, selectedIndex, enemies);
        if (dashed) {
            spawnAttackFx(AttackFx.Kind.DASH, pr, pc, player.getRow(), player.getCol(), 0, 0);
        } else {
            spawnPlayerCardFx(selected, pr, pc, er, ec);
        }
        selectedIndex = -1;
        walkQueue = null; // a diamond dash can move the player mid-queue
        checkOutcome();
        currentTarget();
        checkStairs(); // a diamond dash can end on the descent tile
    }

    /*
     * Attempts to buy the shop perk at the given 0-3 index with the current
     * (between-floors) player. shop.buy throws IllegalStateException when the
     * perk is already owned or unaffordable; that case is simply ignored. The
     * player persists across floors, so the remaining balance simply stays on
     * the player.
     */
    private void handleShopBuy(int index) {
        List<Perk> perks = shop.getPerks();
        if (index < 0 || index >= perks.size()) {
            return;
        }
        try {
            shop.buy(player, perks.get(index));
        } catch (IllegalStateException ignored) {
            // Cannot buy (already owned or unaffordable): do nothing.
        }
        repaint();
    }

    /*
     * Cycles the currently selected hand card for one action point. This is a
     * no-op when nothing is selected or when the selection is out of range. At
     * zero action points Player.cycle does nothing, so the selected slot stays
     * highlighted with the same card. On a successful cycle the replacement
     * arrives in the same index, so the selection is left untouched.
     */
    private void handleCycle() {
        List<Card> hand = player.getHand();
        if (selectedIndex < 0 || selectedIndex >= hand.size()) {
            return;
        }
        player.cycle(deck, selectedIndex);
    }

    /*
     * Re-evaluates the game state after a damage-dealing mutation. Player
     * death stays terminal (LOST). A champion kill on the run-complete floor
     * (6) shows the banner (WON); on any other floor it runs the clear
     * handling instead - sweep leftover coins, pay the payout, spawn the
     * stairs - and play continues so the player can walk down. The first
     * terminal state still sticks.
     */
    private void checkOutcome() {
        if (phase != GamePhase.Phase.PLAYING) {
            return;
        }
        // Player death always trumps: GamePhase.evaluate gives the enemy's
        // death priority, but post-clear (stairs open, champion already dead)
        // a spike on the walk out must still bust the run.
        if (player.getHealth() <= 0) {
            phase = GamePhase.Phase.LOST;
            return;
        }
        GamePhase.Phase next = GamePhase.evaluate(player, enemies);
        if (next == GamePhase.Phase.WON && !StagePlan.isFinalStage(currentStage)) {
            if (!clearHandled) {
                clearHandled = true;
                player.addCoins(StagePlan.PAYOUT);
                board.sweepCoins();
                int[] stairs = StagePlan.stairsFor(currentStage);
                board.setTile(stairs[0], stairs[1], Board.TileType.STAIRS);
                stageMessage = "TABLE CLEARED  +" + StagePlan.PAYOUT + " COINS - TAKE THE STAIRS";
            }
            return;
        }
        if (next == GamePhase.Phase.PLAYING) {
            currentTarget();
        }
        phase = next;
    }

    // One voluntary step: free once the floor is cleared (Edward, Dec 14 -
    // no Enter-press bookkeeping just to reach the stairs), AP-costing while
    // the champion still stands.
    private void stepPlayer(int dRow, int dCol) {
        if (clearHandled) {
            player.moveFreeGroup(board, dRow, dCol, enemies);
        } else {
            player.moveGroup(board, dRow, dCol, enemies);
        }
    }

    /*
     * Auto end-of-turn (Dec 14, Edward): when the last AP is spent the turn
     * rolls straight into the enemy's - no Enter press for a hand that can do
     * nothing. Two guards: a queued walk finishes its (already spent) steps
     * first, and an unused CHEAP_CYCLE free cycle is a real 0-AP action, so
     * the turn waits for it. Post-clear (enemy dead) never auto-rolls: the
     * free walk to the stairs is turnless.
     */
    private void autoEndTurnIfSpent() {
        if (phase != GamePhase.Phase.PLAYING || enemyTurnActive || inShop || inTitle || inHelp) {
            return;
        }
        if (player.getHealth() <= 0 || !anyLivingEnemies() || walkQueue != null) {
            return;
        }
        if (player.getActionPoints() > 0) {
            return;
        }
        if (player.hasFreeCycleLeft() && !player.getHand().isEmpty()) {
            return;
        }
        player.endTurn();
        startEnemyTurn();
    }

    /*
     * Executes the click-to-move queue one step per two ticks (~128ms per
     * tile). Each step re-runs the normal move (AP cost, coins, spikes,
     * enemy blocking all apply); the queue stops early when a step no longer
     * moves the player (AP spent mid-walk, the enemy shifted into the path)
     * or the phase left PLAYING (a spike bust mid-walk).
     */
    private void stepWalkQueue() {
        if (walkQueue == null || walkQueue.isEmpty()) {
            walkQueue = null;
            return;
        }
        if (phase != GamePhase.Phase.PLAYING || enemyTurnActive || inShop || inTitle) {
            walkQueue = null;
            return;
        }
        walkTick++;
        if (walkTick % 2 != 0) {
            return;
        }
        int[] step = walkQueue.remove(0);
        int br = player.getRow();
        int bc = player.getCol();
        stepPlayer(step[0] - br, step[1] - bc);
        checkOutcome();
        checkStairs();
        if (player.getRow() == br && player.getCol() == bc) {
            walkQueue = null; // the step was blocked; stop the walk
        } else if (walkQueue.isEmpty()) {
            walkQueue = null;
        }
    }

    /*
     * After a voluntary step: when the floor is cleared, stepping onto the
     * stairs descends - the run advances through the shop to the next floor.
     */
    private void checkStairs() {
        if (clearHandled && phase == GamePhase.Phase.PLAYING
                && board.getTile(player.getRow(), player.getCol()) == Board.TileType.STAIRS) {
            currentStage++;
            inShop = true;
            repaint();
        }
    }

    /*
     * Rebuilds the table for the given 1-based floor: a Board built from the
     * floor layout and a fresh champion Enemy (with the floor's stat bonuses)
     * at the enemy spawn. The player persists across floors (Dec 13 endless
     * run): HP, hand, draw pile, discard, coins, and owned perks all carry;
     * only the position resets to the spawn cell with refreshed AP. A null
     * player means a fresh run: new Player, new Deck, opening hand. Also
     * resets the clear handling, banner, selection, phase, visual snap,
     * floating numbers, and the enemy-turn timer.
     */
    private void startStage(int stage) {
        currentStage = stage;
        board = new Board(StagePlan.layoutFor(stage));
        if (player == null) {
            player = new Player(StagePlan.PLAYER_SPAWN_ROW, StagePlan.PLAYER_SPAWN_COL);
            deck = new Deck(new Random());
            player.dealInitialHand(deck);
        } else {
            // A floor change is a fresh player turn: full AP, the start-of-turn
            // draw, and the free-cycle reset (the same cadence as Enter).
            player.setPosition(StagePlan.PLAYER_SPAWN_ROW, StagePlan.PLAYER_SPAWN_COL);
            player.endTurn();
            player.startTurn(deck);
            player.drawFloorBonus(deck); // SPADE UP SLEEVE: floor starts loaded
        }
        enemies.clear();
        enemyVisuals.clear();
        lastEnemyHps.clear();
        houseAI = null;
        hoverEnemy = null;
        player.setSpriteSheets(playerSheetDown, playerSheetUp, playerSheetSide);
        for (StagePlan.EnemySpec spec : StagePlan.enemiesFor(stage)) {
            Enemy body = new Enemy(spec.type, spec.row, spec.col, spec.hpBonus, spec.attackBonus);
            configureEnemy(body);
            enemies.add(body);
        }
        enemy = enemies.get(0);
        if (enemies.size() > 1) {
            houseAI = new HouseAI(enemies, deck);
            houseAI.dealInitialHand();
        } else {
            if (enemy.getType() == Enemy.EnemyType.DEALER) {
                // The Dealer holds 6 cards and stays on its untouched solo path.
                enemy.setHandLimit(6);
            }
            enemy.dealInitialHand(deck);
        }
        for (Enemy body : enemies) {
            lastEnemyHps.put(body, body.getHealth());
        }
        clearHandled = false;
        stageMessage = null;
        inHelp = false;
        selectedIndex = -1;
        phase = GamePhase.Phase.PLAYING;
        // Snap the eased visual positions to spawn on the next paint.
        visualsNeedSnap = true;
        // Reset the floating-number layer for the fresh stage: drop any live
        // numbers and arm the HP watch at the new fighters' starting HP so the
        // first tick does not mistake the stage change for a big heal.
        floatingNumbers.clear();
        lastPlayerHp = player.getHealth();
        if (enemyTurnActive) {
            enemyTurnTimer.stop();
            enemyTurnActive = false;
        }
        repaint();
    }

    // Gives every body its own view of the shared sprite sheets.
    private void configureEnemy(Enemy body) {
        if (body.getType() == Enemy.EnemyType.BOUNCER) {
            body.setSpriteSheets(bouncerSheetDown, bouncerSheetUp, bouncerSheetSide);
        } else if (body.getType() == Enemy.EnemyType.SLINGER) {
            body.setSpriteSheets(slingerSheetDown, slingerSheetUp, slingerSheetSide);
        } else {
            // DEALER: one fixed frame per facing; cell 3 is never used.
            SpriteSheet dDown = (dealerSheet != null) ? SpriteSheet.fixedFrame(dealerSheet, 0) : null;
            SpriteSheet dUp = (dealerSheet != null) ? SpriteSheet.fixedFrame(dealerSheet, 1) : null;
            SpriteSheet dSide = (dealerSheet != null) ? SpriteSheet.fixedFrame(dealerSheet, 2) : null;
            body.setSpriteSheets(dDown, dUp, dSide);
        }
    }

    /*
     * Handles the R key across phases. During PLAYING it forfeits the run to
     * the bust summary (with full persistence there is no fair "restart
     * floor" - a run is a run). On the run-complete WON banner it keeps the
     * run descending: payout, shop, next floor. On LOST it ends the run: a
     * full reset (fresh player, deck, shop) is performed AND THEN the title
     * screen is shown; ENTER on the title starts the fresh run.
     */
    private void handleResetKey() {
        if (phase == GamePhase.Phase.WON) {
            // Run-complete banner: the pit goes deeper. The floor-6 payout
            // lands here since the banner preempted the normal clear handling.
            player.addCoins(StagePlan.PAYOUT);
            currentStage++;
            inShop = true;
            repaint();
        } else if (phase == GamePhase.Phase.LOST) {
            // Loss ends the run: full new-run reset, then show the title screen.
            player = null;
            shop = new Shop();
            startStage(1);
            inTitle = true;
        } else {
            // PLAYING: forfeit the run to the bust summary.
            phase = GamePhase.Phase.LOST;
            repaint();
        }
    }

    /*
     * Advances each unit's visual pixel position toward its logical tile pixel
     * by a fixed fraction of the remaining gap (ease-out), snapping when close.
     * Runs on the 64ms tick. Skipped until the layout is cached (lastCell > 0)
     * and until a pending post-reset snap has been applied by a paint.
     */
    private void easeVisuals() {
        if (visualsNeedSnap || lastCell <= 0) {
            return;
        }
        double ptx = lastGx + player.getCol() * lastCell;
        double pty = lastGy + player.getRow() * lastCell;
        playerVisualX = easeStep(playerVisualX, ptx);
        playerVisualY = easeStep(playerVisualY, pty);
        for (Enemy body : enemies) {
            if (body.isAlive()) {
                double etx = lastGx + body.getCol() * lastCell;
                double ety = lastGy + body.getRow() * lastCell;
                double[] visual = visualFor(body);
                visual[0] = easeStep(visual[0], etx);
                visual[1] = easeStep(visual[1], ety);
            }
        }
    }

    // Closes VISUAL_EASE of the gap between current and target, snapping to the
    // target once within VISUAL_SNAP_EPS pixels.
    private static double easeStep(double current, double target) {
        double next = current + (target - current) * VISUAL_EASE;
        return (Math.abs(target - next) < VISUAL_SNAP_EPS) ? target : next;
    }

    // True while a unit's visual position is still more than a snap epsilon away
    // from its logical tile — i.e., the unit is mid-slide (walk frames cycle).
    private static boolean isSliding(double vx, double vy, double tx, double ty) {
        return Math.abs(tx - vx) >= VISUAL_SNAP_EPS || Math.abs(ty - vy) >= VISUAL_SNAP_EPS;
    }

    // Method that draws the board, furniture, and cards every time repaint is called
    protected void paintComponent(Graphics g) {
        // This super call is required!
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();

        // Derive the layout from the panel size so everything scales linearly.
        // scale = height / 1000 reproduces the original 1000px-tall design at
        // scale 1.0 (200px strips, 108x156 cards) and a uniform multiple elsewhere.
        scale = h / 1000.0;
        stripH = Math.max(1, (int) Math.round(BASE_STRIP_H * scale));
        cardW = (int) Math.round(BASE_CARD_W * scale);
        cardH = (int) Math.round(BASE_CARD_H * scale);
        cardGap = Math.max(2, (int) Math.round(BASE_GAP * scale));

        // --- Title screen: shown once at boot; ENTER dismisses it. ---
        if (inTitle) {
            drawTitle(g2d, w, h);
            return;
        }

        // --- Shop screen: between stages the shop replaces the board and all
        //   furniture (strips, sidebar, HUD, enemy hand); nothing animates. ---
        if (inShop) {
            drawShop(g2d, w, h);
            return;
        }

        // --- Wooden strips: top and bottom ---
        drawWoodenStrip(g2d, 0, 0, w, stripH);
        drawWoodenStrip(g2d, 0, h - stripH, w, stripH);

        // --- Board area between the strips, right of the sidebar ---
        int boardX = SIDEBAR_W;
        int boardY = stripH;
        int boardW = w - SIDEBAR_W;
        int boardH = h - 2 * stripH;

        int cell = Math.min(boardW, boardH) / Board.SIZE;
        int gridW = cell * Board.SIZE;
        int gridH = cell * Board.SIZE;
        int gx = boardX + (boardW - gridW) / 2;
        int gy = boardY + (boardH - gridH) / 2;

        // --- Top-strip left labels: stage counter above, turn indicator below,
        //     recentered together as a two-row group within the strip ---
        drawStageIndicator(g2d);
        drawTurnIndicator(g2d, w);

        // Cache the layout so the 64ms tick can ease the visual positions, and
        // snap the eased visual positions to the current logical tiles after a
        // reset (or on the very first paint) so units start exactly at spawn.
        lastGx = gx;
        lastGy = gy;
        lastCell = cell;
        lastW = w;
        lastH = h;
        if (visualsNeedSnap) {
            playerVisualX = gx + player.getCol() * cell;
            playerVisualY = gy + player.getRow() * cell;
            for (Enemy body : enemies) {
                enemyVisuals.put(body, new double[] {gx + body.getCol() * cell,
                        gy + body.getRow() * cell});
            }
            visualsNeedSnap = false;
        }

        // Draw each tile; the tile border acts as the grid line
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                drawTile(g2d, board.getTile(row, col), gx + col * cell, gy + row * cell, cell, cell);
            }
        }

        // Highlight the selected card's zone over the tiles (under the tokens).
        drawZoneHighlight(g2d, gx, gy, cell);

        // Telegraph: highlight the enemy's next-turn action so the player can
        // see it coming (under the tokens). The Bouncer's charge path and the
        // Slinger's snipe line (when aligned) both draw in the same amber.
        drawTelegraph(g2d, gx, gy, cell);

        // Preview numbers for the hovered/selected card (over the telegraph,
        // under the tokens).
        drawPreviewNumbers(g2d, gx, gy, cell);

        // Click-to-move: the hovered walk path as dotted steps plus an AP
        // cost plate at the destination.
        drawPathPreview(g2d, gx, gy, cell);

        // Draw the player and enemy on top of the board, AT their eased visual
        // positions; the walk frames cycle only while a unit is still sliding.
        double ptx = gx + player.getCol() * cell;
        double pty = gy + player.getRow() * cell;
        player.draw(g2d, playerVisualX, playerVisualY, cell,
                isSliding(playerVisualX, playerVisualY, ptx, pty));
        for (Enemy body : enemies) {
            if (body.isAlive()) {
                double etx = gx + body.getCol() * cell;
                double ety = gy + body.getRow() * cell;
                double[] visual = visualFor(body);
                body.draw(g2d, visual[0], visual[1], cell,
                        isSliding(visual[0], visual[1], etx, ety));
            }
        }
        drawTargetIndicator(g2d, gx, gy, cell);

        // Attack effects on top of the fighters (suit glyphs, slash, chip),
        // then floating combat numbers above everything on the board; both
        // clipped so they never bleed into the wooden hand strips.
        drawAttackFx(g2d, gx, gy, cell, boardX, boardY, boardW, boardH);
        drawFloatingNumbers(g2d, boardX, boardY, boardW, boardH);

        // Thick dark-green border framing just the outside edge of the whole 7x7
        // grid block (where the grid meets the felt margin). The per-tile grid lines
        // above are left exactly as-is; this frame does not border the felt itself.
        // Clipped to the board rectangle so the frame never bleeds over the wooden
        // table strips above and below.
        Shape prevClip = g2d.getClip();
        g2d.clipRect(boardX, boardY, boardW, boardH);
        g2d.setColor(FELT_BORDER);
        int ob = 8;
        g2d.fillRect(gx - ob, gy - ob, gridW + 2 * ob, ob);          // top
        g2d.fillRect(gx - ob, gy + gridH, gridW + 2 * ob, ob);       // bottom
        g2d.fillRect(gx - ob, gy - ob, ob, gridH + 2 * ob);          // left
        g2d.fillRect(gx + gridW, gy - ob, ob, gridH + 2 * ob);       // right
        g2d.setClip(prevClip);

        // --- Left sidebar: discard pile count + compact list ---
        drawDiscardSidebar(g2d, 0, stripH, SIDEBAR_W, h - 2 * stripH);

        // --- Stats on the left of the bottom strip (mirrors the draw pile) ---
        drawStats(g2d, w, h);

        // --- Top strip: enemy face-down hand cards, enemy HP/AP bars (right) ---
        drawEnemyHand(g2d, w);

        // The clear banner floats over the top edge of the board area, drawn
        // AFTER the enemy hand so the cards can never cover it.
        drawClearBanner(g2d, w);
        drawEnemyStats(g2d, w, h);

        // --- Bottom strip: hand cards centered, draw pile on the right ---
        drawHand(g2d, w, h);
        drawDrawPile(g2d, w, h);

        // --- Terminal-phase overlay ---
        if (phase != GamePhase.Phase.PLAYING) {
            drawEndOverlay(g2d, w, h);
        }

        // --- Rules overlay (H), topmost ---
        if (inHelp) {
            drawHelp(g2d, w, h);
        }
    }

    /*
     * Renders the H-key rules overlay ON TOP of the game: a dimming scrim and
     * a felt panel in the existing palette with the complete rules reference -
     * the four suits (including falloff, flank, slam, and dash), the table
     * (spikes, the coin sweep, stairs), the turn economy, and the controls.
     * This is the written-in-the-game half of rule teaching (the hover plates
     * are the in-the-moment half). Static: no animation.
     */
    private void drawHelp(Graphics2D g, int w, int h) {
        double s = scale;
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(0, 0, w, h);

        int panelW = (int) Math.round(760 * s);
        int panelH = (int) Math.round(620 * s);
        int px = (w - panelW) / 2;
        int py = (h - panelH) / 2;
        int arc = (int) Math.round(18 * s);

        g.setColor(new Color(0x24, 0x5c, 0x26));
        g.fillRoundRect(px, py, panelW, panelH, arc, arc);
        g.setColor(CARD_BACK_ACCENT);
        g.setStroke(new BasicStroke(Math.max(2f, (float) (3 * s))));
        g.drawRoundRect(px, py, panelW, panelH, arc, arc);
        g.setStroke(new BasicStroke(1f));

        Color text = Color.decode("#ffe9b3");
        Color head = Color.decode("#ffd166");
        int pad = (int) Math.round(36 * s);

        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (28 * s))));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(text);
        String title = "HOW TO PLAY";
        int ty = py + (int) Math.round(56 * s);
        g.drawString(title, (w - fm.stringWidth(title)) / 2, ty);

        Font headFont = g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (17 * s)));
        Font lineFont = g.getFont().deriveFont(Font.PLAIN, Math.max(MIN_FONT, (float) (15 * s)));
        int headH = (int) Math.round(26 * s);
        int lineH = (int) Math.round(21 * s);
        int y = ty + (int) Math.round(30 * s);

        String[][] sections = {
            {"THE SUITS",
                "SPADES - melee, full value. From BEHIND its facing: +2 (FLANK).",
                "CLUBS - ranged along row/column: farther = stronger (max at 4 tiles).",
                "HEARTS - heal the card's value, never past your max HP.",
                "DIAMONDS - adjacent: shove (tier damage; +2 SLAM if it can't move).",
                "          distant: DASH exactly 2 tiles in a line - click the landing."},
            {"THE TABLE",
                "Spikes deal 3 to whoever enters. Coins are +1 chip - but the",
                "house sweeps leftover coins the moment the floor clears.",
                "Clear it and the STAIRS open at the top; walking is free then."},
            {"THE TURN",
                "3 AP per turn: a step, a card, or a cycle each cost 1.",
                "spend your last AP and the turn rolls on its own.",
                "You draw 2; a multi-enemy House shares one hand and 3 AP.",
                "Watch facing - a melee hit from behind deals +2 TO EITHER SIDE.",
                "A shove never turns; a body-blocked shove slams +2, House too."},
            {"CONTROLS",
                "ARROWS/WASD move - 1-5 select - SPACE play - X cycle - ENTER end turn",
                "TAB changes target - a selected distant diamond: ARROWS dash",
                "CLICK walks a path, selects a card, or plays the selected card",
                "RIGHT-CLICK a card cycles it - ESC clears the selection",
                "R forfeits the run - 0 skips the fight"}
        };
        for (String[] section : sections) {
            g.setFont(headFont);
            g.setColor(head);
            g.drawString(section[0], px + pad, y);
            y += headH - (int) Math.round(6 * s);
            g.setFont(lineFont);
            g.setColor(text);
            for (int i = 1; i < section.length; i++) {
                g.drawString(section[i], px + pad, y);
                y += lineH;
            }
            y += (int) Math.round(8 * s);
        }

        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (15 * s))));
        fm = g.getFontMetrics();
        g.setColor(text);
        String footer = "H / ESC / ENTER - back to the table";
        g.drawString(footer, (w - fm.stringWidth(footer)) / 2, py + panelH - (int) Math.round(24 * s));
    }

    /*
     * Renders the boot title screen INSTEAD of the board: a centered felt
     * panel in the existing palette with the game title, a one-line tag,
     * the two suit-role lines, the key controls (one centered line each),
     * and a footer. Static: no animation, and the board and HUD stay hidden
     * (the caller returns after this method).
     */
    private void drawTitle(Graphics2D g, int w, int h) {
        double s = scale;
        Color text = Color.decode("#ffe9b3");

        int panelW = (int) Math.round(680 * s);
        int panelH = (int) Math.round(520 * s);
        int px = (w - panelW) / 2;
        int py = (h - panelH) / 2;
        int arc = (int) Math.round(18 * s);

        // Felt panel body with a gold frame (same palette as the shop).
        g.setColor(new Color(0x24, 0x5c, 0x26));
        g.fillRoundRect(px, py, panelW, panelH, arc, arc);
        g.setColor(CARD_BACK_ACCENT);
        g.setStroke(new BasicStroke(Math.max(2f, (float) (3 * s))));
        g.drawRoundRect(px, py, panelW, panelH, arc, arc);
        g.setStroke(new BasicStroke(1f));

        // Big title, centered in the window.
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (44 * s))));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(text);
        String title = "HOUSE RULES";
        int ty = py + (int) Math.round(72 * s);
        g.drawString(title, (w - fm.stringWidth(title)) / 2, ty);

        // One-line tag under the title.
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (20 * s))));
        fm = g.getFontMetrics();
        String tag = "Clean out three tables. Beat the House.";
        g.drawString(tag, (w - fm.stringWidth(tag)) / 2, ty + (int) Math.round(44 * s));

        // The two suit-role lines.
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (17 * s))));
        fm = g.getFontMetrics();
        int suitY = ty + (int) Math.round(96 * s);
        g.drawString("Spades hit up close. Clubs hit from afar.",
                (w - fm.stringWidth("Spades hit up close. Clubs hit from afar.")) / 2, suitY);
        g.drawString("Hearts heal. Diamonds shove.",
                (w - fm.stringWidth("Hearts heal. Diamonds shove.")) / 2, suitY + (int) Math.round(34 * s));

        // The controls, one centered line each.
        g.setFont(g.getFont().deriveFont(Font.PLAIN, Math.max(MIN_FONT, (float) (15 * s))));
        fm = g.getFontMetrics();
        String[] keys = {
            "ARROWS / WASD - move (1 AP)",
            "1-5 - select a card",
            "SPACE - play the selected card",
            "X - cycle a card (1 AP)",
            "ENTER - end your turn",
            "R - forfeit the run",
            "0 - skip the fight",
            "CLICK - walk / select / play",
            "RIGHT-CLICK a card - cycle it",
            "H - how to play"
        };
        int ky = suitY + (int) Math.round(80 * s);
        int keyLineH = (int) Math.round(28 * s);
        for (String line : keys) {
            g.drawString(line, (w - fm.stringWidth(line)) / 2, ky);
            ky += keyLineH;
        }

        // Footer, pinned near the panel's bottom edge.
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (16 * s))));
        fm = g.getFontMetrics();
        g.setColor(text);
        String footer = "Press ENTER to take your seat.";
        g.drawString(footer, (w - fm.stringWidth(footer)) / 2, py + panelH - (int) Math.round(30 * s));
    }

    /*
     * Renders the between-stage shop INSTEAD of the board: a centered felt
     * panel in the existing palette titled THE SHOP, the player's coin count,
     * four numbered perk lines (name, price, one-line effect, OWNED when
     * purchased), and a footer. Lines the player cannot currently afford are
     * dimmed to gray; owned lines stay bright with an OWNED tag. Static: no
     * animation, and the enemy strip and HUD stay hidden (the caller returns
     * after this method).
     */
    private void drawShop(Graphics2D g, int w, int h) {
        double s = scale;
        Perk[] perks = Perk.values();

        int panelW = (int) Math.round(680 * s);
        int panelH = (int) Math.round(560 * s);
        int px = (w - panelW) / 2;
        int py = (h - panelH) / 2;
        int arc = (int) Math.round(18 * s);

        // Felt panel body with a gold frame (existing palette colors).
        g.setColor(new Color(0x24, 0x5c, 0x26));
        g.fillRoundRect(px, py, panelW, panelH, arc, arc);
        g.setColor(CARD_BACK_ACCENT);
        g.setStroke(new BasicStroke(Math.max(2f, (float) (3 * s))));
        g.drawRoundRect(px, py, panelW, panelH, arc, arc);
        g.setStroke(new BasicStroke(1f));

        Color text = Color.decode("#ffe9b3");
        int pad = (int) Math.round(36 * s);

        // Title, centered in the window.
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (30 * s))));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(text);
        String title = "THE SHOP";
        int ty = py + (int) Math.round(64 * s);
        g.drawString(title, (w - fm.stringWidth(title)) / 2, ty);

        // The player's current coin count.
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (20 * s))));
        fm = g.getFontMetrics();
        String coins = "COINS: " + player.getCoins();
        g.drawString(coins, (w - fm.stringWidth(coins)) / 2, ty + (int) Math.round(42 * s));

        // The buy-key hint: number keys buy, 0 buys the tenth perk.
        g.setFont(g.getFont().deriveFont(Font.PLAIN, Math.max(MIN_FONT, (float) (15 * s))));
        fm = g.getFontMetrics();
        String hint = "1-9, 0 - buy a perk";
        g.drawString(hint, (w - fm.stringWidth(hint)) / 2, ty + (int) Math.round(72 * s));

        // The numbered perk lines, drawn straight from the enum: key, name,
        // price, one-line effect, and OWNED beside purchased ones.
        // Unaffordable unowned lines are dimmed to gray.
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (17 * s))));
        fm = g.getFontMetrics();
        int lineH = fm.getHeight();
        int ly = ty + (int) Math.round(124 * s);
        for (int i = 0; i < perks.length; i++) {
            Perk perk = perks[i];
            boolean owned = shop.isPurchased(perk);
            boolean dimmed = !owned && !shop.canBuy(player, perk);
            g.setColor(dimmed ? CARD_DIM : text);
            String key = (i == 9) ? "0" : Integer.toString(i + 1);
            String head = key + "  " + perk.getDisplayName() + "   (" + perk.getPrice() + " coins)";
            String effect = owned ? perk.getEffectLine() + "   OWNED" : perk.getEffectLine();
            g.drawString(head + "   " + effect, px + pad, ly);
            ly += lineH + (int) Math.round(4 * s);
        }

        // Footer, pinned near the panel's bottom edge.
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (16 * s))));
        fm = g.getFontMetrics();
        g.setColor(text);
        String footer = "ENTER - take the next table";
        g.drawString(footer, (w - fm.stringWidth(footer)) / 2, py + panelH - (int) Math.round(30 * s));
    }

    /*
     * Draws the "FLOOR n" counter on the left side of the top wooden strip,
     * above the turn indicator, in the same soft-plate light-gold HUD style as
     * the enemy stats on the right of the strip. The floor and turn labels are
     * vertically recentered together as a two-row group within the strip. When
     * a clear banner is up (stageMessage), it is drawn centered in the strip.
     * Read-only: no state changes.
     */
    private void drawStageIndicator(Graphics2D g) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (16 * scale))));
        FontMetrics fm = g.getFontMetrics();
        String label = "FLOOR " + currentStage;
        int sx = 34;

        // The two top-strip labels share one vertically recentered group: the
        // stage counter on top, the turn indicator below it.
        int plateH = fm.getHeight() + 16;
        int plateGap = (int) Math.round(8 * scale);
        int groupTop = (stripH - (2 * plateH + plateGap)) / 2;
        int cy = groupTop + plateH / 2;               // stage label sits on top
        int baseline = cy + fm.getAscent() / 2 - 1;

        int plateW = fm.stringWidth(label) + 24;
        g.setColor(new Color(0, 0, 0, 90));
        g.fillRoundRect(sx - 12, cy - plateH / 2, plateW, plateH, 12, 12);
        g.setColor(Color.decode("#ffe9b3"));
        g.drawString(label, sx, baseline);
    }

    /*
     * Draws the turn indicator in the top wooden strip: "ENEMY TURN" while the
     * enemy-turn timer is running (enemyTurnActive), "YOUR TURN" otherwise
     * (player input is only live then). Positioned on the far left of the strip,
     * below the stage counter, so it never overlaps the centered enemy hand
     * cards or the right-aligned enemy stats. Same light-gold HUD text, scale
     * factor, and soft dark backing plate as the other top-strip labels. The
     * stage and turn labels are vertically recentered together as a group.
     * Read-only: no state changes.
     */
    private void drawTurnIndicator(Graphics2D g, int w) {
        String label = enemyTurnActive ? "ENEMY TURN" : "YOUR TURN";
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (16 * scale))));
        FontMetrics fm = g.getFontMetrics();
        int sx = 34;

        // The two top-strip labels share one vertically recentered group: the
        // stage counter on top, the turn indicator below it.
        int plateH = fm.getHeight() + 16;
        int plateGap = (int) Math.round(8 * scale);
        int groupTop = (stripH - (2 * plateH + plateGap)) / 2;
        int cy = groupTop + plateH + plateGap + plateH / 2;  // turn label sits below
        int baseline = cy + fm.getAscent() / 2 - 1;

        int plateW = fm.stringWidth(label) + 24;
        g.setColor(new Color(0, 0, 0, 90));
        g.fillRoundRect(sx - 12, cy - plateH / 2, plateW, plateH, 12, 12);
        g.setColor(Color.decode("#ffe9b3"));
        g.drawString(label, sx, baseline);
    }

    /*
     * Draws a translucent fill over the tiles the previewed hand card (the
     * selection, else the hovered card) can affect. Nothing is drawn when no
     * card is previewed or the index is out of range. The zone geometry comes from CardEffects.affectedTiles; the
     * color is blue when the selected card is currently playable and red when it
     * is not (reusing CardEffects.isPlayable, so an unplayable card still shows
     * its reach in red). Read-only: no state changes, no animation. Drawn over the
     * tiles but under the player and enemy so tokens and spikes stay readable.
     */
    private void drawZoneHighlight(Graphics2D g, int gx, int gy, int cell) {
        List<Card> hand = player.getHand();
        int idx = previewIndex();
        if (idx < 0 || idx >= hand.size()) {
            return;
        }
        Card selected = hand.get(idx);
        Enemy target = previewTarget();
        Color fill = CardEffects.isPlayable(selected, player, target, board, enemies)
                ? ZONE_PLAYABLE
                : ZONE_UNPLAYABLE;
        if (selected.getSuit() == Card.Suit.DIAMONDS
                && CardEffects.tileDistance(player, target) > 1) {
            // Dash v2: highlight every legal landing tile - the player picks
            // one with a click (Dec 14).
            g.setColor(fill);
            for (int[] landing : CardEffects.dashLandings(player, target, board, enemies)) {
                g.fillRect(gx + landing[1] * cell, gy + landing[0] * cell, cell, cell);
            }
            return;
        }
        for (int[] tile : CardEffects.affectedTiles(selected, player, board)) {
            g.setColor(fill);
            g.fillRect(gx + tile[1] * cell, gy + tile[0] * cell, cell, cell);
        }
    }

    // Light-blue target ring: only needed when the table has multiple bodies.
    private void drawTargetIndicator(Graphics2D g, int gx, int gy, int cell) {
        Enemy target = currentTarget();
        if (enemies.size() <= 1 || target == null || !target.isAlive()) {
            return;
        }
        g.setColor(CARD_SELECT_BORDER);
        int inset = Math.max(2, cell / 16);
        int width = Math.max(2, cell / 24);
        Stroke oldStroke = g.getStroke();
        g.setStroke(new BasicStroke(width));
        g.drawRect(gx + target.getCol() * cell + inset, gy + target.getRow() * cell + inset,
                cell - 2 * inset, cell - 2 * inset);
        g.setStroke(oldStroke);
    }

    /*
     * Highlights the enemy's next-turn telegraph in the same amber, branching
     * by type: the Bouncer's charge path (the same chargePath used by takeTurn
     * for execution) so the player sees the lunge coming, or the Slinger's
     * snipe line (the same snipeLine used by doSnipeIfAligned) so the player
     * sees the shot coming when aligned. The Dealer draws no telegraph at all:
     * its face-up hand is the information game. Nothing is drawn when the enemy
     * is dead or the line/path is empty. Read-only: no state changes.
     */
    private void drawTelegraph(Graphics2D g, int gx, int gy, int cell) {
        for (Enemy body : enemies) {
            if (!body.isAlive()) {
                continue;
            }
            List<int[]> path;
            if (body.getType() == Enemy.EnemyType.SLINGER) {
                path = body.snipeLine(board, player.getRow(), player.getCol());
            } else if (body.getType() == Enemy.EnemyType.BOUNCER) {
                path = body.chargePath(board, player.getRow(), player.getCol());
            } else {
                // DEALER: no telegraph; the face-up hand is its information game.
                continue;
            }
            for (int[] tile : path) {
                g.setColor(CHARGE_TELEGRAPH);
                g.fillRect(gx + tile[1] * cell, gy + tile[0] * cell, cell, cell);
            }
        }
    }

    /*
     * Draws a full-screen translucent dark plate with big centered text for the
     * terminal game phase. Reuses the light-gold text color and the scale factor.
     */
    private void drawEndOverlay(Graphics2D g, int w, int h) {
        g.setColor(new Color(0, 0, 0, 160));
        g.fillRect(0, 0, w, h);

        // WON is only reachable on the run-complete floor (6); every other
        // clear opens the stairs instead. LOST ends the run. Both screens
        // carry the run summary line.
        String title;
        String subline;
        String hint;
        if (phase == GamePhase.Phase.WON) {
            title = "RUN COMPLETE";
            subline = "floors cleared: " + currentStage
                    + "    coins: " + player.getCoins();
            hint = "the pit goes deeper - press R to keep descending";
        } else {
            title = "YOU BUST";
            subline = "floors cleared: " + (currentStage - 1)
                    + "    coins: " + player.getCoins();
            hint = "press R to return to the title";
        }

        g.setColor(Color.decode("#ffe9b3"));

        // Big centered title, with the summary and hint lines beneath it.
        Font titleFont = g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (48 * scale)));
        g.setFont(titleFont);
        FontMetrics tfm = g.getFontMetrics();
        int titleY = (h + tfm.getAscent()) / 2;
        g.drawString(title, (w - tfm.stringWidth(title)) / 2, titleY);

        Font subFont = g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (22 * scale)));
        g.setFont(subFont);
        FontMetrics sfm = g.getFontMetrics();
        int subY = titleY + sfm.getHeight();
        g.drawString(subline, (w - sfm.stringWidth(subline)) / 2, subY);
        int hintY = subY + sfm.getHeight();
        g.drawString(hint, (w - sfm.stringWidth(hint)) / 2, hintY);
    }

    /*
     * Draws a horizontal wooden plank band: alternating plank shading with
     * a soft light-to-dark gradient and dark seams between planks.
     */
    private void drawWoodenStrip(Graphics2D g, int x, int y, int w, int h) {
        // Exactly three equal-height planks fill the strip with no cutoff plank.
        // The last plank absorbs any integer-division remainder so the band always
        // spans the full strip height.
        int plankCount = 3;
        int basePlankH = h / plankCount;
        for (int i = 0; i < plankCount; i++) {
            int py = y + i * basePlankH;
            int ph = (i == plankCount - 1) ? (y + h - py) : basePlankH;
            // Alternate two base tones for the planks
            Color top = (i % 2 == 0) ? WOOD_LIGHT : WOOD_BASE;
            Color bottom = (i % 2 == 0) ? WOOD_BASE : WOOD_DARK;
            g.setPaint(new GradientPaint(x, py, top, x, py + ph, bottom));
            g.fillRect(x, py, w, ph);
            // Dark seam line at the top of each plank
            g.setColor(WOOD_SEAM);
            g.fillRect(x, py, w, 2);
        }
        // Subtle grain: a few thin, darker horizontal streaks
        g.setColor(new Color(0x4a, 0x2a, 0x12, 60));
        Random grain = new Random(42); // fixed seed keeps the grain stable across repaints
        for (int i = 0; i < 10; i++) {
            int gy = y + grain.nextInt(Math.max(1, h - 4)) + 2;
            int glen = 40 + grain.nextInt(Math.max(1, w / 3));
            int gxx = grain.nextInt(Math.max(1, w - glen));
            g.fillRect(x + gxx, gy, glen, 1);
        }
    }

    /*
     * Draws the enemy's hand on the top wooden strip, right to left (mirroring
     * the player's left-to-right hand on the bottom strip). For most enemy types
     * only card backs are rendered; the Dealer's hand is the exception and is
     * drawn face-up (the finale's information game). Dealer telegraph: on the
     * tick before a card play, the about-to-be-played card is drawn raised
     * with the selection border (the same visual language as the player's own
     * selection). After the play, the latched card keeps rendering face-up
     * over the rightmost card until the next play replaces it (linger), so a
     * played card is never on screen for less than a full beat.
     */
    /*
     * Draws the post-clear banner ("TABLE CLEARED ... TAKE THE STAIRS") as a
     * dark plate with light-gold text, centered horizontally just below the
     * top strip - out of the enemy hand's territory. Read-only.
     */
    private void drawClearBanner(Graphics2D g, int w) {
        if (stageMessage == null) {
            return;
        }
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (17 * scale))));
        FontMetrics fm = g.getFontMetrics();
        int mw = fm.stringWidth(stageMessage) + 28;
        int mh = fm.getHeight() + 14;
        int mx = (w - mw) / 2;
        int my = stripH + (int) Math.round(6 * scale);
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRoundRect(mx, my, mw, mh, 12, 12);
        g.setColor(Color.decode("#ffe9b3"));
        g.drawString(stageMessage, (w - fm.stringWidth(stageMessage)) / 2,
                my + (mh + fm.getAscent()) / 2 - 3);
    }

    private void drawEnemyHand(Graphics2D g, int w) {
        int count = (houseAI != null) ? houseAI.getHandCount() : enemy.getHandCount();
        if (count == 0) {
            return;
        }
        int total = count * cardW + (count - 1) * cardGap;
        int startX = (w - total) / 2;
        int topY = (stripH - cardH) / 2;
        boolean faceUp = enemy.getType() == Enemy.EnemyType.DEALER;

        // Right-to-left: the first card appears at the right, each subsequent one to its left
        for (int i = 0; i < count; i++) {
            int x = startX + (count - 1 - i) * (cardW + cardGap);
            if (faceUp) {
                Card card = enemy.getCardAt(i);
                // Telegraph tick: the card the Dealer is about to play rises
                // with the light-blue selection border, exactly like the
                // player's own selected card (reference equality - the peek
                // returns the actual hand instance).
                boolean telegraph = (card == dealerTelegraphCard);
                int raise = telegraph ? Math.max(2, (int) Math.round(SELECT_RAISE * scale)) : 0;
                drawCardFace(g, card, x, topY - raise, cardW, cardH, telegraph, false);
            } else {
                drawCardBack(g, x, topY, cardW, cardH);
            }
        }

        // Dealer card-play flash: the latched card sits face-up over the
        // rightmost card for one beat, then the latch is cleared.
        if (enemyPlayedCard != null) {
            int flashX = startX + (count - 1) * (cardW + cardGap);
            drawCardFace(g, enemyPlayedCard, flashX, topY, cardW, cardH, false, false);
        }
    }

    /*
     * Draws the player's HP and AP as horizontal bars on the left side of the
     * bottom wooden strip, with the numeric counter on top of each bar. Red
     * fills HP, blue fills AP. Coins are drawn as text beneath the bars.
     */
    private void drawStats(Graphics2D g, int w, int h) {
        int stripTop = h - stripH;
        int barW = (int) (160 * scale);
        drawFighterBars(g, "PLAYER", 34, stripTop, barW, true);
    }

    /*
     * Draws the enemy's HP and AP as horizontal bars on the right side of the
     * top wooden strip (its original location), with the numeric counter on
     * top of each bar. Red fills HP, blue fills AP.
     */
    private void drawEnemyStats(Graphics2D g, int w, int h) {
        int barW = (int) (160 * scale);
        int left = w - barW - 34;
        drawFighterBars(g, currentTarget().getType().name(), left, 0, barW, false);
    }

    /*
     * Shared bar layout for a fighter's HP and AP: two stacked horizontal bars
     * (red HP, blue AP), each with "LABEL current/max" centered on top.
     * stripTop is the top edge of the strip the block is vertically centered in.
     * When isPlayer, the coin counter is drawn as text beneath the bars.
     */
    private void drawFighterBars(Graphics2D g, String label, int left, int stripTop, int barW, boolean isPlayer) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (14 * scale))));
        FontMetrics fm = g.getFontMetrics();

        int barH = Math.max(6, (int) (10 * scale));
        int rowGap = Math.max(8, (int) (14 * scale));
        int blockH = 2 * barH + rowGap + (isPlayer ? rowGap + fm.getHeight() : 0);
        int top = stripTop + (stripH - blockH) / 2;

        int hp = isPlayer ? player.getHealth() : enemy.getHealth();
        // Instance caps, not the type/base constants: floor bonuses scale the
        // enemy's max HP, and IRON_HEART / SECOND_WIND scale the player's.
        int maxHp = isPlayer ? player.getMaxHealth() : enemy.getMaxHealth();
        int ap = isPlayer ? player.getActionPoints()
                : (houseAI != null ? houseAI.getActionPoints() : enemy.getActionPoints());
        int maxAp = isPlayer ? player.getMaxActionPoints() : Enemy.MAX_ACTION_POINTS;

        drawBarRow(g, label + " HP", left, top, barW, barH, hp, maxHp, Color.decode("#e53935"));
        String apLabel = (!isPlayer && houseAI != null) ? "HOUSE AP" : label + " AP";
        drawBarRow(g, apLabel, left, top + barH + rowGap, barW, barH, ap, maxAp, Color.decode("#42a5f5"));

        if (isPlayer) {
            int coinsY = top + 2 * barH + 2 * rowGap + fm.getAscent();
            g.setColor(Color.decode("#ffe9b3"));
            g.drawString("Coins: " + player.getCoins(), left, coinsY);
        }
    }

    /*
     * Draws one stat bar: a dark rounded track, a colored fill proportional to
     * current/max, and "LABEL current/max" text centered on top of the bar.
     */
    private void drawBarRow(Graphics2D g, String label, int x, int y, int w, int barH,
                            int current, int max, Color fill) {
        // Counter text centered on top of the bar
        String counter = label + " " + current + "/" + max;
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (11 * scale))));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(Color.decode("#ffe9b3"));
        g.drawString(counter, x + (w - fm.stringWidth(counter)) / 2, y - 3);

        // Track + fill
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRoundRect(x, y, w, barH, barH, barH);
        int fw = (int) (w * Math.max(0, Math.min(1, (double) current / Math.max(1, max))));
        if (fw > 0) {
            g.setColor(fill);
            g.fillRoundRect(x, y, fw, barH, barH, barH);
        }
        g.setColor(new Color(0xff, 0xff, 0xff, 60));
        g.drawRoundRect(x, y, w, barH, barH, barH);
    }

    /*
     * Draws a single tile: a green felt base for every type, with the sprite
     * art layered on top for TABLE, SPIKE, and COIN. Each tile gets a 4px
     * filled border in a darker green than the felt.
     */
    private void drawTile(Graphics2D g, Board.TileType type, int x, int y, int w, int h) {
        // VOID is off the table: a dark carved-out hole, no felt, no border.
        if (type == Board.TileType.VOID) {
            g.setColor(Color.decode("#1a120b"));
            g.fillRect(x, y, w, h);
            return;
        }
        // Green felt base for every tile type; the sprite art layers on top.
        g.setColor(Color.decode("#2f7a30"));
        g.fillRect(x, y, w, h);

        // SPIKE art comes from the board pieces sheet (frame 1) on top of the
        // green felt base. FLOOR stays plain; when the sheet is missing
        // nothing further is drawn.
        if (type == Board.TileType.SPIKE && boardPieces != null) {
            drawSpriteFrame(g, boardPieces.getFrame(1), x, y, w, h);
        }

        // TABLE blockers are the house's chip stack (art pass, Dec 14): a
        // tall stack, deliberately NOT gold, so it never reads as the flat
        // spinning pickup coin. Falls back to the old mini-table frame.
        if (type == Board.TileType.TABLE) {
            if (coinStack != null) {
                drawSpriteFrame(g, coinStack.getFrame(0), x, y, w, h);
            } else if (boardPieces != null) {
                drawSpriteFrame(g, boardPieces.getFrame(0), x, y, w, h);
            }
        }

        // COIN spins (art pass, Dec 14): the six-frame "coin spin" sheet in
        // reading order, advanced by wall-clock time so every repaint animates.
        // Falls back to the static board-pieces coin when the sheet is absent.
        if (type == Board.TileType.COIN) {
            if (coinSpin != null) {
                int frame = (int) ((System.currentTimeMillis() / COIN_FRAME_MS)
                        % coinSpin.frameCount());
                drawSpriteFrame(g, coinSpin.getFrame(frame), x, y, w, h);
            } else if (boardPieces != null) {
                drawSpriteFrame(g, boardPieces.getFrame(2), x, y, w, h);
            }
        }

        // STAIRS uses the girlfriend-drawn sprite when present (art pass,
        // Dec 14); otherwise the original code-drawn pit with receding steps.
        if (type == Board.TileType.STAIRS) {
            if (stairsSprite != null) {
                drawSpriteFrame(g, stairsSprite.getFrame(0), x, y, w, h);
            } else {
                g.setColor(Color.decode("#1a120b"));
                g.fillRect(x + 6, y + 6, w - 12, h - 12);
                g.setColor(Color.decode("#8a6a45"));
                for (int i = 0; i < 3; i++) {
                    int inset = 10 + i * 7;
                    g.fillRect(x + inset, y + inset, w - 2 * inset, 3);
                }
            }
        }

        // 4px filled border around the tile, darker green than the felt
        g.setColor(FELT_BORDER);
        int b = 4;
        g.fillRect(x, y, w, b);            // top
        g.fillRect(x, y + h - b, w, b);    // bottom
        g.fillRect(x, y, b, h);            // left
        g.fillRect(x + w - b, y, b, h);    // right
    }

    // Draws one 32x32 sprite frame scaled onto a tile, nearest-neighbor so
    // the pixel art stays crisp. Used by every tile-art layer.
    private void drawSpriteFrame(Graphics2D g, java.awt.image.BufferedImage frame,
            int x, int y, int w, int h) {
        Object oldHint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(frame, x, y, w, h, null);
        if (oldHint != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }

    /*
     * Draws the four hand cards centered on the bottom wooden strip.
     * Each card is a white rounded rectangle with a rank label and suit glyph;
     * hearts/diamonds render red, clubs/spades render black.
     */
    /*
     * Maps a mouse position to a hand card index using the same geometry as
     * drawHand, and stores it as hoverCardIndex (repainting on change).
     * Hover is only live during normal play with the player's turn unlocked.
     */
    private void updateHover(int mx, int my) {
        int idx = -1;
        if (!inTitle && !inShop && !inHelp && phase == GamePhase.Phase.PLAYING
                && !enemyTurnActive) {
            idx = handIndexAt(mx, my);
        }
        if (idx != hoverCardIndex) {
            hoverCardIndex = idx;
            repaint();
        }
        updateBoardHover(idx == -1 ? mx : -1, idx == -1 ? my : -1);
    }

    /*
     * Board half of the hover: when the mouse is over a reachable board tile
     * (and no card is hovered or selected), compute the BFS preview path to
     * it, truncated to the player's remaining AP. (-1, -1) clears the hover.
     */
    private void updateBoardHover(int mx, int my) {
        int tr = -1;
        int tc = -1;
        Enemy nextHover = null;
        java.util.List<int[]> path = null;
        if (mx >= 0 && !inTitle && !inShop && phase == GamePhase.Phase.PLAYING
                && !enemyTurnActive && walkQueue == null && player != null
                && lastCell > 0) {
            int c = (mx - lastGx) / lastCell;
            int r = (my - lastGy) / lastCell;
            boolean onBoard = r >= 0 && r < Board.SIZE && c >= 0 && c < Board.SIZE;
            if (onBoard) {
                nextHover = enemyAt(r, c);
            }
            if (onBoard && selectedIndex >= 0) {
                // A selection suspends the walk preview, but the tile under
                // the mouse is still tracked so the DASH plate can follow it.
                List<Card> hand = player.getHand();
                if (selectedIndex < hand.size()
                        && hand.get(selectedIndex).getSuit() == Card.Suit.DIAMONDS) {
                    tr = r;
                    tc = c;
                }
            } else if (onBoard && board.isWalkable(r, c)
                    && !(r == player.getRow() && c == player.getCol())) {
                java.util.List<int[]> full = Pathfind.shortestPath(board,
                        player.getRow(), player.getCol(), r, c, enemies);
                if (!full.isEmpty()) {
                    // Post-clear walking is free: never truncate to AP.
                    int ap = clearHandled ? Integer.MAX_VALUE : player.getActionPoints();
                    path = full.size() <= ap ? full : full.subList(0, ap);
                    // The click target is the plate tile (the path's end),
                    // which may be short of the hovered tile when AP runs out.
                    int[] end = path.get(path.size() - 1);
                    tr = end[0];
                    tc = end[1];
                }
            }
        }
        if (tr != hoverTileR || tc != hoverTileC || nextHover != hoverEnemy) {
            hoverTileR = tr;
            hoverTileC = tc;
            hoverEnemy = nextHover;
            previewPath = path;
            repaint();
        }
    }

    /*
     * Dashes the selected distant diamond to (r, c) when it is a legal
     * landing and AP remain: plays the card, spawns the dash FX from the old
     * tile to the landing, clears the selection and any queued walk, and
     * re-checks the outcome and stairs. Returns whether the dash happened.
     * Shared by the mouse click path and the arrow-key direction path.
     */
    private boolean tryDashTo(int r, int c) {
        List<Card> hand = player.getHand();
        if (selectedIndex < 0 || selectedIndex >= hand.size()
                || player.getActionPoints() <= 0) {
            return false;
        }
        Card sel = hand.get(selectedIndex);
        Enemy target = currentTarget();
        if (sel.getSuit() != Card.Suit.DIAMONDS
                || CardEffects.tileDistance(player, target) <= 1) {
            return false;
        }
        for (int[] landing : CardEffects.dashLandings(player, target, board, enemies)) {
            if (landing[0] == r && landing[1] == c) {
                int pr = player.getRow();
                int pc = player.getCol();
                CardEffects.playDash(sel, player, target, board, deck, r, c, enemies);
                spawnAttackFx(AttackFx.Kind.DASH, pr, pc,
                        player.getRow(), player.getCol(), 0, 0);
                selectedIndex = -1;
                walkQueue = null;
                checkOutcome();
                checkStairs();
                return true;
            }
        }
        return false;
    }

    /*
     * Full click play (Dec 14): LEFT on a hand card toggles its selection
     * (mirrors 1-5); LEFT on the board with a card selected plays it (same
     * as SPACE); LEFT on a reachable board tile with nothing selected walks
     * the preview path. RIGHT on a hand card cycles it (seamless ditching,
     * mirrors X on the selection); RIGHT anywhere else clears the selection.
     */
    private void handleMousePress(int mx, int my, int button) {
        if (inHelp) {
            inHelp = false;
            repaint();
            return;
        }
        if (inTitle || inShop || phase != GamePhase.Phase.PLAYING || enemyTurnActive
                || player == null || lastCell <= 0) {
            return;
        }
        int handIdx = handIndexAt(mx, my);
        if (button == MouseEvent.BUTTON3) {
            if (handIdx >= 0) {
                player.cycle(deck, handIdx);
            } else {
                selectedIndex = -1;
            }
            repaint();
            return;
        }
        if (button != MouseEvent.BUTTON1) {
            return;
        }
        if (handIdx >= 0) {
            handleSelect(handIdx);
            repaint();
            return;
        }
        int boardC = (mx - lastGx) / lastCell;
        int boardR = (my - lastGy) / lastCell;
        Enemy clicked = (boardR >= 0 && boardR < Board.SIZE
                && boardC >= 0 && boardC < Board.SIZE) ? enemyAt(boardR, boardC) : null;
        if (clicked != null) {
            enemy = clicked;
        }
        if (selectedIndex >= 0) {
            List<Card> hand = player.getHand();
            Card sel = (selectedIndex < hand.size()) ? hand.get(selectedIndex) : null;
            if (sel != null && sel.getSuit() == Card.Suit.DIAMONDS
                    && CardEffects.tileDistance(player, currentTarget()) > 1) {
                // Chosen-tile dash: only a click on a legal landing fires.
                tryDashTo(boardR, boardC);
                repaint();
                return;
            }
            handlePlay();
            repaint();
            return;
        }
        if (clicked != null) {
            repaint();
            return;
        }
        // Click-to-move: a press on the hovered board tile turns the preview
        // path into the walk queue; the 64ms tick walks it one step at a time.
        if (previewPath == null || hoverTileR < 0 || walkQueue != null) {
            return;
        }
        int c = (mx - lastGx) / lastCell;
        int r = (my - lastGy) / lastCell;
        if (r == hoverTileR && c == hoverTileC) {
            walkQueue = new java.util.ArrayList<>(previewPath);
            previewPath = null;
            hoverTileR = -1;
            hoverTileC = -1;
            repaint();
        }
    }

    // The hand card index under the mouse, or -1 (same geometry as drawHand).
    private int handIndexAt(int mx, int my) {
        if (player == null || cardW <= 0) {
            return -1;
        }
        List<Card> hand = player.getHand();
        if (hand.isEmpty()) {
            return -1;
        }
        int total = hand.size() * cardW + (hand.size() - 1) * cardGap;
        int startX = (lastW - total) / 2;
        int topY = lastH - stripH + (stripH - cardH) / 2;
        int raise = Math.max(2, (int) Math.round(SELECT_RAISE * scale));
        if (my < topY - raise || my > topY + cardH || mx < startX) {
            return -1;
        }
        int rel = mx - startX;
        int i = rel / (cardW + cardGap);
        if (i < hand.size() && rel % (cardW + cardGap) <= cardW) {
            return i;
        }
        return -1;
    }

    // The card the preview system is showing: the selection wins, else hover.
    private int previewIndex() {
        if (selectedIndex >= 0) {
            return selectedIndex;
        }
        return hoverCardIndex;
    }

    /*
     * Draws the preview numbers for the previewed card (selection, else
     * hover) so the exact effect is visible before committing (C1): melee
     * damage at the enemy for spades, falloff damage for clubs, the heal
     * amount at the player for hearts, and the shove tier plus landing tile
     * for diamonds. Nothing is drawn for unplayable cards (their zone already
     * shows red). Read-only: no state changes.
     */
    private void drawPreviewNumbers(Graphics2D g, int gx, int gy, int cell) {
        List<Card> hand = player.getHand();
        int idx = previewIndex();
        if (idx < 0 || idx >= hand.size() || player.getActionPoints() <= 0) {
            return;
        }
        Card card = hand.get(idx);
        Enemy target = previewTarget();
        if (!CardEffects.isPlayable(card, player, target, board, enemies)) {
            return;
        }
        switch (card.getSuit()) {
            case SPADES:
                int spadeDamage = CardEffects.meleeDamage(card);
                boolean flanked = CardEffects.isFlanked(target.getRow(), target.getCol(),
                        target.getFacing(), player.getRow(), player.getCol());
                if (flanked) {
                    spadeDamage += CardEffects.FLANK_BONUS;
                }
                // Naming the bonus on the plate is how the game teaches the
                // rule (Dec 14): the number changes and the tag says why.
                drawNumberPlate(g, gx, gy, cell, target.getRow(), target.getCol(),
                        flanked ? spadeDamage + " FLANK" : Integer.toString(spadeDamage));
                break;
            case CLUBS:
                drawNumberPlate(g, gx, gy, cell, target.getRow(), target.getCol(),
                        Integer.toString(CardEffects.rangedFalloff(card.getRank(),
                                CardEffects.tileDistance(player, target),
                                player.getFalloffReduction())));
                break;
            case HEARTS:
                int heal = Math.min(card.getRank(), player.getMaxHealth() - player.getHealth());
                drawNumberPlate(g, gx, gy, cell, player.getRow(), player.getCol(), "+" + heal);
                break;
            case DIAMONDS:
                if (CardEffects.tileDistance(player, target) > 1) {
                    // Dash v2: the DASH plate follows the mouse over the legal
                    // landing tiles (drawTilePlate = centered INSIDE the tile,
                    // never bleeding onto a neighbor unit).
                    for (int[] landing : CardEffects.dashLandings(player, target, board, enemies)) {
                        if (landing[0] == hoverTileR && landing[1] == hoverTileC) {
                            drawTilePlate(g, gx, gy, cell, landing[0], landing[1], "DASH");
                            break;
                        }
                    }
                    break;
                }
                // Simulate the push with every living body as a blocker.
                int[] landing = CardEffects.shoveLanding(player, target, board, enemies);
                int landR = landing[0];
                int landC = landing[1];
                int tier = CardEffects.shoveTier(card.getRank());
                String label;
                if (landR == target.getRow() && landC == target.getCol()) {
                    label = tier + "+" + CardEffects.WALL_SLAM_BONUS + " SLAM"; // pinned
                } else if (board.getTile(landR, landC) == Board.TileType.SPIKE) {
                    label = tier + "+" + Player.SPIKE_DAMAGE;
                } else {
                    label = Integer.toString(tier);
                }
                drawNumberPlate(g, gx, gy, cell, landR, landC, label);
                break;
            default:
                break;
        }
    }

    /*
     * Draws the click-to-move preview for the hovered tile: a dotted step
     * trail (spike steps tinted red so the cost of the route is visible) and
     * an AP cost plate at the destination. Nothing is drawn without a hover
     * path. Read-only: no state changes.
     */
    private void drawPathPreview(Graphics2D g, int gx, int gy, int cell) {
        if (previewPath == null || previewPath.isEmpty()) {
            return;
        }
        for (int[] step : previewPath) {
            boolean spike = board.getTile(step[0], step[1]) == Board.TileType.SPIKE;
            g.setColor(spike ? new Color(220, 80, 80, 160) : new Color(255, 233, 179, 160));
            int dot = Math.max(4, cell / 4);
            g.fillOval(gx + step[1] * cell + (cell - dot) / 2,
                    gy + step[0] * cell + (cell - dot) / 2, dot, dot);
        }
        int[] dest = previewPath.get(previewPath.size() - 1);
        drawNumberPlate(g, gx, gy, cell, dest[0], dest[1],
                clearHandled ? "FREE" : previewPath.size() + " AP");
    }

    // A small dark plate with a light-gold label, centered INSIDE the tile
    // (for destination markers like DASH, where 'above the tile' would land
    // on a neighboring unit).
    private void drawTilePlate(Graphics2D g, int gx, int gy, int cell,
                               int row, int col, String label) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (15 * scale))));
        FontMetrics fm = g.getFontMetrics();
        int pw = fm.stringWidth(label) + 12;
        int ph = fm.getHeight() + 4;
        int px = gx + col * cell + (cell - pw) / 2;
        int py = gy + row * cell + (cell - ph) / 2;
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(px, py, pw, ph, 10, 10);
        g.setColor(Color.decode("#ffe9b3"));
        g.drawString(label, px + 6, py + fm.getAscent() + 2);
    }

    // A small dark plate with a light-gold number, centered above the tile.
    private void drawNumberPlate(Graphics2D g, int gx, int gy, int cell,
                                 int row, int col, String label) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (18 * scale))));
        FontMetrics fm = g.getFontMetrics();
        int pw = fm.stringWidth(label) + 16;
        int ph = fm.getHeight() + 6;
        int px = gx + col * cell + (cell - pw) / 2;
        int py = gy + row * cell - ph + 4;
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(px, py, pw, ph, 10, 10);
        g.setColor(Color.decode("#ffe9b3"));
        g.drawString(label, px + 8, py + fm.getAscent() + 3);
    }

    private void drawHand(Graphics2D g, int w, int h) {
        List<Card> hand = player.getHand();
        if (hand.isEmpty()) {
            return;
        }
        int total = hand.size() * cardW + (hand.size() - 1) * cardGap;
        int startX = (w - total) / 2;
        int topY = h - stripH + (stripH - cardH) / 2;

        boolean apAvailable = player.getActionPoints() > 0;
        for (int i = 0; i < hand.size(); i++) {
            Card card = hand.get(i);
            // A card is playable only when its effect can happen AND AP remain.
            boolean playable = apAvailable && playableOnAny(card);
            boolean selected = (i == selectedIndex);
            int cardY = topY - (selected ? Math.max(2, (int) Math.round(SELECT_RAISE * scale)) : 0);
            drawCardFace(g, card, startX + i * (cardW + cardGap), cardY, cardW, cardH, selected, !playable);
        }
    }

    // Draws one face-up playing card at the given rectangle. When dimmed, the
    // card renders in gray to signal it is not currently playable. When selected,
    // it is drawn with a raised light-blue border.
    private void drawCardFace(Graphics2D g, Card card, int x, int y, int w, int h,
                             boolean selected, boolean dimmed) {
        double s = scale;
        int arc = Math.max(4, (int) Math.round(16 * s));
        // Soft drop shadow
        g.setColor(new Color(0, 0, 0, 70));
        g.fillRoundRect(x + (int) Math.round(4 * s), y + (int) Math.round(5 * s), w, h, arc, arc);
        // Card body: white normally, gray when dimmed
        g.setColor(dimmed ? CARD_DIM : CARD_WHITE);
        g.fillRoundRect(x, y, w, h, arc, arc);
        g.setColor(dimmed ? new Color(90, 90, 90) : new Color(150, 150, 150));
        g.drawRoundRect(x, y, w, h, arc, arc);

        Color color = dimmed ? Color.decode("#444444") : (isRed(card.getSuit()) ? CARD_RED : CARD_BLACK);
        g.setColor(color);

        int pad = Math.max(2, (int) Math.round(10 * s));
        int cornerGlyph = Math.max(4, (int) Math.round(18 * s));
        float cornerFont = Math.max(MIN_FONT, (float) (22 * s));
        // Corner index: rank above a small suit glyph
        g.setFont(g.getFont().deriveFont(Font.BOLD, cornerFont));
        FontMetrics fm = g.getFontMetrics();
        String rank = rankLabel(card.getRank());
        g.drawString(rank, x + pad, y + pad + fm.getAscent());
        double glyphY = y + pad + fm.getHeight() + 2;
        drawSuit(g, card.getSuit(), x + pad, glyphY, cornerGlyph, cornerGlyph);

        // Large centered suit
        double big = Math.min(w, h) * 0.42;
        drawSuit(g, card.getSuit(), x + (w - big) / 2.0, y + (h - big) / 2.0, big, big);

        // Mirrored index in the bottom-right corner
        Graphics2D gRot = (Graphics2D) g.create();
        gRot.rotate(Math.PI, x + w / 2.0, y + h / 2.0);
        gRot.setColor(color);
        gRot.setFont(g.getFont().deriveFont(Font.BOLD, cornerFont));
        gRot.drawString(rank, x + pad, y + pad + fm.getAscent());
        gRot.dispose();

        // Selected card: a thick light-blue border on top of the body
        if (selected) {
            g.setColor(CARD_SELECT_BORDER);
            g.setStroke(new BasicStroke(Math.max(1.5f, (float) (4 * s))));
            g.drawRoundRect(x - 2, y - 2, w + 4, h + 4, arc + 2, arc + 2);
            g.setStroke(new BasicStroke(1f));
        }
    }

    /*
     * Draws the draw pile on the right side of the bottom strip as a stack of
     * face-down card backs with the remaining count shown on top.
     */
    private void drawDrawPile(Graphics2D g, int w, int h) {
        int px = w - cardW - 34;
        // Nudge the pile up so the "DRAW" caption under it clears the window bottom.
        int py = h - stripH + (stripH - cardH) / 2 - Math.max(2, (int) Math.round(10 * scale));

        // Stack: a few offset backs beneath the top card to imply depth.
        // An empty pile (mid-reshuffle) draws no stack - just the dimmed 0.
        int remaining = deck.getDrawPileCount();
        if (remaining > 0) {
            int stackOff = Math.max(2, (int) Math.round(4 * scale));
            for (int i = 3; i >= 1; i--) {
                drawCardBack(g, px - i * stackOff, py + i * stackOff, cardW, cardH);
            }
            drawCardBack(g, px, py, cardW, cardH);
        }

        // Count label centered on the top card back (dimmed when empty)
        g.setColor(remaining > 0 ? Color.WHITE : new Color(255, 255, 255, 110));
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (20 * scale))));
        FontMetrics fm = g.getFontMetrics();
        String count = String.valueOf(remaining);
        g.drawString(count, px + (cardW - fm.stringWidth(count)) / 2, py + cardH / 2 + fm.getAscent() / 2);

        // Small caption under the pile
        g.setColor(Color.decode("#ffe9b3"));
        g.setFont(g.getFont().deriveFont(Font.PLAIN, Math.max(MIN_FONT, (float) (12 * scale))));
        fm = g.getFontMetrics();
        String caption = "DRAW";
        g.drawString(caption, px + (cardW - fm.stringWidth(caption)) / 2, py + cardH + 16);
    }

    // Draws a single face-down card back: dark red body, gold frame, crosshatch.
    private void drawCardBack(Graphics2D g, int x, int y, int w, int h) {
        double s = scale;
        int backArc = Math.max(4, (int) Math.round(16 * s));
        int inner = Math.max(2, (int) Math.round(6 * s));
        int innerArc = Math.max(3, (int) Math.round(10 * s));
        g.setColor(new Color(0, 0, 0, 70));
        g.fillRoundRect(x + (int) Math.round(4 * s), y + (int) Math.round(5 * s), w, h, backArc, backArc);
        g.setColor(CARD_BACK);
        g.fillRoundRect(x, y, w, h, backArc, backArc);
        g.setColor(CARD_BACK_ACCENT);
        g.setStroke(new BasicStroke(Math.max(1f, (float) (2 * s))));
        g.drawRoundRect(x + inner, y + inner, w - 2 * inner, h - 2 * inner, innerArc, innerArc);

        // Diamond crosshatch clipped to the inner frame
        Shape old = g.getClip();
        g.setClip(new java.awt.geom.RoundRectangle2D.Double(
                x + inner + 1, y + inner + 1, w - 2 * (inner + 1), h - 2 * (inner + 1), innerArc, innerArc));
        g.setColor(new Color(0xd9, 0xb4, 0x4a, 90));
        int step = Math.max(4, (int) Math.round(10 * s));
        for (int d = -h; d < w; d += step) {
            g.drawLine(x + 7 + d, y + 7, x + 7 + d + h, y + 7 + h);
            g.drawLine(x + 7 + d + h, y + 7, x + 7 + d, y + 7 + h);
        }
        g.setClip(old);
        g.setStroke(new BasicStroke(1f));
    }

    /*
     * Draws the left sidebar: a dark wood panel listing the discard pile count
     * and every discarded card as a compact rank+suit token in discard order.
     */
    private void drawDiscardSidebar(Graphics2D g, int x, int y, int w, int h) {
        // Panel background
        g.setColor(WOOD_DARK);
        g.fillRect(x, y, w, h);
        g.setColor(WOOD_SEAM);
        g.fillRect(x + w - 3, y, 3, h);

        // Title + count, top-left of the sidebar.
        g.setColor(Color.decode("#ffe9b3"));
        g.setFont(g.getFont().deriveFont(Font.BOLD, 13f));
        g.drawString("DISCARD (" + deck.getDiscardPileCount() + ")", x + 12, y + 26);

        g.setColor(new Color(0xff, 0xe9, 0xb3, 90));
        g.drawLine(x + 12, y + 34, x + w - 12, y + 34);

        // Compact token list, wrapped to the sidebar width
        List<Card> discards = deck.getDiscardPile();
        g.setFont(g.getFont().deriveFont(Font.BOLD, 14f));
        FontMetrics fm = g.getFontMetrics();
        int pad = 12;
        int cx = x + pad;
        int cy = y + 58;
        int lineH = fm.getHeight();
        int suitGlyph = 13;
        // Reserve a band at the bottom for the stacked legends (suit roles +
        // controls) so the discard tokens never overlap them.
        final int legendReserve = 185;
        for (Card card : discards) {
            String rank = rankLabel(card.getRank());
            int tokenW = fm.stringWidth(rank) + suitGlyph + 4;
            if (cx + tokenW > x + w - pad) {
                cx = x + pad;
                cy += lineH;
                if (cy > y + h - legendReserve) {
                    break; // sidebar full (legend below)
                }
            }
            g.setColor(isRed(card.getSuit()) ? CARD_RED : CARD_WHITE);
            g.drawString(rank, cx, cy);
            drawSuit(g, card.getSuit(), cx + fm.stringWidth(rank) + 4, cy - suitGlyph + 2, suitGlyph, suitGlyph);
            cx += tokenW + 8;
        }
        if (discards.isEmpty()) {
            g.setColor(new Color(255, 233, 179, 140));
            g.setFont(g.getFont().deriveFont(Font.ITALIC, 13f));
            g.drawString("(empty)", x + pad, y + 58);
        }

        // Controls legend anchored to the bottom of the sidebar (static, read-only).
        // It reports the y of its top divider so the suit legend can stack above it.
        int controlsDivider = drawControlsLegend(g, x, y + h, w, pad);

        // Suit legend stacked directly above the controls legend (same reference block).
        drawSuitLegend(g, x, controlsDivider, w, pad);
    }

    /*
     * Draws a small, static legend of the four suit roles at the bottom of the
     * sidebar, just above the controls legend. Each line is a vector suit glyph
     * (reusing drawSuit at discard-token size) followed by a short role + flavor
     * phrase. It intentionally omits exact numbers (falloff, tier boundaries): the
     * key names the role, playing teaches the math. Read-only, recomputed each paint.
     */
    private void drawSuitLegend(Graphics2D g, int x, int ceiling, int w, int pad) {
        Card.Suit[] suits = {Card.Suit.SPADES, Card.Suit.CLUBS, Card.Suit.HEARTS, Card.Suit.DIAMONDS};
        String[] roles = {
            "melee: full value",
            "ranged: farther = stronger",
            "heal: +value HP",
            "shove: push + tier"
        };

        // A hair smaller than the controls legend so reference reads as one group.
        Font font = g.getFont().deriveFont(Font.PLAIN, 10f);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        int lineH = fm.getHeight();
        int blockH = suits.length * lineH;
        int top = ceiling - 6 - blockH; // sits just above the controls divider

        // Divider line above this block (separates it from the discard tokens)
        g.setColor(new Color(0xff, 0xe9, 0xb3, 90));
        g.drawLine(x + pad, top - 10, x + w - pad, top - 10);

        int glyph = 13; // same size as the discard-token suit glyphs
        int textX = x + pad + glyph + 5;
        int ty = top + fm.getAscent();
        for (int i = 0; i < suits.length; i++) {
            Card.Suit s = suits[i];
            // Glyph reuses drawSuit at discard-token size, tinted by suit color.
            g.setColor(isRed(s) ? CARD_RED : CARD_WHITE);
            drawSuit(g, s, x + pad, ty - glyph + 2, glyph, glyph);
            // Role text in the sidebar's legend color.
            g.setColor(Color.decode("#ffe9b3"));
            g.drawString(roles[i], textX, ty);
            ty += lineH;
        }
    }

    /*
     * Draws a small, static legend of the keyboard controls at the bottom of the
     * sidebar. This is text only: no interaction, no state, recomputed each paint.
     */
    // Returns the y of the divider line above the legend, so the suit legend can
    // stack itself directly above this block.
    private int drawControlsLegend(Graphics2D g, int x, int bottom, int w, int pad) {
        String[] keys = {"Arrows/WASD", "1-5", "Space", "X", "Enter"};
        String[] actions = {"Move", "Select", "Play", "Cycle (1 AP)", "End Turn"};

        // One font for both columns so the two metrics agree; the description
        // column lines up after the widest key plus a gap.
        Font font = g.getFont().deriveFont(Font.PLAIN, 12f);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        int lineH = fm.getHeight();

        int keyCol = x + pad;
        int widestKey = 0;
        for (String key : keys) {
            widestKey = Math.max(widestKey, fm.stringWidth(key));
        }
        int actionCol = keyCol + widestKey + 14;

        int blockH = keys.length * lineH;
        int top = bottom - pad - blockH; // block's baseline top, just above the bottom pad

        // Divider line above the legend block
        g.setColor(new Color(0xff, 0xe9, 0xb3, 90));
        g.drawLine(x + pad, top - 10, x + w - pad, top - 10);
        final int divider = top - 10;

        g.setColor(Color.decode("#ffe9b3"));
        int ty = top + fm.getAscent();
        for (int i = 0; i < keys.length; i++) {
            g.drawString(keys[i], keyCol, ty);
            g.drawString(actions[i], actionCol, ty);
            ty += lineH;
        }
        return divider;
    }

    // Hearts and diamonds render red; clubs and spades render black.
    private boolean isRed(Card.Suit suit) {
        return suit == Card.Suit.HEARTS || suit == Card.Suit.DIAMONDS;
    }

    // Maps rank 1-13 to its label: A, 2..10, J, Q, K.
    private String rankLabel(int rank) {
        switch (rank) {
            case 1: return "A";
            case 11: return "J";
            case 12: return "Q";
            case 13: return "K";
            default: return String.valueOf(rank);
        }
    }

    /*
     * Draws a suit glyph inside the given bounding box. The shapes are drawn
     * as vector paths rather than font glyphs so they render identically
     * everywhere the game runs.
     */
    private void drawSuit(Graphics2D g, Card.Suit suit, double x, double y, double w, double h) {
        switch (suit) {
            case HEARTS:
                drawHeart(g, x, y, w, h);
                break;
            case DIAMONDS:
                drawDiamond(g, x, y, w, h);
                break;
            case CLUBS:
                drawClub(g, x, y, w, h);
                break;
            case SPADES:
                drawSpade(g, x, y, w, h);
                break;
            default:
                break;
        }
    }

    // Heart: two rounded lobes meeting at a top notch, tapering to a bottom point.
    private void drawHeart(Graphics2D g, double x, double y, double w, double h) {
        Path2D p = new Path2D.Double();
        double cx = x + w / 2.0;
        p.moveTo(cx, y + h * 0.88);                                        // bottom point
        p.curveTo(x + w * 0.55, y + h * 0.65,                              // left rise toward notch
                x - w * 0.06, y + h * 0.42,
                x + w * 0.10, y + h * 0.20);                               // left lobe outer
        p.curveTo(x + w * 0.28, y + h * 0.02,                              // left lobe top
                x + w * 0.48, y + h * 0.10,
                cx, y + h * 0.30);                                         // center notch
        p.curveTo(x + w * 0.52, y + h * 0.10,                              // right lobe top
                x + w * 0.72, y + h * 0.02,
                x + w * 0.90, y + h * 0.20);                               // right lobe outer
        p.curveTo(x + w * 1.06, y + h * 0.42,                              // right fall
                x + w * 0.45, y + h * 0.65,
                cx, y + h * 0.88);                                         // back to bottom point
        p.closePath();
        g.fill(p);
    }

    // Diamond: a slim vertical rhombus.
    private void drawDiamond(Graphics2D g, double x, double y, double w, double h) {
        Path2D p = new Path2D.Double();
        p.moveTo(x + w / 2.0, y);
        p.lineTo(x + w, y + h / 2.0);
        p.lineTo(x + w / 2.0, y + h);
        p.lineTo(x, y + h / 2.0);
        p.closePath();
        g.fill(p);
    }

    // Club: three overlapping lobes above a short stem.
    private void drawClub(Graphics2D g, double x, double y, double w, double h) {
        double r = w * 0.26;
        double cx = x + w / 2.0;
        Area a = new Area();
        a.add(new Area(new Ellipse2D.Double(cx - r, y + h * 0.02, 2 * r, 2 * r)));              // top lobe
        a.add(new Area(new Ellipse2D.Double(x, y + h * 0.42 - r, 2 * r, 2 * r)));               // left lobe
        a.add(new Area(new Ellipse2D.Double(x + w - 2 * r, y + h * 0.42 - r, 2 * r, 2 * r)));   // right lobe
        Path2D stem = new Path2D.Double();
        stem.moveTo(cx, y + h * 0.42);
        stem.lineTo(cx - w * 0.18, y + h * 0.98);
        stem.lineTo(cx + w * 0.18, y + h * 0.98);
        stem.closePath();
        a.add(new Area(stem));
        g.fill(a);
    }

    // Spade: inverted heart body above a short stem.
    private void drawSpade(Graphics2D g, double x, double y, double w, double h) {
        double cx = x + w / 2.0;
        Path2D p = new Path2D.Double();
        p.moveTo(cx, y + h * 0.08);                                            // top point
        p.curveTo(x + w * 0.02, y + h * 0.48,                                  // left edge down
                x - w * 0.06, y + h * 0.70,
                x + w * 0.34, y + h * 0.66);                                   // left lobe bottom
        p.curveTo(x + w * 0.42, y + h * 0.64,
                cx - w * 0.02, y + h * 0.72,
                cx, y + h * 0.62);                                             // center dip
        p.curveTo(cx + w * 0.02, y + h * 0.72,
                x + w * 0.58, y + h * 0.64,
                x + w * 0.66, y + h * 0.66);                                   // right lobe bottom
        p.curveTo(x + w * 1.06, y + h * 0.70,
                x + w * 0.98, y + h * 0.48,
                cx, y + h * 0.08);                                             // right edge up
        p.closePath();
        g.fill(p);
        // Stem
        Path2D stem = new Path2D.Double();
        stem.moveTo(cx, y + h * 0.55);
        stem.lineTo(cx - w * 0.20, y + h * 0.98);
        stem.lineTo(cx + w * 0.20, y + h * 0.98);
        stem.closePath();
        g.fill(stem);
    }

    /*
     * Aged on the 64ms repaint tick. Watches the player's and the enemy's HP
     * once per tick: when a fighter's HP changes by n since the last tick, a
     * floating n spawns above that fighter's tile (red for a drop, green for a
     * rise). This catches card damage, punches, spikes, and heals with zero
     * changes to how damage is computed. Then every active number drifts
     * upward and loses one tick of life; expired numbers are removed. Skipped
     * until the board layout is cached (lastCell > 0) so spawn positions are
     * real tile pixels. Rendering-only: no game state beyond the watch fields.
     */
    private void updateFloatingNumbers() {
        if (lastCell <= 0) {
            return;
        }
        int ph = player.getHealth();
        if (ph != lastPlayerHp) {
            spawnFloatingNumber(playerVisualX + lastCell / 2.0,
                    playerVisualY - FLOAT_OFFSET * scale,
                    String.valueOf(Math.abs(ph - lastPlayerHp)),
                    ph < lastPlayerHp ? FLOAT_DAMAGE : FLOAT_HEAL);
            lastPlayerHp = ph;
        }
        for (Enemy body : enemies) {
            int eh = body.getHealth();
            int previous = lastEnemyHps.getOrDefault(body, eh);
            if (eh != previous) {
                double[] visual = visualFor(body);
                spawnFloatingNumber(visual[0] + lastCell / 2.0,
                        visual[1] - FLOAT_OFFSET * scale,
                        String.valueOf(Math.abs(eh - previous)),
                        eh < previous ? FLOAT_DAMAGE : FLOAT_HEAL);
                lastEnemyHps.put(body, eh);
            }
        }
        for (int i = floatingNumbers.size() - 1; i >= 0; i--) {
            FloatingNumber fn = floatingNumbers.get(i);
            fn.lifeMs -= FLOAT_TICK_MS;
            if (fn.lifeMs <= 0) {
                floatingNumbers.remove(i);
                continue;
            }
            fn.y -= FLOAT_RISE * scale; // drift upward
        }
    }

    // Adds a new floating number to the active list at the given center x and
    // baseline y (just above the fighter's tile top).
    private void spawnFloatingNumber(double x, double y, String text, Color color) {
        floatingNumbers.add(new FloatingNumber(x, y, text, color));
    }

    // Ages and prunes the active attack effects on the repaint tick.
    private void updateAttackFx() {
        for (int i = attackFx.size() - 1; i >= 0; i--) {
            attackFx.get(i).ageMs += FX_TICK_MS;
            if (attackFx.get(i).ageMs >= attackFx.get(i).lifeMs) {
                attackFx.remove(i);
            }
        }
    }

    /*
     * Spawns an attack effect between two logical tiles. The shove direction
     * (pushDr, pushDc) extends a SHOVE past the target tile; pass 0,0 for the
     * other kinds.
     */
    private void spawnAttackFx(AttackFx.Kind kind, int fromR, int fromC,
                               int toR, int toC, int pushDr, int pushDc) {
        int life;
        switch (kind) {
            case SLASH: case PUNCH: life = FX_SLASH_MS; break;
            case CLUB_SHOT: life = FX_CLUB_MS; break;
            case SNIPE_CHIP: life = FX_CHIP_MS; break;
            case SHOVE: life = FX_SHOVE_MS; break;
            case DASH: life = FX_DASH_MS; break;
            default: life = FX_HEAL_MS; break; // HEAL
        }
        attackFx.add(new AttackFx(kind, fromR, fromC, toR, toC, pushDr, pushDc, life));
    }

    /*
     * Spawns the FX for a player card play. Positions must be captured BEFORE
     * CardEffects runs (a diamond shove moves the enemy). Spades slash the
     * enemy's tile, clubs fly player to enemy, diamonds fly through the enemy
     * along the push, hearts rise off the player's own tile.
     */
    private void spawnPlayerCardFx(Card card, int pr, int pc, int er, int ec) {
        switch (card.getSuit()) {
            case SPADES:
                spawnAttackFx(AttackFx.Kind.SLASH, pr, pc, er, ec, 0, 0);
                break;
            case CLUBS:
                spawnAttackFx(AttackFx.Kind.CLUB_SHOT, pr, pc, er, ec, 0, 0);
                break;
            case DIAMONDS:
                spawnAttackFx(AttackFx.Kind.SHOVE, pr, pc, er, ec,
                        Integer.signum(er - pr), Integer.signum(ec - pc));
                break;
            default: // HEARTS
                spawnAttackFx(AttackFx.Kind.HEAL, pr, pc, pr, pc, 0, 0);
                break;
        }
    }

    /*
     * Spawns the FX for any enemy card play. from = the enemy's tile, to =
     * the player's tile, both captured BEFORE the play (a diamond shove
     * moves the player, so post-play geometry would be wrong). Hearts rise
     * off the enemy (it heals itself).
     */
    private void spawnEnemyCardFx(Card card, int fromR, int fromC, int toR, int toC) {
        switch (card.getSuit()) {
            case SPADES:
                spawnAttackFx(AttackFx.Kind.SLASH, fromR, fromC, toR, toC, 0, 0);
                break;
            case CLUBS:
                spawnAttackFx(AttackFx.Kind.CLUB_SHOT, fromR, fromC, toR, toC, 0, 0);
                break;
            case DIAMONDS:
                spawnAttackFx(AttackFx.Kind.SHOVE, fromR, fromC, toR, toC,
                        Integer.signum(toR - fromR), Integer.signum(toC - fromC));
                break;
            default: // HEARTS
                spawnAttackFx(AttackFx.Kind.HEAL, fromR, fromC, fromR, fromC, 0, 0);
                break;
        }
    }

    /*
     * Draws the active attack effects over the board, clipped to the board
     * rectangle. Logical tile endpoints are converted with the current grid
     * geometry (gx, gy, cell), so effects scale with the window and never
     * couple to the eased unit visuals. Read-only.
     */
    private void drawAttackFx(Graphics2D g, int gx, int gy, int cell,
                              int boardX, int boardY, int boardW, int boardH) {
        if (attackFx.isEmpty()) {
            return;
        }
        Shape prevClip = g.getClip();
        g.clipRect(boardX, boardY, boardW, boardH);
        for (AttackFx fx : attackFx) {
            double t = Math.min(1.0, fx.ageMs / (double) fx.lifeMs);
            double fade = 1.0 - t;
            double x0 = gx + fx.fromC * cell + cell / 2.0;
            double y0 = gy + fx.fromR * cell + cell / 2.0;
            double x1 = gx + fx.toC * cell + cell / 2.0;
            double y1 = gy + fx.toR * cell + cell / 2.0;

            switch (fx.kind) {
                case SLASH:
                case PUNCH:
                    drawSlashFx(g, fx, x1, y1, cell, t, fade);
                    break;
                case CLUB_SHOT:
                    drawClubShotFx(g, x0, y0, x1, y1, cell, t, fade);
                    break;
                case SNIPE_CHIP:
                    drawSnipeChipFx(g, fx, x0, y0, x1, y1, cell, t, fade);
                    break;
                case SHOVE:
                    drawShoveFx(g, fx, x0, y0, x1, y1, cell, t, fade);
                    break;
                case DASH:
                    drawDashFx(g, fx, x0, y0, x1, y1, cell, t, fade);
                    break;
                default: // HEAL
                    drawHealFx(g, x1, y1, cell, t, fade);
                    break;
            }
        }
        g.setClip(prevClip);
        g.setStroke(new BasicStroke(1f));
    }

    // Melee: a thick arc sweeping the target tile, plus a small spade glyph
    // popping at the impact center early on. Cream for the player, red for
    // an enemy punch.
    private void drawSlashFx(Graphics2D g, AttackFx fx, double cx, double cy,
                             int cell, double t, double fade) {
        boolean punch = fx.kind == AttackFx.Kind.PUNCH;
        Color base = punch ? FX_RED : FX_CREAM;
        int d = (int) Math.round(cell * 0.84);
        float stroke = Math.max(2f, (float) (cell * 0.13));
        int sweep = (int) Math.round(40 + 260 * easeOut(Math.min(1, t / 0.7)));
        g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(withAlpha(base, (int) Math.round(220 * fade)));
        g.drawArc((int) Math.round(cx - d / 2.0), (int) Math.round(cy - d / 2.0),
                d, d, 100 - sweep / 2, sweep);
        if (punch) {
            // Enemy punch: a second arc 90 degrees off reads as a heavy X.
            g.drawArc((int) Math.round(cx - d / 2.0), (int) Math.round(cy - d / 2.0),
                    d, d, 190 - sweep / 2, sweep);
        }
        if (t < 0.35) {
            double gs = cell * 0.34;
            double ga = (0.35 - t) / 0.35;
            g.setColor(withAlpha(base, (int) Math.round(255 * ga)));
            drawSuit(g, Card.Suit.SPADES, cx - gs / 2, cy - gs / 2, gs, gs);
        }
    }

    // Ranged: a club glyph flying attacker to target (two fading ghosts
    // trail it), then a small impact ring on arrival.
    private void drawClubShotFx(Graphics2D g, double x0, double y0, double x1, double y1,
                                int cell, double t, double fade) {
        double travel = easeOut(Math.min(1, t / 0.7));
        if (t < 0.7) {
            double gs = cell * 0.4;
            for (int ghost = 2; ghost >= 1; ghost--) {
                double gt = Math.max(0, travel - 0.18 * ghost);
                double gxGhost = x0 + (x1 - x0) * gt;
                double gyGhost = y0 + (y1 - y0) * gt;
                g.setColor(withAlpha(FX_CREAM, 40 * ghost));
                drawSuit(g, Card.Suit.CLUBS, gxGhost - gs / 2, gyGhost - gs / 2, gs, gs);
            }
            double x = x0 + (x1 - x0) * travel;
            double y = y0 + (y1 - y0) * travel;
            // Cream halo keeps the dark club readable on the felt.
            g.setColor(withAlpha(FX_CREAM, 200));
            drawSuit(g, Card.Suit.CLUBS, x - gs / 2 - 1.5, y - gs / 2 - 1.5, gs + 3, gs + 3);
            g.setColor(withAlpha(Color.decode("#212121"), (int) Math.round(255 * fade)));
            drawSuit(g, Card.Suit.CLUBS, x - gs / 2, y - gs / 2, gs, gs);
        } else {
            double rt = (t - 0.7) / 0.3;
            int r = (int) Math.round(cell * (0.12 + 0.4 * rt));
            g.setStroke(new BasicStroke(Math.max(1.5f, (float) (cell * 0.05))));
            g.setColor(withAlpha(FX_CREAM, (int) Math.round(200 * (1 - rt))));
            g.drawOval((int) Math.round(x1 - r), (int) Math.round(y1 - r), 2 * r, 2 * r);
        }
    }

    // Snipe: a spinning poker chip (red with white rim and rotating pips)
    // thrown attacker to target, then a small ring pop.
    private void drawSnipeChipFx(Graphics2D g, AttackFx fx, double x0, double y0,
                                 double x1, double y1, int cell, double t, double fade) {
        double travel = easeOut(Math.min(1, t / 0.7));
        if (t < 0.7) {
            double x = x0 + (x1 - x0) * travel;
            double y = y0 + (y1 - y0) * travel;
            int r = (int) Math.round(cell * 0.2);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.translate(x, y);
            g2.rotate(fx.ageMs * 0.02);
            g2.setColor(withAlpha(FX_CHIP_RED, (int) Math.round(255 * fade)));
            g2.fillOval(-r, -r, 2 * r, 2 * r);
            g2.setColor(withAlpha(Color.WHITE, (int) Math.round(255 * fade)));
            int ri = (int) Math.round(r * 0.55);
            g2.drawOval(-ri, -ri, 2 * ri, 2 * ri);
            int pr = (int) Math.round(r * 0.28);
            for (int i = 0; i < 4; i++) {
                g2.rotate(Math.PI / 2);
                g2.fillOval(-pr / 2, -r + pr / 4, pr, pr);
            }
            g2.dispose();
        } else {
            double rt = (t - 0.7) / 0.3;
            int r = (int) Math.round(cell * (0.1 + 0.35 * rt));
            g.setStroke(new BasicStroke(Math.max(1.5f, (float) (cell * 0.05))));
            g.setColor(withAlpha(FX_RED, (int) Math.round(200 * (1 - rt))));
            g.drawOval((int) Math.round(x1 - r), (int) Math.round(y1 - r), 2 * r, 2 * r);
        }
    }

    // Shove: a red diamond glyph slamming onto the target and carrying
    // through along the push direction, with two motion streaks behind it.
    /*
     * The diamond-dash effect: the played diamond glides from the player's
     * old tile to the landing tile with two cream ghost trails behind it -
     * the same travel language as the shove, but the endpoints are the
     * PLAYER's tiles (nothing ever appears at the enemy).
     */
    private void drawDashFx(Graphics2D g, AttackFx fx, double x0, double y0,
                            double x1, double y1, int cell, double t, double fade) {
        double k = easeOut(Math.min(1, t / 0.7));
        double x = x0 + (x1 - x0) * k;
        double y = y0 + (y1 - y0) * k;
        double gs = cell * 0.38;
        for (int gh = 2; gh >= 1; gh--) {
            double back = cell * 0.20 * gh;
            double dx = (x1 - x0);
            double dy = (y1 - y0);
            double len = Math.max(1, Math.hypot(dx, dy));
            g.setColor(withAlpha(FX_CREAM, 45 * gh));
            drawSuit(g, Card.Suit.DIAMONDS,
                    x - dx / len * back - gs / 2, y - dy / len * back - gs / 2, gs, gs);
        }
        g.setColor(withAlpha(FX_DIAMOND, (int) Math.round(255 * fade)));
        drawSuit(g, Card.Suit.DIAMONDS, x - gs / 2, y - gs / 2, gs, gs);
        // Arrival ring at the landing tile in the last stretch.
        if (t > 0.7) {
            double rt = (t - 0.7) / 0.3;
            double ring = cell * (0.2 + 0.35 * rt);
            g.setColor(withAlpha(FX_CREAM, (int) Math.round(200 * (1 - rt))));
            g.setStroke(new BasicStroke(Math.max(1.5f, (float) (2.5 * scale))));
            g.drawOval((int) Math.round(x1 - ring / 2), (int) Math.round(y1 - ring / 2),
                    (int) Math.round(ring), (int) Math.round(ring));
            g.setStroke(new BasicStroke(1f));
        }
    }

    private void drawShoveFx(Graphics2D g, AttackFx fx, double x0, double y0,
                             double x1, double y1, int cell, double t, double fade) {
        double x;
        double y;
        if (t < 0.4) {
            double k = easeOut(t / 0.4);
            x = x0 + (x1 - x0) * k;
            y = y0 + (y1 - y0) * k;
        } else {
            double k = easeOut(Math.min(1, (t - 0.4) / 0.5));
            x = x1 + fx.pushDc * cell * 0.55 * k;
            y = y1 + fx.pushDr * cell * 0.55 * k;
        }
        double gs = cell * 0.38;
        for (int s = 2; s >= 1; s--) {
            double back = cell * 0.22 * s;
            g.setColor(withAlpha(FX_DIAMOND, 50 * s));
            drawSuit(g, Card.Suit.DIAMONDS,
                    x - fx.pushDc * back - gs / 2, y - fx.pushDr * back - gs / 2, gs, gs);
        }
        g.setColor(withAlpha(FX_DIAMOND, (int) Math.round(255 * fade)));
        drawSuit(g, Card.Suit.DIAMONDS, x - gs / 2, y - gs / 2, gs, gs);
    }

    // Heal: a green heart glyph rising off the unit's tile, with a soft
    // expanding ring.
    private void drawHealFx(Graphics2D g, double cx, double cy, int cell,
                            double t, double fade) {
        int r = (int) Math.round(cell * (0.15 + 0.45 * t));
        g.setStroke(new BasicStroke(Math.max(1.5f, (float) (cell * 0.045))));
        g.setColor(withAlpha(FX_HEAL_GREEN, (int) Math.round(140 * fade)));
        g.drawOval((int) Math.round(cx - r), (int) Math.round(cy - r), 2 * r, 2 * r);
        double gs = cell * 0.36;
        double y = cy - cell * 0.55 * t;
        g.setColor(withAlpha(FX_HEAL_GREEN, (int) Math.round(255 * fade)));
        drawSuit(g, Card.Suit.HEARTS, cx - gs / 2, y - gs / 2, gs, gs);
    }

    // ease-out quadratic: fast start, soft landing.
    private static double easeOut(double t) {
        return 1 - (1 - t) * (1 - t);
    }

    // The given color at the given alpha (clamped 0-255).
    private static Color withAlpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(),
                Math.max(0, Math.min(255, a)));
    }

    /*
     * Draws the active floating combat numbers over the board, centered on
     * each number's x, at its current (drifting) baseline. Clipped to the
     * board rectangle so a number rising off the top row can never hide the
     * hand strips. Same HUD text style as the other labels: bold, scaled by
     * the same factor with the same MIN_FONT floor, on a soft dark backing
     * plate. Alpha fades with the number's remaining lifetime. Read-only.
     */
    private void drawFloatingNumbers(Graphics2D g, int boardX, int boardY, int boardW, int boardH) {
        if (floatingNumbers.isEmpty()) {
            return;
        }
        Shape prevClip = g.getClip();
        g.clipRect(boardX, boardY, boardW, boardH);
        g.setFont(g.getFont().deriveFont(Font.BOLD, Math.max(MIN_FONT, (float) (18 * scale))));
        FontMetrics fm = g.getFontMetrics();
        for (FloatingNumber fn : floatingNumbers) {
            double alpha = Math.max(0, Math.min(1, fn.lifeMs / (double) FLOAT_LIFE_MS));
            int a = (int) Math.round(255 * alpha);
            int x = (int) Math.round(fn.x - fm.stringWidth(fn.text) / 2.0);
            int y = (int) Math.round(fn.y);
            // Soft dark backing plate for legibility against the felt.
            g.setColor(new Color(0, 0, 0, (int) Math.round(90 * alpha)));
            g.fillRoundRect(x - 6, y - fm.getAscent() - 4,
                    fm.stringWidth(fn.text) + 12, fm.getHeight() + 8, 8, 8);
            g.setColor(new Color(fn.color.getRed(), fn.color.getGreen(), fn.color.getBlue(), a));
            g.drawString(fn.text, x, y);
        }
        g.setClip(prevClip);
    }
}
