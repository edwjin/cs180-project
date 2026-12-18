import java.util.ArrayList;
import java.util.List;

/**
 * HouseAI class
 * Window-free turn controller for a group of Bouncers and/or Slingers. The
 * group has ONE 3-AP pool and ONE four-card hand drawn from the same shared
 * deck as the player; member Enemies keep only their bodies, health, facing,
 * and signatures. The Dealer is deliberately rejected and keeps its existing
 * solo six-card policy unchanged.
 *
 * Scheduling is round-robin by one AP action, never a full turn per body:
 * each living enemy acts once in spawn order before the first acts again.
 * Free phase transitions (a skipped charge, a failed walk, or planning a
 * reposition) do not consume the actor's beat. This prevents the first body
 * from monopolizing the shared pool while preserving signature primacy.
 * Cycling is House-wide, once per turn, and happens only after no body has a
 * productive action left. One deliberately small synergy: Diamonds can slam
 * the player INTO another body, and a Slinger takes that guaranteed slam
 * before fleeing instead of treating every Diamond as merely an escape card.
 *
 * @author Edward Jin
 * @version December 2026
 */
class HouseAI {

    static final int MAX_ACTION_POINTS = 3;
    static final int MAX_HAND_SIZE = 4;

    // Bouncer phases.
    private static final int CHARGE = 0;
    private static final int WALK = 1;
    private static final int MELEE = 2;
    private static final int BOUNCER_CARDS = 3;

    // Slinger phases.
    private static final int SNIPE = 0;
    private static final int REPOSITION = 1;
    private static final int FLEE = 2;
    private static final int SLINGER_CARDS = 3;
    private static final int FINAL_FLEE = 4;

    private static final int DONE = 99;

    private final List<Enemy> enemies;
    private final List<ActorState> states;
    private final Deck deck;
    private final List<Card> hand = new ArrayList<>();

    private int actionPoints;
    private int nextActorIndex;
    private boolean cycledThisTurn;
    private Card lastPlayedCard;

    /*
     * One resolved one-AP beat. Coordinates are captured before the effect for
     * card/attack FX; movement also records the post-move destination. The
     * Swing layer can consume this without re-deriving which body acted.
     */
    static final class HouseAction {
        enum Kind { CHARGE, MOVE, PUNCH, SNIPE, CARD, CYCLE }

        final Kind kind;
        final Enemy actor;
        final Card card;
        final int fromRow;
        final int fromCol;
        final int toRow;
        final int toCol;

        HouseAction(Kind kind, Enemy actor, Card card,
                    int fromRow, int fromCol, int toRow, int toCol) {
            this.kind = kind;
            this.actor = actor;
            this.card = card;
            this.fromRow = fromRow;
            this.fromCol = fromCol;
            this.toRow = toRow;
            this.toCol = toCol;
        }
    }

    private static final class ActorState {
        final Enemy enemy;
        int stage;
        boolean meleeUsed;
        List<int[]> repositionPlan;
        int repositionIndex;
        boolean secondSnipe;

        ActorState(Enemy enemy) {
            this.enemy = enemy;
            resetForTurn();
        }

        void resetForTurn() {
            stage = (enemy.getType() == Enemy.EnemyType.BOUNCER) ? CHARGE : SNIPE;
            meleeUsed = false;
            repositionPlan = null;
            repositionIndex = 0;
            secondSnipe = false;
        }
    }

    HouseAI(List<Enemy> enemies, Deck deck) {
        if (enemies == null || enemies.isEmpty()) {
            throw new IllegalArgumentException("A House needs at least one enemy");
        }
        if (deck == null) {
            throw new IllegalArgumentException("A House needs the shared deck");
        }
        this.enemies = new ArrayList<>(enemies.size());
        this.states = new ArrayList<>(enemies.size());
        this.deck = deck;
        for (Enemy enemy : enemies) {
            if (enemy == null || enemy.getType() == Enemy.EnemyType.DEALER) {
                throw new IllegalArgumentException("HouseAI supports only Bouncers and Slingers");
            }
            if (this.enemies.contains(enemy)) {
                throw new IllegalArgumentException("An enemy body can join the House only once");
            }
            this.enemies.add(enemy);
            this.states.add(new ActorState(enemy));
        }
        for (Enemy enemy : this.enemies) {
            enemy.setHouseEnemies(this.enemies);
        }
    }

    // Deals the one House hand. Member bodies never receive individual hands.
    void dealInitialHand() {
        for (int i = 0; i < MAX_HAND_SIZE; i++) {
            hand.add(deck.draw());
        }
    }

    // Controlled-hand seam for window-free tests, mirroring Enemy.dealForTest.
    void dealForTest(Card card) {
        hand.add(card);
    }

    // Draws up to two cards into the one shared hand, capped at four.
    void drawUpTo() {
        int toDraw = Math.min(2, MAX_HAND_SIZE - hand.size());
        for (int i = 0; i < toDraw; i++) {
            hand.add(deck.draw());
        }
    }

    /*
     * Starts the shared turn without drawing. Production calls drawUpTo beside
     * this; headless tests can keep exact hands just as Enemy.takeTurn does.
     */
    void beginTurn() {
        actionPoints = MAX_ACTION_POINTS;
        nextActorIndex = 0;
        cycledThisTurn = false;
        lastPlayedCard = null;
        for (ActorState state : states) {
            state.resetForTurn();
            state.enemy.beginCardTurn();
            state.enemy.setHouseActionPoints(actionPoints);
        }
    }

    // Headless full-turn adapter; the panel can instead tick doNextBeat.
    void takeTurn(Board board, Player player) {
        beginTurn();
        while (doNextBeat(board, player) != null) {
            // Every returned beat spends exactly one shared AP.
        }
    }

    /*
     * Resolves at most one one-AP action. Actors rotate after every action;
     * dead/finished actors are skipped. Returns null at zero AP, on player
     * death, when the House is cleared, or when no action (including the one
     * House-wide cycle) remains.
     */
    HouseAction doNextBeat(Board board, Player player) {
        if (actionPoints <= 0 || player.getHealth() <= 0 || isCleared()) {
            return null;
        }

        int count = states.size();
        for (int scanned = 0; scanned < count; scanned++) {
            int index = (nextActorIndex + scanned) % count;
            ActorState state = states.get(index);
            if (!state.enemy.isAlive()) {
                state.stage = DONE;
                continue;
            }
            if (state.stage == DONE) {
                continue;
            }

            HouseAction action = (state.enemy.getType() == Enemy.EnemyType.BOUNCER)
                    ? doBouncerBeat(state, board, player)
                    : doSlingerBeat(state, board, player);
            if (action != null) {
                nextActorIndex = (index + 1) % count;
                return action;
            }
            if (actionPoints <= 0 || player.getHealth() <= 0 || isCleared()) {
                return null;
            }
        }

        // Mucking is a House action, not one free cycle per body.
        if (!cycledThisTurn && !hand.isEmpty()) {
            return cycleLowest();
        }
        return null;
    }

    private HouseAction doBouncerBeat(ActorState state, Board board, Player player) {
        Enemy actor = state.enemy;
        while (state.stage != DONE && actionPoints > 0 && actor.isAlive()) {
            switch (state.stage) {
                case CHARGE: {
                    state.stage = WALK;
                    int fr = actor.getRow();
                    int fc = actor.getCol();
                    syncActorAP(actor);
                    List<int[]> path = actor.doCharge(board, player);
                    syncHouseAP(actor);
                    if (!path.isEmpty()) {
                        return new HouseAction(HouseAction.Kind.CHARGE, actor, null,
                                fr, fc, actor.getRow(), actor.getCol());
                    }
                    break;
                }
                case WALK: {
                    int fr = actor.getRow();
                    int fc = actor.getCol();
                    syncActorAP(actor);
                    boolean moved = actor.doWalkStep(board, player);
                    syncHouseAP(actor);
                    if (moved) {
                        return new HouseAction(HouseAction.Kind.MOVE, actor, null,
                                fr, fc, actor.getRow(), actor.getCol());
                    }
                    state.stage = MELEE;
                    break;
                }
                case MELEE: {
                    state.stage = BOUNCER_CARDS;
                    if (state.meleeUsed || distance(actor, player) != 1) {
                        break;
                    }
                    state.meleeUsed = true;
                    Card spade = highestInHand(Card.Suit.SPADES);
                    if (spade != null) {
                        return playCard(actor, spade, player, board);
                    }
                    int fr = actor.getRow();
                    int fc = actor.getCol();
                    syncActorAP(actor);
                    boolean punched = actor.doAttackIfAdjacent(player);
                    syncHouseAP(actor);
                    if (punched) {
                        return new HouseAction(HouseAction.Kind.PUNCH, actor, null,
                                fr, fc, player.getRow(), player.getCol());
                    }
                    break;
                }
                case BOUNCER_CARDS: {
                    Card heart = bestFittingHeart(actor);
                    if (heart != null) {
                        return playCard(actor, heart, player, board);
                    }
                    Card diamond = highestInHand(Card.Suit.DIAMONDS);
                    if (diamond != null && distance(actor, player) == 1) {
                        int[] landing = actor.shoveLandingTile(board, player);
                        if (board.getTile(landing[0], landing[1]) == Board.TileType.SPIKE
                                || shoveSlamsIntoHousemate(actor, player)) {
                            return playCard(actor, diamond, player, board);
                        }
                    }
                    state.stage = DONE;
                    break;
                }
                default:
                    state.stage = DONE;
                    break;
            }
        }
        state.stage = DONE;
        return null;
    }

    private HouseAction doSlingerBeat(ActorState state, Board board, Player player) {
        Enemy actor = state.enemy;
        while (state.stage != DONE && actionPoints > 0 && actor.isAlive()) {
            switch (state.stage) {
                case SNIPE: {
                    // Simple House synergy: a body behind the player turns an
                    // adjacent Diamond into a guaranteed slam. Take that team
                    // play before repositioning or fleeing with the Slinger.
                    if (distance(actor, player) == 1 && shoveSlamsIntoHousemate(actor, player)) {
                        Card diamond = highestInHand(Card.Suit.DIAMONDS);
                        if (diamond != null) {
                            state.stage = FLEE;
                            return playCard(actor, diamond, player, board);
                        }
                    }
                    if (!actor.snipeLine(board, player.getRow(), player.getCol()).isEmpty()) {
                        state.stage = FLEE;
                        Card club = highestInHand(Card.Suit.CLUBS);
                        if (club != null && CardEffects.rangedFalloff(
                                club.getRank(), distance(actor, player)) > actor.getAttack()) {
                            return playCard(actor, club, player, board);
                        }
                        int fr = actor.getRow();
                        int fc = actor.getCol();
                        syncActorAP(actor);
                        boolean sniped = actor.doSnipeIfAligned(board, player);
                        syncHouseAP(actor);
                        if (sniped) {
                            return new HouseAction(HouseAction.Kind.SNIPE, actor, null,
                                    fr, fc, player.getRow(), player.getCol());
                        }
                    }
                    if (!state.secondSnipe) {
                        if (state.repositionPlan == null) {
                            syncActorAP(actor);
                            state.repositionPlan = actor.repositionPlan(
                                    board, player.getRow(), player.getCol());
                            syncHouseAP(actor);
                            state.repositionIndex = 0;
                        }
                        if (state.repositionIndex < state.repositionPlan.size()) {
                            state.stage = REPOSITION;
                            break;
                        }
                    }
                    state.stage = FLEE;
                    break;
                }
                case REPOSITION: {
                    int[] step = state.repositionPlan.get(state.repositionIndex);
                    int fr = actor.getRow();
                    int fc = actor.getCol();
                    syncActorAP(actor);
                    boolean moved = actor.doRepositionStep(board, player, step);
                    syncHouseAP(actor);
                    if (moved) {
                        state.repositionIndex++;
                        if (state.repositionIndex >= state.repositionPlan.size()) {
                            state.secondSnipe = true;
                            state.stage = SNIPE;
                        }
                        return new HouseAction(HouseAction.Kind.MOVE, actor, null,
                                fr, fc, actor.getRow(), actor.getCol());
                    }
                    // A housemate invalidated the planned tile: abandon the
                    // plan rather than stacking bodies or spending AP blindly.
                    state.stage = FLEE;
                    break;
                }
                case FLEE: {
                    // Preserve the Slinger's one-point exit-card reserve, but
                    // only as one shared point, never one point per Slinger.
                    if (actionPoints > 1) {
                        int fr = actor.getRow();
                        int fc = actor.getCol();
                        syncActorAP(actor);
                        boolean fled = actor.doFleeStep(board, player);
                        syncHouseAP(actor);
                        if (fled) {
                            return new HouseAction(HouseAction.Kind.MOVE, actor, null,
                                    fr, fc, actor.getRow(), actor.getCol());
                        }
                    }
                    state.stage = SLINGER_CARDS;
                    break;
                }
                case SLINGER_CARDS: {
                    if (distance(actor, player) == 1) {
                        Card diamond = highestInHand(Card.Suit.DIAMONDS);
                        if (diamond != null) {
                            return playCard(actor, diamond, player, board);
                        }
                    }
                    Card heart = bestFittingHeart(actor);
                    if (heart != null) {
                        return playCard(actor, heart, player, board);
                    }
                    state.stage = FINAL_FLEE;
                    break;
                }
                case FINAL_FLEE: {
                    int fr = actor.getRow();
                    int fc = actor.getCol();
                    syncActorAP(actor);
                    boolean fled = actor.doFleeStep(board, player);
                    syncHouseAP(actor);
                    if (fled) {
                        return new HouseAction(HouseAction.Kind.MOVE, actor, null,
                                fr, fc, actor.getRow(), actor.getCol());
                    }
                    state.stage = DONE;
                    break;
                }
                default:
                    state.stage = DONE;
                    break;
            }
        }
        state.stage = DONE;
        return null;
    }

    private HouseAction playCard(Enemy actor, Card card, Player player, Board board) {
        int index = indexOfIdentity(card);
        if (index < 0 || actionPoints < 1) {
            throw new IllegalStateException("House card is not available: " + card);
        }
        int fr = actor.getRow();
        int fc = actor.getCol();
        int tr = player.getRow();
        int tc = player.getCol();
        hand.remove(index);
        actionPoints--;
        syncAllAP();
        CardEffects.playAgainstPlayer(card, actor, player, board, enemies);
        deck.discard(card);
        lastPlayedCard = card;
        return new HouseAction(HouseAction.Kind.CARD, actor, card, fr, fc, tr, tc);
    }

    private HouseAction cycleLowest() {
        int index = 0;
        for (int i = 1; i < hand.size(); i++) {
            if (hand.get(i).getRank() < hand.get(index).getRank()) {
                index = i;
            }
        }
        Card cycled = hand.remove(index);
        deck.discard(cycled);
        hand.add(index, deck.draw());
        actionPoints--;
        cycledThisTurn = true;
        syncAllAP();
        return new HouseAction(HouseAction.Kind.CYCLE, null, cycled, -1, -1, -1, -1);
    }

    private Card highestInHand(Card.Suit suit) {
        Card best = null;
        for (Card card : hand) {
            if (card.getSuit() == suit && (best == null || card.getRank() > best.getRank())) {
                best = card;
            }
        }
        return best;
    }

    private Card bestFittingHeart(Enemy actor) {
        int missing = actor.getMaxHealth() - actor.getHealth();
        Card best = null;
        if (missing <= 0) {
            return null;
        }
        for (Card card : hand) {
            if (card.getSuit() == Card.Suit.HEARTS && card.getRank() <= missing
                    && (best == null || card.getRank() > best.getRank())) {
                best = card;
            }
        }
        return best;
    }

    private int indexOfIdentity(Card card) {
        for (int i = 0; i < hand.size(); i++) {
            if (hand.get(i) == card) {
                return i;
            }
        }
        return -1;
    }

    private void syncActorAP(Enemy actor) {
        actor.setHouseActionPoints(actionPoints);
    }

    private void syncHouseAP(Enemy actor) {
        actionPoints = actor.getActionPoints();
        syncAllAP();
    }

    private void syncAllAP() {
        for (Enemy enemy : enemies) {
            enemy.setHouseActionPoints(actionPoints);
        }
    }

    private boolean shoveSlamsIntoHousemate(Enemy actor, Player player) {
        if (distance(actor, player) != 1) {
            return false;
        }
        int dRow = Integer.signum(player.getRow() - actor.getRow());
        int dCol = Integer.signum(player.getCol() - actor.getCol());
        int landingRow = player.getRow() + dRow;
        int landingCol = player.getCol() + dCol;
        for (Enemy other : enemies) {
            if (other != actor && other.isAlive()
                    && other.getRow() == landingRow && other.getCol() == landingCol) {
                return true;
            }
        }
        return false;
    }

    private static int distance(Enemy enemy, Player player) {
        return Math.abs(enemy.getRow() - player.getRow())
                + Math.abs(enemy.getCol() - player.getCol());
    }

    boolean isCleared() {
        for (Enemy enemy : enemies) {
            if (enemy.isAlive()) {
                return false;
            }
        }
        return true;
    }

    int getActionPoints() {
        return actionPoints;
    }

    int getHandCount() {
        return hand.size();
    }

    Card getCardAt(int index) {
        return hand.get(index);
    }

    Card getLastPlayedCard() {
        return lastPlayedCard;
    }
}
